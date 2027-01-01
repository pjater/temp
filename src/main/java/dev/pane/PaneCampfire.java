package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The real campfire of the game: the shapes of the vanilla block model, the game's (or resource pack's)
 * own textures, the animated fire and embers, and the big smoke puffs.
 */
final class PaneCampfire {
	private record Tex(Identifier id, int height) {
	}

	private static Tex log;
	private static Tex lit;
	private static Tex fire;
	private static final List<Tex> SMOKE = new ArrayList<>();

	private static final int TOP = 0xFFD9AE93;
	private static final int WEST = 0xFF755F68;
	private static final int SOUTH = 0xFF9A7670;
	private static final int FULL = 0xFFFFFFFF;

	private PaneCampfire() {
	}

	/** Call on the render thread; again after a resource reload. */
	static void load() {
		log = texture("textures/block/campfire_log.png", "campfire/log");
		lit = texture("textures/block/campfire_log_lit.png", "campfire/lit");
		fire = texture("textures/block/campfire_fire.png", "campfire/fire");
		SMOKE.clear();
		for (int i = 0; i < 12; i++) {
			Tex t = texture("textures/particle/big_smoke_" + i + ".png", "campfire/smoke_" + i);
			if (t != null) {
				SMOKE.add(t);
			}
		}
	}

	private static Tex texture(String file, String name) {
		try {
			Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager()
				.getResource(Identifier.of("minecraft", file));
			if (resource.isEmpty()) {
				return null;
			}
			try (InputStream in = resource.get().getInputStream()) {
				NativeImage img = NativeImage.read(in);
				int height = img.getHeight();
				Identifier id = Identifier.of("pane", name);
				MinecraftClient.getInstance().getTextureManager()
					.registerTexture(id, new NativeImageBackedTexture(id::toString, img));
				return new Tex(id, height);
			}
		} catch (Exception e) {
			System.err.println("[Pane] Could not load " + file + ": " + e);
			return null;
		}
	}

	/** (x, y) is the middle of the block's bottom on screen, size one block. */
	static void draw(DrawContext c, float x, float y, float size) {
		if (log == null || lit == null || fire == null) {
			return;
		}
		long now = PaneAnim.enabled() ? System.currentTimeMillis() % 3_600_000L : 0L;

		shadow(c, x, y, size);

		// painted back to front: ash and lower logs, far upper log, the flames, near upper log
		// ash
		face(c, log, x, y, size, 10, 15, 6, 1, 1, SOUTH, 5, 1, 16, 11, 1, 16, 5, 0, 16);
		spark(c, now, x, y, size, 0, 8, 16, 6, FULL, 11, 1, 0, 11, 1, 16, 5, 1, 0);
		// lower log on the far side (x 11..15)
		face(c, log, x, y, size, 0, 0, 16, 4, 1, TOP, 15, 4, 0, 15, 4, 16, 11, 4, 0);
		spark(c, now, x, y, size, 0, 1, 16, 4, FULL, 11, 4, 16, 11, 4, 0, 11, 0, 16);
		face(c, log, x, y, size, 0, 4, 4, 4, 1, SOUTH, 11, 4, 16, 15, 4, 16, 11, 0, 16);
		// lower log on the near side (x 1..5)
		face(c, log, x, y, size, 0, 0, 16, 4, 1, TOP, 5, 4, 0, 5, 4, 16, 1, 4, 0);
		face(c, log, x, y, size, 0, 0, 16, 4, 1, WEST, 1, 4, 16, 1, 4, 0, 1, 0, 16);
		face(c, log, x, y, size, 0, 4, 4, 4, 1, SOUTH, 1, 4, 16, 5, 4, 16, 1, 0, 16);
		// far upper log (z 1..5)
		face(c, log, x, y, size, 0, 0, 16, 4, 1, TOP, 16, 7, 5, 0, 7, 5, 16, 7, 1);
		face(c, log, x, y, size, 0, 4, 4, 4, 1, WEST, 0, 7, 1, 0, 7, 5, 0, 3, 1);
		spark(c, now, x, y, size, 0, 0, 16, 4, FULL, 16, 7, 5, 0, 7, 5, 16, 3, 5);

		flames(c, now, x, y, size);

		// near upper log (z 11..15)
		face(c, log, x, y, size, 0, 0, 16, 4, 1, TOP, 16, 7, 15, 0, 7, 15, 16, 7, 11);
		face(c, log, x, y, size, 0, 4, 4, 4, 1, WEST, 0, 7, 11, 0, 7, 15, 0, 3, 11);
		spark(c, now, x, y, size, 0, 0, 16, 4, FULL, 0, 7, 15, 16, 7, 15, 0, 3, 15);

		smoke(c, now, x, y, size);
		embers(c, now, x, y, size);
	}

	/** Ties the fire to the ground: a wide soft shadow, a dark contact shadow and the light it throws. */
	private static void shadow(DrawContext c, float x, float y, float size) {
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		m.translate(x, y);
		m.scale(1f, 0.55f);
		// only a tight contact shadow under the logs, the rest of the ground is lit by the fire
		float f = PaneAnim.enabled() ? (float) Math.sin(System.currentTimeMillis() % 100_000L / 95.0) : 0f;
		PaneScene.soft(c, 0f, 0f, size * (2.2f + 0.08f * f), 0x26FF8A2A);
		PaneScene.soft(c, 0f, 0f, size * (1.2f + 0.05f * f), 0x30FFB45A);
		PaneScene.soft(c, 0f, 0f, size * 0.62f, 0x70100806);
		m.popMatrix();
	}

	/** The two crossed fire planes, split in halves so they overlap correctly. 8 frames of 2 ticks. */
	private static void flames(DrawContext c, long now, float x, float y, float size) {
		int frames = Math.max(1, fire.height() / 16);
		int v = (int) (now / 100L % frames) * 16;
		float[][] halves = {
			// x0, z0, x1, z1, u
			{0.8f, 0.8f, 8, 8, 0}, {8, 8, 15.2f, 15.2f, 8}, {0.8f, 15.2f, 8, 8, 0}, {8, 8, 15.2f, 0.8f, 8}};
		List<float[]> sorted = new ArrayList<>(List.of(halves));
		sorted.sort(Comparator.comparingDouble(h -> PaneWorld.project((h[0] + h[2]) / 2f - 8, 0, (h[1] + h[3]) / 2f - 8)[2]));
		for (float[] h : sorted) {
			face(c, fire, x, y, size, (int) h[4], v, 8, 16, 1, FULL, h[0], 17, h[1], h[2], 17, h[3], h[0], 1, h[1]);
		}
	}

	/** A glowing face of a log: 4 frames of a second each, blending into the next like in the game. */
	private static void spark(DrawContext c, long now, float x, float y, float size, int u, int v, int w, int h,
			int color, float... corners) {
		int frames = Math.max(1, lit.height() / 16);
		int frame = (int) (now / 1000L % frames);
		face(c, lit, x, y, size, u, frame * 16 + v, w, h, 1, color, corners);
		float blend = (now % 1000L) / 1000f;
		face(c, lit, x, y, size, u, (frame + 1) % frames * 16 + v, w, h, blend, color, corners);
	}

	/**
	 * Maps the texture region (u, v, w, h) onto a face. corners = where the region's top left, top right
	 * and bottom left go, in 1/16 block coordinates of the block model.
	 */
	private static void face(DrawContext c, Tex tex, float x, float y, float size, int u, int v, int w, int h,
			float alpha, int color, float... corners) {
		float[] px = new float[3];
		float[] py = new float[3];
		for (int i = 0; i < 3; i++) {
			float[] p = PaneWorld.project((corners[i * 3] - 8) / 16f, corners[i * 3 + 1] / 16f,
				(corners[i * 3 + 2] - 8) / 16f);
			px[i] = x + p[0] * size;
			py[i] = y + p[1] * size;
		}
		int tint = (Math.round(255 * PaneAnim.clamp01(alpha)) << 24) | (color & 0xFFFFFF);
		if ((tint >>> 24) < 3) {
			return;
		}
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		float ux = (px[1] - px[0]) / w, uy = (py[1] - py[0]) / w;
		float vx = (px[2] - px[0]) / h, vy = (py[2] - py[0]) / h;
		float ox = px[0], oy = py[0];
		if (ux * vy - uy * vx < 0f) {
			// mirrored mapping (flames seen from the back): flip it, or the quad would not be drawn
			ox = px[1];
			oy = py[1];
			ux = -ux;
			uy = -uy;
		}
		m.mul(new Matrix3x2f(ux, uy, vx, vy, ox, oy));
		c.drawTexture(RenderPipelines.GUI_TEXTURED, tex.id(), 0, 0, (float) u, (float) v, w, h, 16, tex.height(), tint);
		m.popMatrix();
	}

	private static void embers(DrawContext c, long now, float x, float y, float size) {
		if (!PaneAnim.enabled()) {
			return;
		}
		for (int i = 0; i < 9; i++) {
			float age = (now / 1900f + i * 0.37f) % 1f;
			float ex = x + (float) Math.sin(age * 7f + i * 2.1f) * size * 0.22f;
			float ey = y - size * (0.45f + 1.7f * age);
			PaneScene.soft(c, ex, ey, Math.max(0.6f, size * 0.035f),
				(Math.round(230 * (1f - age)) << 24) | 0xFFB347);
		}
	}

	/** Cosy campfire smoke: large puffs that rise slowly, drift and fade. */
	private static void smoke(DrawContext c, long now, float x, float y, float size) {
		if (SMOKE.isEmpty() || !PaneAnim.enabled()) {
			return;
		}
		Matrix3x2fStack m = c.getMatrices();
		for (int i = 0; i < 7; i++) {
			float age = (now / 6500f + i / 7f) % 1f;
			Tex tex = SMOKE.get((i * 5) % SMOKE.size());
			float s = size * (0.3f + 0.4f * age);
			float sx = x + (float) Math.sin(age * 4f + i * 1.9f) * size * 0.18f + age * size * 0.35f;
			float sy = y - size * (0.8f + 2.8f * age);
			int alpha = Math.round(80 * (float) Math.sin(age * Math.PI));
			if (alpha < 3) {
				continue;
			}
			m.pushMatrix();
			m.translate(sx - s / 2f, sy - s / 2f);
			m.scale(s / tex.height(), s / tex.height());
			c.drawTexture(RenderPipelines.GUI_TEXTURED, tex.id(), 0, 0, 0f, 0f, tex.height(), tex.height(),
				tex.height(), tex.height(), (alpha << 24) | 0x9A9CC0);
			m.popMatrix();
		}
	}
}
