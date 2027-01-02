package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class PanePlayer {
	/** How far the camera looks down on the figure in the menu world. */
	private static final float WORLD_PITCH = (float) Math.toRadians(32);
	private static final long WAVE_EVERY = 11_000L;
	private static final long WAVE_TIME = 2_400L;

	float yaw = 0.2f;
	boolean layers = true;
	boolean cape = true;
	boolean elytra;
	/** The large preview can run in place; the cape then flies behind it. */
	boolean running;
	/** Standing still, the arms move as in the game. Off for the small skin cards. */
	boolean idle;
	/** The height the camera turns around; the middle of the figure lets you look from below. */
	float mid;
	private float stride;
	/** How far the sprint and the change to elytra have come, 0..1, so neither ever snaps. */
	private float runStep;
	private float wingStep;
	private float run;
	private float wing;
	private long easedAt;
	/** Forward lean of everything above the hips while sprinting. */
	private float lean;
	private long jumpAt;
	/** How the cape swings because the figure is moved: away from the back, and sideways. */
	private float lift, liftSpeed, sway, swaySpeed;
	private float lastTurn, lastPitch;
	private long movedAt;
	/** Blocks above the ground for every tick of a jump in the game. */
	private static final float[] HOP = {0f, 0.42f, 0.753f, 1.001f, 1.166f, 1.249f, 1.252f, 1.176f, 1.025f, 0.797f,
		0.496f, 0.121f, 0f};
	private long waveAt = System.currentTimeMillis() + 1_200L;
	private float headYaw;
	private float headPitch;
	private float cosP = (float) Math.cos(WORLD_PITCH);
	private float sinP = (float) Math.sin(WORLD_PITCH);

	private record Part(float x0, float y0, float z0, float w, float h, float d, int u, int v, int ou, int ov,
			float pivotX, float pivotY, float rx, float ry, float rz, float pivotZ) {
		Part(float x0, float y0, float z0, float w, float h, float d, int u, int v, int ou, int ov,
				float pivotX, float pivotY, float rx, float ry, float rz) {
			this(x0, y0, z0, w, h, d, u, v, ou, ov, pivotX, pivotY, rx, ry, rz, 0f);
		}
	}

	private void ease() {
		long now = System.currentTimeMillis();
		// not drawn for a while (or animations off): be there at once
		boolean direct = !PaneAnim.enabled() || now - easedAt > 400L;
		float dt = Math.min(0.05f, (now - easedAt) / 1000f);
		easedAt = now;
		// a jump is a sprint jump: the figure breaks into a run for it
		boolean jumping = now - jumpAt < 650L;
		boolean fast = running || jumping;
		runStep = direct ? (fast ? 1f : 0f)
			: PaneAnim.clamp01(runStep + (fast ? dt / (jumping ? 0.12f : 0.45f) : -dt / 0.45f));
		wingStep = direct ? (elytra ? 1f : 0f) : PaneAnim.clamp01(wingStep + (elytra ? dt : -dt) / 0.6f);
		run = runStep * runStep * (3f - 2f * runStep);
		wing = wingStep * wingStep * (3f - 2f * wingStep);
	}

	void jump() {
		if (System.currentTimeMillis() - jumpAt < 600L) {
			return;
		}
		jumpAt = System.currentTimeMillis();
		waveAt = jumpAt + 500L;
	}

	/** Height in blocks at this point (0..1) of a jump. */
	private static float hop(float j) {
		float t = PaneAnim.clamp01(j) * (HOP.length - 1);
		int i = Math.min(HOP.length - 2, (int) t);
		return HOP[i] + (HOP[i + 1] - HOP[i]) * (t - i);
	}

	/** Like in the game the cape lags behind: it flies out when you turn the figure, and lifts while it falls. */
	private void swing(float turn, float pitch, float j) {
		long now = System.currentTimeMillis();
		if (!PaneAnim.enabled() || now - movedAt > 250L) {
			movedAt = now;
			lastTurn = turn;
			lastPitch = pitch;
			lift = liftSpeed = sway = swaySpeed = 0f;
			return;
		}
		float dt = Math.min(0.05f, (now - movedAt) / 1000f);
		if (dt <= 0f) {
			return;
		}
		movedAt = now;
		float full = (float) Math.PI * 2f;
		float turned = ((turn - lastTurn) % full + full * 1.5f) % full - full / 2f;
		float turnSpeed = turned / dt;
		float tiltSpeed = (pitch - lastPitch) / dt;
		lastTurn = turn;
		lastPitch = pitch;
		float fall = j < 0f ? 0f : (hop(j) - hop(j + 1f / 12f));
		float liftTo = Math.min(1.1f, Math.abs(turnSpeed) * 0.12f + Math.abs(tiltSpeed) * 0.35f)
			+ Math.max(-0.08f, Math.min(0.7f, fall * 2f));
		float swayTo = Math.max(-0.5f, Math.min(0.5f, turnSpeed * 0.07f));
		// a soft spring, so it swings back a little after you stop
		liftSpeed += ((liftTo - lift) * 70f - liftSpeed * 9f) * dt;
		lift += liftSpeed * dt;
		swaySpeed += ((swayTo - sway) * 70f - swaySpeed * 9f) * dt;
		sway += swaySpeed * dt;
	}

	/**
	 * @param px     screen position of the feet
	 * @param unit   screen units per skin pixel
	 * @param lookX  cursor position relative to the head, -1..1
	 */
	void draw(DrawContext c, Identifier skin, boolean slim, float px, float py, float unit, float lookX, float lookY,
			float dt) {
		camera(WORLD_PITCH);
		stride = 0f;
		lean = 0f;
		boolean anim = PaneAnim.enabled();
		long now = System.currentTimeMillis();
		float t = anim ? (now % 3_600_000L) / 1000f : 0f;
		float k = anim ? 1f - (float) Math.exp(-dt * 7f) : 1f;
		headYaw += (Math.max(-0.8f, Math.min(0.8f, lookX - yaw)) - headYaw) * k;
		// the camera looks down at 32 degrees: with the cursor in the middle the head tilts up to meet it
		headPitch += (Math.max(-0.85f, Math.min(0.1f, lookY - 0.52f)) - headPitch) * k;

		float jump = 0f;
		float cheer = 0f;
		if (anim && now - jumpAt < 600L) {
			float j = (now - jumpAt) / 600f;
			jump = 4f * j * (1f - j) * 9f;
			cheer = (float) Math.sin(j * Math.PI);
		}
		float wave = 0f;
		if (anim && now >= waveAt) {
			float w = (now - waveAt) / (float) WAVE_TIME;
			if (w >= 1f) {
				waveAt = now + WAVE_EVERY;
			} else {
				wave = PaneAnim.clamp01(Math.min(w, 1f - w) * 5f);
			}
		}

		float armW = slim ? 3f : 4f;
		float roll = anim ? armRoll(t) : 0f;
		float pitch = anim ? armPitch(t) : 0f;
		float rightRz = -roll + wave * (-2.45f + 0.32f * (float) Math.sin(t * 10f)) - cheer * 2.6f;
		float leftRz = roll + cheer * 2.6f;

		List<Part> parts = parts(armW, pitch * (1 - wave), rightRz, -pitch, leftRz, headPitch, headYaw, wave * 0.08f);

		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		m.translate(px, py);
		m.scale(1f, 0.5f);
		PaneScene.soft(c, 0f, 0f, unit * 10f * (1f - jump / 30f), 0xA0000008);
		m.popMatrix();

		flatOrSolid(c, skin, slim, parts, px, py - jump * unit, unit);
	}

	/** The game's idle arm movement (ArmPosing.swingArm): t in seconds, the game counts in ticks. */
	private static float armRoll(float t) {
		return (float) Math.cos(t * 20f * 0.09f) * 0.05f + 0.05f;
	}

	private static float armPitch(float t) {
		return (float) Math.sin(t * 20f * 0.067f) * 0.05f;
	}

	void model(DrawContext c, Identifier skin, boolean slim, float px, float py, float unit, float turn, float pitch) {
		camera(pitch);
		ease();
		long now = System.currentTimeMillis();
		float j = PaneAnim.enabled() && now - jumpAt < 600L ? (now - jumpAt) / 600f : -1f;
		// 11 skin pixels at the top: the game's jump, a little lower so the head stays in the frame
		float jump = j < 0f ? 0f : hop(j) / 1.252f * 11f;
		yaw = turn;
		swing(turn, pitch, j);
		// the numbers of the game's sprint: one step in about 0.47 s, legs swing further than arms
		double phase = (now % 600_000L) / 75.0;
		float step = (float) Math.sin(phase) * run;
		stride = step * 1.4f;
		lean = 0.14f * run;
		float bob = j < 0f ? Math.abs((float) Math.cos(phase)) * 0.9f * run : 0f;
		// standing still it idles like in the game; sprinting takes over smoothly
		float still = idle && PaneAnim.enabled() ? 1f - run : 0f;
		float t = (now % 3_600_000L) / 1000f;
		float roll = armRoll(t) * still + 0.06f * (1f - still);
		float armSwing = armPitch(t) * still;
		List<Part> parts = parts(slim ? 3f : 4f, armSwing - step, -roll, step - armSwing, roll, -0.1f * run, 0f, 0f);
		flatOrSolid(c, skin, slim, parts, px, py - (jump + bob) * unit, unit);
	}

	private void flatOrSolid(DrawContext c, Identifier skin, boolean slim, List<Part> parts, float px, float py,
			float unit) {
		if (solid(c, skin, slim, parts, px, py, unit)) {
			return;
		}
		// seen from the front the cape is behind the figure, seen from the back it is in front
		boolean back = Math.cos(yaw) < 0;
		if (!back) {
			cape(c, px, py, unit);
		}
		for (Part p : parts) {
			box(c, skin, p, p.u(), p.v(), 0f, px, py, unit);
			box(c, skin, p, p.ou(), p.ov(), 0.3f, px, py, unit);
		}
		if (back) {
			cape(c, px, py, unit);
		}
	}

	/** The cape hangs from the top of the back and swings out from there, as in the game. */
	private Part capePart() {
		long now = System.currentTimeMillis();
		// at rest 6 degrees off the back; sprinting about 48 degrees, moving a little with every step
		float sprint = 0.84f + 0.055f * (float) Math.sin((now % 600_000L) / 75.0);
		float fly = 0.105f + (sprint - 0.105f) * run;
		fly = Math.max(0.06f, Math.min(1.5f, fly + lift));
		return new Part(-5, 8, -3.4f, 10, 16, 1, 0, 0, 0, 0, 0, 24, fly, 0, sway, -2.4f);
	}

	private void cape(DrawContext c, float px, float py, float unit) {
		Identifier id = cape ? PaneCape.menuTexture() : null;
		if (wing > 0.5f) {
			wings(c, id, px, py, unit);
			return;
		}
		if (id == null) {
			return;
		}
		// changing to elytra: the cape first rolls up into the shoulders, then the wings unfold
		float size = 1f - 2f * wing;
		Part p = capePart();
		float x0 = -5 * size, x1 = 5 * size, y0 = 24 - 16 * size, y1 = 24, z0 = -3.4f, z1 = -2.4f;
		// the outside of the cape (at 1,1 of the texture) is the side you see from behind
		face(c, id, p, px, py, unit, x1, y1, z0, x0, y1, z0, x1, y0, z0, 1, 1, 10, 16, 32);
		face(c, id, p, px, py, unit, x0, y1, z1, x1, y1, z1, x0, y0, z1, 12, 1, 10, 16, 32);
		face(c, id, p, px, py, unit, x0, y1, z0, x0, y1, z1, x0, y0, z0, 0, 1, 1, 16, 32);
		face(c, id, p, px, py, unit, x1, y1, z1, x1, y1, z0, x1, y0, z1, 11, 1, 1, 16, 32);
		face(c, id, p, px, py, unit, x0, y1, z0, x1, y1, z0, x0, y1, z1, 1, 0, 10, 1, 32);
		face(c, id, p, px, py, unit, x0, y0, z1, x1, y0, z1, x0, y0, z0, 11, 0, 10, 1, 32);
	}

	/** The cape or elytra as faces of the depth renderer, so the body and the cape hide each other properly. */
	private void back(List<PaneRaster.Face> faces) {
		Identifier own = cape ? PaneCape.menuTexture() : null;
		if (wing > 0.5f) {
			Identifier id = own != null && PaneCape.wings(own) ? own
				: Identifier.ofVanilla("textures/entity/equipment/wings/elytra.png");
			PaneRaster.Tex tex = PaneSkinLayers.image(id);
			if (tex == null) {
				return;
			}
			wingFaces(faces, tex, wingPart(1), false);
			wingFaces(faces, tex, wingPart(-1), true);
			return;
		}
		PaneRaster.Tex tex = own == null ? null : PaneSkinLayers.image(own);
		if (tex == null) {
			return;
		}
		float size = 1f - 2f * wing;
		Part p = capePart();
		float x0 = -5 * size, x1 = 5 * size, y0 = 24 - 16 * size, y1 = 24, z0 = -3.4f, z1 = -2.4f;
		// HD capes are the same layout, only larger
		int k = Math.max(1, tex.w() / 64);
		add(faces, place(p, x1, y1, z0), place(p, x0, y1, z0), place(p, x1, y0, z0), k, k, 10 * k, 16 * k, 0f, tex, false);
		add(faces, place(p, x0, y1, z1), place(p, x1, y1, z1), place(p, x0, y0, z1), 12 * k, k, 10 * k, 16 * k, -0.06f, tex, false);
		add(faces, place(p, x0, y1, z0), place(p, x0, y1, z1), place(p, x0, y0, z0), 0, k, k, 16 * k, 0f, tex, false);
		add(faces, place(p, x1, y1, z1), place(p, x1, y1, z0), place(p, x1, y0, z1), 11 * k, k, k, 16 * k, 0f, tex, false);
		add(faces, place(p, x0, y1, z0), place(p, x1, y1, z0), place(p, x0, y1, z1), k, 0, 10 * k, k, 0.06f, tex, false);
		add(faces, place(p, x0, y0, z1), place(p, x1, y0, z1), place(p, x0, y0, z0), 11 * k, 0, 10 * k, k, -0.14f, tex, false);
	}

	private void wingFaces(List<PaneRaster.Face> faces, PaneRaster.Tex tex, Part p, boolean mirror) {
		float x0 = p.x0(), x1 = p.x0() + p.w(), y0 = p.y0(), y1 = p.y0() + p.h(), z = p.z0();
		int k = Math.max(1, tex.w() / 64);
		int w = (mirror ? -10 : 10) * k;
		add(faces, place(p, x1, y1, z), place(p, x0, y1, z), place(p, x1, y0, z), (mirror ? 46 : 36) * k, 2 * k, w, 20 * k,
			0f, tex, false);
		add(faces, place(p, x0, y1, z), place(p, x1, y1, z), place(p, x0, y0, z), (mirror ? 36 : 46) * k, 2 * k, -w, 20 * k,
			-0.06f, tex, false);
	}

	/** One folded wing, growing out of the shoulders while it appears. */
	private Part wingPart(int side) {
		float size = PaneAnim.clamp01(2f * wing - 1f);
		return new Part(-5 * size, 24 - 20 * size, -3.6f, 10 * size, 20 * size, 1, 0, 0, 0, 0, 5 * side, 24, 0, 0,
			0.26f * size * side);
	}

	private static int textures;
	private Identifier canvasId;
	private NativeImageBackedTexture canvas;
	private int[] out;
	/** What the texture holds now, so only changed pixels are written. */
	private int[] written;
	private float[] depth;
	private int[] large;
	private int canvasW, canvasH;
	private long drawn;

	/** Draws the whole figure with a depth buffer; false when the flat drawing has to be used. */
	private boolean solid(DrawContext c, Identifier skin, boolean slim, List<Part> parts, float px, float py,
			float unit) {
		// the large figures always use this renderer; without 3D layers the outer layer is simply flat
		if (!layers) {
			return false;
		}
		int[] pixels = PaneSkinLayers.pixels(skin);
		if (pixels == null) {
			return false;
		}
		List<PaneRaster.Face> faces = new ArrayList<>();
		PaneRaster.Tex tex = new PaneRaster.Tex(pixels, 64, 64);
		back(faces);
		for (Part p : parts) {
			flat(faces, p, p.u(), p.v(), 0f, tex, true);
			int index = p.y0() == 24 ? PaneSkinLayers.HEAD
				: p.y0() == 0 ? (p.x0() < -1 ? PaneSkinLayers.RIGHT_LEG : PaneSkinLayers.LEFT_LEG)
				: p.pivotX() == 0 ? PaneSkinLayers.BODY
				: (p.pivotX() < 0 ? PaneSkinLayers.RIGHT_ARM : PaneSkinLayers.LEFT_ARM);
			List<PaneSkinLayers.Quad> quads = PaneSkinLayers.wants(index)
				? PaneSkinLayers.quads(skin, index, slim) : null;
			if (quads == null) {
				flat(faces, p, p.ou(), p.ov(), 0.3f, tex, false);
				continue;
			}
			for (PaneSkinLayers.Quad q : quads) {
				float[] v = q.p();
				float[] a = place(p, p.x0() + v[0], p.y0() + v[1], p.z0() + v[2]);
				float[] b = place(p, p.x0() + v[3], p.y0() + v[4], p.z0() + v[5]);
				float[] d = place(p, p.x0() + v[9], p.y0() + v[10], p.z0() + v[11]);
				add(faces, a, b, d, q.u(), q.v(), 1, 1, q.ny() > 0f ? 0.08f : (q.ny() < 0f ? -0.18f : 0f), tex, false);
			}
		}
		// one canvas pixel per screen pixel
		float scale = Math.min(34f, unit * PaneUi.px);
		int w = (int) Math.ceil(40f * scale);
		int h = (int) Math.ceil(64f * scale);
		// painted larger and averaged down for smooth edges, unless the figure is huge
		int smooth = w * h <= 900_000 ? 2 : 1;
		if (canvas == null || w != canvasW || h != canvasH) {
			canvasW = w;
			canvasH = h;
			out = new int[w * h];
			written = new int[w * h];
			depth = null;
			if (canvasId == null) {
				canvasId = Identifier.of("pane", "figure/" + (textures++));
			}
			canvas = new NativeImageBackedTexture(canvasId::toString, new NativeImage(w, h, true));
			MinecraftClient.getInstance().getTextureManager().registerTexture(canvasId, canvas);
			drawn = 0L;
		}
		long key = 31L * faces.hashCode() + pixels.hashCode();
		// every frame that differs, so the movement is as smooth as the game itself
		if (key != drawn) {
			drawn = key;
			if (depth == null || depth.length != w * h * smooth * smooth) {
				depth = new float[w * h * smooth * smooth];
				large = smooth == 1 ? null : new int[w * h * smooth * smooth];
			}
			PaneRaster.render(smooth == 1 ? out : large, depth, w * smooth, h * smooth, faces, 20f * scale * smooth,
				56f * scale * smooth, scale * smooth);
			if (smooth > 1) {
				PaneRaster.shrink(large, out, w, h, smooth);
			}
			NativeImage image = canvas.getImage();
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int i = y * w + x;
					if (out[i] != written[i]) {
						written[i] = out[i];
						image.setColorArgb(x, y, out[i]);
					}
				}
			}
			canvas.upload();
		}
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		// on whole screen pixels, otherwise the edges shimmer
		m.translate(Math.round((px - 20f * unit) * PaneUi.px) / PaneUi.px,
			Math.round((py - 56f * unit) * PaneUi.px) / PaneUi.px);
		m.scale(unit / scale, unit / scale);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, canvasId, 0, 0, 0f, 0f, w, h, w, h, PaneUi.a(0xFFFFFFFF));
		m.popMatrix();
		return true;
	}

	/** The six faces of one box, the same as {@link #box} draws. */
	private void flat(List<PaneRaster.Face> faces, Part p, int u, int v, float grow, PaneRaster.Tex tex,
			boolean opaque) {
		float x0 = p.x0() - grow, x1 = p.x0() + p.w() + grow;
		float y0 = p.y0() - grow, y1 = p.y0() + p.h() + grow;
		float z0 = p.z0() - grow, z1 = p.z0() + p.d() + grow;
		int w = (int) p.w(), h = (int) p.h(), d = (int) p.d();
		add(faces, place(p, x0, y1, z1), place(p, x1, y1, z1), place(p, x0, y0, z1), u + d, v + d, w, h, 0f, tex, opaque);
		add(faces, place(p, x1, y1, z0), place(p, x0, y1, z0), place(p, x1, y0, z0), u + d + w + d, v + d, w, h, 0f, tex, opaque);
		add(faces, place(p, x0, y1, z0), place(p, x0, y1, z1), place(p, x0, y0, z0), u, v + d, d, h, 0f, tex, opaque);
		add(faces, place(p, x1, y1, z1), place(p, x1, y1, z0), place(p, x1, y0, z1), u + d + w, v + d, d, h, 0f, tex, opaque);
		add(faces, place(p, x0, y1, z0), place(p, x1, y1, z0), place(p, x0, y1, z1), u + d, v, w, d, 0.06f, tex, opaque);
		add(faces, place(p, x0, y0, z1), place(p, x1, y0, z1), place(p, x0, y0, z0), u + d + w, v, w, d, -0.14f, tex, opaque);
	}

	private void add(List<PaneRaster.Face> faces, float[] a, float[] b, float[] d, int u, int v, int tw, int th,
			float shade, PaneRaster.Tex tex, boolean opaque) {
		float x = a[0], y = -((a[1] - mid) * cosP - a[2] * sinP + mid), z = a[2] * cosP + a[1] * sinP;
		float ux = b[0] - x, uy = -((b[1] - mid) * cosP - b[2] * sinP + mid) - y;
		float vx = d[0] - x, vy = -((d[1] - mid) * cosP - d[2] * sinP + mid) - y;
		// light from above, in front and a little to the right, so every side of the figure can be told apart
		float ex = b[0] - a[0], ey = b[1] - a[1], ez = b[2] - a[2];
		float fx = d[0] - a[0], fy = d[1] - a[1], fz = d[2] - a[2];
		float nx = fy * ez - fz * ey, ny = fz * ex - fx * ez, nz = fx * ey - fy * ex;
		float length = (float) Math.max(0.0001, Math.sqrt(nx * nx + ny * ny + nz * nz));
		float facing = (nx * 0.34f + ny * 0.72f + nz * 0.6f) / length;
		float light = PaneAnim.clamp01(0.7f + 0.48f * Math.max(0f, facing) + shade * 0.25f);
		faces.add(new PaneRaster.Face(x, y, z, ux, uy, b[2] * cosP + b[1] * sinP - z, vx, vy,
			d[2] * cosP + d[1] * sinP - z, u, v, tw, th, light, tex, opaque));
	}

	private void camera(float pitch) {
		cosP = (float) Math.cos(pitch);
		sinP = (float) Math.sin(pitch);
	}

	private List<Part> parts(float armW, float rightRx, float rightRz, float leftRx, float leftRz, float headRx,
			float headRy, float headRz) {
		List<Part> parts = new ArrayList<>();
		parts.add(new Part(-4, 0, -2, 4, 12, 4, 0, 16, 0, 32, -2, 12, stride, 0, -0.02f));
		parts.add(new Part(0, 0, -2, 4, 12, 4, 16, 48, 0, 48, 2, 12, -stride, 0, 0.02f));
		parts.add(new Part(-4, 12, -2, 8, 12, 4, 16, 16, 16, 32, 0, 12, 0, 0, 0));
		parts.add(new Part(-4 - armW, 12, -2, armW, 12, 4, 40, 16, 40, 32, -5, 22, rightRx, 0, rightRz));
		parts.add(new Part(4, 12, -2, armW, 12, 4, 32, 48, 48, 48, 5, 22, leftRx, 0, leftRz));
		parts.add(new Part(-4, 24, -4, 8, 8, 8, 0, 0, 32, 0, 0, 24, headRx, headRy, headRz));
		// painter's order: far parts first
		parts.sort(Comparator.comparingDouble(this::depth));
		return parts;
	}

	private double depth(Part p) {
		float[] v = place(p, p.x0() + p.w() / 2f, p.y0() + p.h() / 2f, p.z0() + p.d() / 2f);
		// legs always go under the body, the head always over it
		// seen from below it is the other way round
		float bias = (p.y0() == 0 ? -100f : (p.y0() == 24 ? 100f : 0f)) * (sinP < -0.2f ? -1f : 1f);
		return v[2] * cosP + v[1] * sinP + bias;
	}

	/** Part rotation around its pivot, then the body rotation. Returns {right, up, towards camera}. */
	private float[] place(Part p, float x, float y, float z) {
		float dx = x - p.pivotX(), dy = y - p.pivotY(), dz = z - p.pivotZ();
		float cos = (float) Math.cos(p.rx()), sin = (float) Math.sin(p.rx());
		float ty = dy * cos - dz * sin;
		dz = dy * sin + dz * cos;
		dy = ty;
		cos = (float) Math.cos(p.rz());
		sin = (float) Math.sin(p.rz());
		float tx = dx * cos - dy * sin;
		dy = dx * sin + dy * cos;
		dx = tx;
		cos = (float) Math.cos(p.ry());
		sin = (float) Math.sin(p.ry());
		tx = dx * cos + dz * sin;
		dz = -dx * sin + dz * cos;
		dx = tx + p.pivotX();
		dy += p.pivotY();
		dz += p.pivotZ();
		// leaning around the hips; the legs (they start at 0) stay where they are
		if (lean != 0f && p.y0() > 0) {
			cos = (float) Math.cos(lean);
			sin = (float) Math.sin(lean);
			ty = (dy - 12f) * cos - dz * sin;
			dz = (dy - 12f) * sin + dz * cos;
			dy = ty + 12f;
		}
		cos = (float) Math.cos(yaw);
		sin = (float) Math.sin(yaw);
		return new float[] {dx * cos + dz * sin, dy, -dx * sin + dz * cos};
	}

	/** The folded elytra: two wings of 10 by 20 that hang from the shoulders. */
	private void wings(DrawContext c, Identifier own, float px, float py, float unit) {
		// like in game: a cape without painted wings leaves the normal elytra
		Identifier id = own != null && PaneCape.wings(own) ? own
			: Identifier.ofVanilla("textures/entity/equipment/wings/elytra.png");
		Part left = wingPart(1);
		Part right = wingPart(-1);
		// the wing further from the camera first
		boolean leftFirst = Math.sin(yaw) * Math.cos(yaw) > 0;
		wing(c, id, leftFirst ? left : right, !leftFirst, px, py, unit);
		wing(c, id, leftFirst ? right : left, leftFirst, px, py, unit);
	}

	private void wing(DrawContext c, Identifier id, Part p, boolean mirror, float px, float py, float unit) {
		float x0 = p.x0(), x1 = p.x0() + p.w(), y0 = p.y0(), y1 = p.y0() + p.h(), z = p.z0();
		// a flat wing; only the side that faces the camera is drawn
		face(c, id, p, px, py, unit, x1, y1, z, x0, y1, z, x1, y0, z, mirror ? 46 : 36, 2, mirror ? -10 : 10, 20, 32);
		face(c, id, p, px, py, unit, x0, y1, z, x1, y1, z, x0, y0, z, mirror ? 36 : 46, 2, mirror ? 10 : -10, 20, 32);
	}

	private void box(DrawContext c, Identifier skin, Part p, int u, int v, float grow, float px, float py, float unit) {
		float x0 = p.x0() - grow, x1 = p.x0() + p.w() + grow;
		float y0 = p.y0() - grow, y1 = p.y0() + p.h() + grow;
		float z0 = p.z0() - grow, z1 = p.z0() + p.d() + grow;
		int w = (int) p.w(), h = (int) p.h(), d = (int) p.d();
		// corners per face: texture top-left, top-right, bottom-left
		face(c, skin, p, px, py, unit, x0, y1, z1, x1, y1, z1, x0, y0, z1, u + d, v + d, w, h, 64);
		face(c, skin, p, px, py, unit, x1, y1, z0, x0, y1, z0, x1, y0, z0, u + d + w + d, v + d, w, h, 64);
		face(c, skin, p, px, py, unit, x0, y1, z0, x0, y1, z1, x0, y0, z0, u, v + d, d, h, 64);
		face(c, skin, p, px, py, unit, x1, y1, z1, x1, y1, z0, x1, y0, z1, u + d + w, v + d, d, h, 64);
		face(c, skin, p, px, py, unit, x0, y1, z0, x1, y1, z0, x0, y1, z1, u + d, v, w, d, 64);
		face(c, skin, p, px, py, unit, x0, y0, z1, x1, y0, z1, x0, y0, z0, u + d + w, v, w, d, 64);
	}

	private void face(DrawContext c, Identifier skin, Part p, float px, float py, float unit,
			float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
			int u, int v, int tw, int th, int textureHeight) {
		float[] a = place(p, ax, ay, az), b = place(p, bx, by, bz), d = place(p, cx, cy, cz);
		float x = px + a[0] * unit, y = py - ((a[1] - mid) * cosP - a[2] * sinP + mid) * unit;
		float ux = px + b[0] * unit - x, uy = py - ((b[1] - mid) * cosP - b[2] * sinP + mid) * unit - y;
		float vx = px + d[0] * unit - x, vy = py - ((d[1] - mid) * cosP - d[2] * sinP + mid) * unit - y;
		if (ux * vy - uy * vx <= 0.01f) {
			return;
		}
		// simple light: warm from the campfire on the right, cool in the shade
		float side = ux / (float) Math.max(0.001, Math.hypot(ux, uy));
		float light = PaneAnim.clamp01(0.86f + 0.14f * side + (uy < -0.01f * unit ? 0.06f : 0f));
		int color = 0xFF000000 | ((int) (255 * light) << 16) | ((int) (240 * light) << 8) | (int) (238 * light);

		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		int width = Math.abs(tw);
		m.mul(new Matrix3x2f(ux / width, uy / width, vx / th, vy / th, x, y));
		c.drawTexture(RenderPipelines.GUI_TEXTURED, skin, 0, 0, (float) u, (float) v, width, th, tw, th, 64, textureHeight,
			PaneUi.a(color));
		m.popMatrix();
	}
}
