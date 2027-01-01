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

/**
 * Your own skin as a little figure standing in the menu world. It is drawn with the same projection as the
 * world (each skin face is one affine-transformed quad) and it breathes, looks at the cursor, waves and jumps.
 */
final class PanePlayer {
	/** How far the camera looks down on the figure in the menu world. */
	private static final float WORLD_PITCH = (float) Math.toRadians(32);
	private static final long WAVE_EVERY = 11_000L;
	private static final long WAVE_TIME = 2_400L;

	/** Body rotation, changed by dragging the figure. */
	float yaw = 0.2f;
	/** Draws the outer skin layer as blocks, when that client mod is on. */
	boolean layers = true;
	/** Shows your cape on the figure. */
	boolean cape = true;
	/** Shows elytra wings instead of the cape. */
	boolean elytra;
	private long jumpAt;
	private long waveAt = System.currentTimeMillis() + 1_200L;
	private float headYaw;
	private float headPitch;
	private float cosP = (float) Math.cos(WORLD_PITCH);
	private float sinP = (float) Math.sin(WORLD_PITCH);

	private record Part(float x0, float y0, float z0, float w, float h, float d, int u, int v, int ou, int ov,
			float pivotX, float pivotY, float rx, float ry, float rz) {
	}

	void jump() {
		jumpAt = System.currentTimeMillis();
		waveAt = jumpAt + 500L;
	}

	/**
	 * @param px     screen position of the feet
	 * @param unit   screen units per skin pixel
	 * @param lookX  cursor position relative to the head, -1..1
	 */
	void draw(DrawContext c, Identifier skin, boolean slim, float px, float py, float unit, float lookX, float lookY,
			float dt) {
		camera(WORLD_PITCH);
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
		float breathe = (float) Math.sin(t * 2.1f);
		float swing = (float) Math.sin(t * 1.3f) * 0.05f;

		float armW = slim ? 3f : 4f;
		float rightRz = -0.05f - 0.03f * breathe + wave * (-2.45f + 0.32f * (float) Math.sin(t * 10f)) - cheer * 2.6f;
		float leftRz = 0.05f + 0.03f * breathe + cheer * 2.6f;
		float nod = 0.015f * breathe;

		List<Part> parts = parts(armW, swing * (1 - wave), rightRz, -swing, leftRz, headPitch + nod, headYaw, wave * 0.08f);

		// soft shadow on the ground
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		m.translate(px, py);
		m.scale(1f, 0.5f);
		PaneScene.soft(c, 0f, 0f, unit * 10f * (1f - jump / 30f), 0xA0000008);
		m.popMatrix();

		// seen from the front the cape is behind the figure, seen from the back it is in front
		boolean back = Math.cos(yaw) < 0;
		if (!back) {
			cape(c, px, py - jump * unit, unit);
		}
		if (!solid(c, skin, slim, parts, px, py - jump * unit, unit)) {
			for (Part p : parts) {
				box(c, skin, p, p.u(), p.v(), 0f, px, py - jump * unit, unit);
				box(c, skin, p, p.ou(), p.ov(), 0.3f, px, py - jump * unit, unit);
			}
		}
		if (back) {
			cape(c, px, py - jump * unit, unit);
		}
	}

	/** A still figure for the wardrobe, turned to {@code turn} and seen from a little above. */
	void model(DrawContext c, Identifier skin, boolean slim, float px, float py, float unit, float turn, float pitch) {
		camera(pitch);
		yaw = turn;
		List<Part> still = parts(slim ? 3f : 4f, 0f, -0.06f, 0f, 0.06f, 0f, 0f, 0f);
		boolean back = Math.cos(yaw) < 0;
		if (!back) {
			cape(c, px, py, unit);
		}
		if (!solid(c, skin, slim, still, px, py, unit)) {
			for (Part p : still) {
				box(c, skin, p, p.u(), p.v(), 0f, px, py, unit);
				box(c, skin, p, p.ou(), p.ov(), 0.3f, px, py, unit);
			}
		}
		if (back) {
			cape(c, px, py, unit);
		}
	}

	/** The cape hangs behind the body: 10 wide, 16 long, 1 thick, on a 64x32 texture. */
	private void cape(DrawContext c, float px, float py, float unit) {
		Identifier id = cape ? PaneCape.menuTexture() : null;
		if (elytra) {
			wings(c, id, px, py, unit);
			return;
		}
		if (id == null) {
			return;
		}
		Part p = new Part(-5, 8, -3.3f, 10, 16, 1, 0, 0, 0, 0, 0, 24, 0, 0, 0);
		float x0 = -5, x1 = 5, y0 = 8, y1 = 24, z0 = -3.3f, z1 = -2.3f;
		// the outside of the cape (at 1,1 of the texture) is the side you see from behind
		face(c, id, p, px, py, unit, x1, y1, z0, x0, y1, z0, x1, y0, z0, 1, 1, 10, 16, 32);
		face(c, id, p, px, py, unit, x0, y1, z1, x1, y1, z1, x0, y0, z1, 12, 1, 10, 16, 32);
		face(c, id, p, px, py, unit, x0, y1, z0, x0, y1, z1, x0, y0, z0, 0, 1, 1, 16, 32);
		face(c, id, p, px, py, unit, x1, y1, z1, x1, y1, z0, x1, y0, z1, 11, 1, 1, 16, 32);
		face(c, id, p, px, py, unit, x0, y1, z0, x1, y1, z0, x0, y1, z1, 1, 0, 10, 1, 32);
	}

	// ------------------------------------------------------------------ with 3D layers
	private static int textures;
	private Identifier canvasId;
	private NativeImageBackedTexture canvas;
	private int[] out;
	private float[] depth;
	private int canvasW, canvasH;
	private long drawn;
	private long drawnAt;

	/** Draws the whole figure with a depth buffer; false when the flat drawing has to be used. */
	private boolean solid(DrawContext c, Identifier skin, boolean slim, List<Part> parts, float px, float py,
			float unit) {
		if (!layers || !PaneConfig.get().skinLayers) {
			return false;
		}
		int[] pixels = PaneSkinLayers.pixels(skin);
		if (pixels == null) {
			return false;
		}
		List<PaneRaster.Face> faces = new ArrayList<>();
		for (Part p : parts) {
			flat(faces, p, p.u(), p.v(), 0f);
			int index = p.y0() == 24 ? PaneSkinLayers.HEAD
				: p.y0() == 0 ? (p.x0() < -1 ? PaneSkinLayers.RIGHT_LEG : PaneSkinLayers.LEFT_LEG)
				: p.pivotX() == 0 ? PaneSkinLayers.BODY
				: (p.pivotX() < 0 ? PaneSkinLayers.RIGHT_ARM : PaneSkinLayers.LEFT_ARM);
			List<PaneSkinLayers.Quad> quads = PaneSkinLayers.wants(index)
				? PaneSkinLayers.quads(skin, index, slim) : null;
			if (quads == null) {
				flat(faces, p, p.ou(), p.ov(), 0.3f);
				continue;
			}
			for (PaneSkinLayers.Quad q : quads) {
				float[] v = q.p();
				float[] a = place(p, p.x0() + v[0], p.y0() + v[1], p.z0() + v[2]);
				float[] b = place(p, p.x0() + v[3], p.y0() + v[4], p.z0() + v[5]);
				float[] d = place(p, p.x0() + v[9], p.y0() + v[10], p.z0() + v[11]);
				add(faces, a, b, d, q.u(), q.v(), 1, 1, q.ny() > 0f ? 0.08f : (q.ny() < 0f ? -0.18f : 0f));
			}
		}
		// one texture pixel per screen pixel, so the blocks are as sharp as the flat figure
		float scale = Math.min(34f, unit * PaneUi.px);
		int w = (int) Math.ceil(40f * scale);
		int h = (int) Math.ceil(52f * scale);
		if (canvas == null || w != canvasW || h != canvasH) {
			canvasW = w;
			canvasH = h;
			out = new int[w * h];
			depth = new float[w * h];
			if (canvasId == null) {
				canvasId = Identifier.of("pane", "figure/" + (textures++));
			}
			canvas = new NativeImageBackedTexture(canvasId::toString, new NativeImage(w, h, true));
			MinecraftClient.getInstance().getTextureManager().registerTexture(canvasId, canvas);
			drawn = 0L;
		}
		long key = 31L * faces.hashCode() + pixels.hashCode();
		// painted on the CPU, so at most about 30 times a second; in between the last picture is reused
		long time = System.nanoTime();
		if (key != drawn && (drawn == 0L || time - drawnAt >= 33_000_000L)) {
			drawn = key;
			drawnAt = time;
			PaneRaster.render(out, depth, w, h, pixels, faces, 20f * scale, 44f * scale, scale);
			NativeImage image = canvas.getImage();
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					image.setColorArgb(x, y, out[y * w + x]);
				}
			}
			canvas.upload();
		}
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		// on whole screen pixels, otherwise the edges shimmer
		m.translate(Math.round((px - 20f * unit) * PaneUi.px) / PaneUi.px,
			Math.round((py - 44f * unit) * PaneUi.px) / PaneUi.px);
		m.scale(unit / scale, unit / scale);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, canvasId, 0, 0, 0f, 0f, w, h, w, h, PaneUi.a(0xFFFFFFFF));
		m.popMatrix();
		return true;
	}

	/** The six faces of one box, the same as {@link #box} draws. */
	private void flat(List<PaneRaster.Face> faces, Part p, int u, int v, float grow) {
		float x0 = p.x0() - grow, x1 = p.x0() + p.w() + grow;
		float y0 = p.y0() - grow, y1 = p.y0() + p.h() + grow;
		float z0 = p.z0() - grow, z1 = p.z0() + p.d() + grow;
		int w = (int) p.w(), h = (int) p.h(), d = (int) p.d();
		add(faces, place(p, x0, y1, z1), place(p, x1, y1, z1), place(p, x0, y0, z1), u + d, v + d, w, h, 0f);
		add(faces, place(p, x1, y1, z0), place(p, x0, y1, z0), place(p, x1, y0, z0), u + d + w + d, v + d, w, h, 0f);
		add(faces, place(p, x0, y1, z0), place(p, x0, y1, z1), place(p, x0, y0, z0), u, v + d, d, h, 0f);
		add(faces, place(p, x1, y1, z1), place(p, x1, y1, z0), place(p, x1, y0, z1), u + d + w, v + d, d, h, 0f);
		add(faces, place(p, x0, y1, z0), place(p, x1, y1, z0), place(p, x0, y1, z1), u + d, v, w, d, 0.06f);
		add(faces, place(p, x0, y0, z1), place(p, x1, y0, z1), place(p, x0, y0, z0), u + d + w, v, w, d, -0.14f);
	}

	/** a, b, d: texture top-left, top-right and bottom-left, in figure space. */
	private void add(List<PaneRaster.Face> faces, float[] a, float[] b, float[] d, int u, int v, int tw, int th,
			float shade) {
		float x = a[0], y = -(a[1] * cosP - a[2] * sinP), z = a[2] * cosP + a[1] * sinP;
		float ux = b[0] - x, uy = -(b[1] * cosP - b[2] * sinP) - y;
		float vx = d[0] - x, vy = -(d[1] * cosP - d[2] * sinP) - y;
		float side = ux / (float) Math.max(0.001, Math.hypot(ux, uy));
		float light = PaneAnim.clamp01(0.86f + 0.14f * side + shade);
		faces.add(new PaneRaster.Face(x, y, z, ux, uy, b[2] * cosP + b[1] * sinP - z, vx, vy,
			d[2] * cosP + d[1] * sinP - z, u, v, tw, th, light));
	}

	private void camera(float pitch) {
		cosP = (float) Math.cos(pitch);
		sinP = (float) Math.sin(pitch);
	}

	/** The six body parts, sorted far to near. */
	private List<Part> parts(float armW, float rightRx, float rightRz, float leftRx, float leftRz, float headRx,
			float headRy, float headRz) {
		List<Part> parts = new ArrayList<>();
		// legs
		parts.add(new Part(-4, 0, -2, 4, 12, 4, 0, 16, 0, 32, -2, 12, 0, 0, -0.02f));
		parts.add(new Part(0, 0, -2, 4, 12, 4, 16, 48, 0, 48, 2, 12, 0, 0, 0.02f));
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
		float bias = p.y0() == 0 ? -100f : (p.y0() == 24 ? 100f : 0f);
		return v[2] * cosP + v[1] * sinP + bias;
	}

	/** Part rotation around its pivot, then the body rotation. Returns {right, up, towards camera}. */
	private float[] place(Part p, float x, float y, float z) {
		float dx = x - p.pivotX(), dy = y - p.pivotY(), dz = z;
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
		cos = (float) Math.cos(yaw);
		sin = (float) Math.sin(yaw);
		return new float[] {dx * cos + dz * sin, dy, -dx * sin + dz * cos};
	}

	/** The folded elytra: two wings of 10 by 20 that hang from the shoulders. */
	private void wings(DrawContext c, Identifier own, float px, float py, float unit) {
		// like in game: a cape without painted wings leaves the normal elytra
		Identifier id = own != null && PaneCape.wings(own) ? own
			: Identifier.ofVanilla("textures/entity/equipment/wings/elytra.png");
		Part left = new Part(-5, 4, -3.6f, 10, 20, 1, 0, 0, 0, 0, 5, 24, 0, 0, 0.26f);
		Part right = new Part(-5, 4, -3.6f, 10, 20, 1, 0, 0, 0, 0, -5, 24, 0, 0, -0.26f);
		// the wing further from the camera first
		boolean leftFirst = Math.sin(yaw) * Math.cos(yaw) > 0;
		wing(c, id, leftFirst ? left : right, !leftFirst, px, py, unit);
		wing(c, id, leftFirst ? right : left, leftFirst, px, py, unit);
	}

	private void wing(DrawContext c, Identifier id, Part p, boolean mirror, float px, float py, float unit) {
		float x0 = p.x0(), x1 = p.x0() + p.w(), y0 = p.y0(), y1 = p.y0() + p.h(), z = p.z0();
		// a flat wing; only the side that faces the camera is drawn
		face(c, id, p, px, py, unit, x1, y1, z, x0, y1, z, x1, y0, z, mirror ? 46 : 36, 2, mirror ? -10 : 10, 20, 32);
		face(c, id, p, px, py, unit, x0, y1, z, x1, y1, z, x0, y0, z, mirror ? 34 : 24, 2, mirror ? -10 : 10, 20, 32);
	}

	private void box(DrawContext c, Identifier skin, Part p, int u, int v, float grow, float px, float py, float unit) {
		float x0 = p.x0() - grow, x1 = p.x0() + p.w() + grow;
		float y0 = p.y0() - grow, y1 = p.y0() + p.h() + grow;
		float z0 = p.z0() - grow, z1 = p.z0() + p.d() + grow;
		int w = (int) p.w(), h = (int) p.h(), d = (int) p.d();
		// corners per face: texture top-left, top-right, bottom-left
		face(c, skin, p, px, py, unit, x0, y1, z1, x1, y1, z1, x0, y0, z1, u + d, v + d, w, h, 64);           // front
		face(c, skin, p, px, py, unit, x1, y1, z0, x0, y1, z0, x1, y0, z0, u + d + w + d, v + d, w, h, 64);   // back
		face(c, skin, p, px, py, unit, x0, y1, z0, x0, y1, z1, x0, y0, z0, u, v + d, d, h, 64);               // right
		face(c, skin, p, px, py, unit, x1, y1, z1, x1, y1, z0, x1, y0, z1, u + d + w, v + d, d, h, 64);       // left
		face(c, skin, p, px, py, unit, x0, y1, z0, x1, y1, z0, x0, y1, z1, u + d, v, w, d, 64);               // top
		face(c, skin, p, px, py, unit, x0, y0, z1, x1, y0, z1, x0, y0, z0, u + d + w, v, w, d, 64);           // bottom
	}

	private void face(DrawContext c, Identifier skin, Part p, float px, float py, float unit,
			float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
			int u, int v, int tw, int th, int textureHeight) {
		float[] a = place(p, ax, ay, az), b = place(p, bx, by, bz), d = place(p, cx, cy, cz);
		float x = px + a[0] * unit, y = py - (a[1] * cosP - a[2] * sinP) * unit;
		float ux = px + b[0] * unit - x, uy = py - (b[1] * cosP - b[2] * sinP) * unit - y;
		float vx = px + d[0] * unit - x, vy = py - (d[1] * cosP - d[2] * sinP) * unit - y;
		if (ux * vy - uy * vx <= 0.01f) {
			return; // faces away from the camera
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
