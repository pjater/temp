package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Opening the settings of a mod: a sheet grows from where you clicked until it fills the screen, and the
 * settings screen fades in from under it.
 */
public final class PaneOpenFx {
	private static final long GROW_MS = 300L;
	private static final long REVEAL_MS = 320L;
	private static final int SHEET = 0x0C0E13;

	private static Runnable open;
	private static String title = "";
	private static float fromX;
	private static float fromY;
	private static long startedAt;
	/** True from opening until the fade on the new screen is over. */
	private static boolean revealing;
	/** True once a frame with the full sheet has been drawn. */
	private static boolean covered;
	/** How far the fade is, in milliseconds of frames that were really shown. */
	private static long shown;
	private static long frameAt;

	private PaneOpenFx() {
	}

	static void start(String name, float x, float y, Runnable action) {
		if (!PaneAnim.enabled()) {
			action.run();
			return;
		}
		if (open != null) {
			return;
		}
		title = name;
		fromX = x;
		fromY = y;
		startedAt = System.currentTimeMillis();
		open = action;
		covered = false;
		revealing = false;
	}

	static boolean busy() {
		return open != null;
	}

	static void cancel() {
		open = null;
	}

	/** Drawn on top of the main menu, in its own units. */
	static void draw(DrawContext c, float vw, float vh) {
		if (open == null) {
			return;
		}
		float t = PaneAnim.clamp01((System.currentTimeMillis() - startedAt) / (float) GROW_MS);
		// slow start and slow end: a fast start looks like a flash
		float e = t * t * (3f - 2f * t);
		float x = fromX * (1f - e);
		float y = fromY * (1f - e);
		float w = 24f + (vw - 24f) * e;
		float h = 24f + (vh - 24f) * e;
		x = Math.max(0f, x - 12f * (1f - e));
		y = Math.max(0f, y - 12f * (1f - e));
		c.createNewRootLayer();
		float alpha = PaneUi.alpha;
		PaneUi.alpha = 1f;
		PaneUi.rrect(c, x, y, w, h, 14f * (1f - e), PaneUi.fade(0xFF000000 | SHEET, Math.min(1f, t * 1.6f)));
		PaneUi.alpha = PaneAnim.clamp01(t * 2f - 0.8f);
		var tr = MinecraftClient.getInstance().textRenderer;
		float tw = PaneUi.width(tr, title, 1.2f, true);
		PaneUi.text(c, tr, title, (vw - tw) / 2f, vh / 2f - 5f, PaneUi.TEXT, 1.2f, true, false);
		PaneUi.alpha = alpha;
		covered = t >= 1f;
	}

	/** Opens the screen once the full sheet has been on screen; not from inside drawing. */
	static void tick(MinecraftClient mc) {
		long age = System.currentTimeMillis() - startedAt;
		if (open == null || !covered && age < 1000L) {
			return;
		}
		Runnable action = open;
		open = null;
		if (mc.currentScreen instanceof PaneTitleScreen) {
			revealing = true;
			shown = 0L;
			frameAt = 0L;
			action.run();
		}
	}

	/**
	 * Called after every screen has drawn itself. The fade only counts frames that were drawn, each for at most
	 * 30 ms: building a settings screen can take longer than the whole fade, which made it cut instead.
	 */
	public static void reveal(DrawContext c, int width, int height) {
		if (!revealing) {
			return;
		}
		long now = System.currentTimeMillis();
		if (frameAt != 0L) {
			shown += Math.min(30L, now - frameAt);
		}
		frameAt = now;
		float left = 1f - PaneAnim.clamp01(shown / (float) REVEAL_MS);
		if (left <= 0f) {
			revealing = false;
			return;
		}
		left = left * left * (3f - 2f * left);
		c.createNewRootLayer();
		c.fill(0, 0, width, height, Math.round(255f * left) << 24 | SHEET);
		var tr = MinecraftClient.getInstance().textRenderer;
		int ink = Math.round(255f * left);
		// text that is almost invisible would be drawn solid
		if (ink > 8) {
			c.drawText(tr, title, (width - tr.getWidth(title)) / 2, height / 2 - 4, ink << 24 | 0xF2F4FA, false);
		}
	}
}
