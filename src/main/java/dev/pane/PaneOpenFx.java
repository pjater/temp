package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * Opening the settings of a mod: a sheet grows from where you clicked until it fills the screen, and the
 * settings screen fades in from under it.
 */
public final class PaneOpenFx {
	private static final long GROW_MS = 260L;
	private static final long REVEAL_MS = 260L;
	private static final int SHEET = 0x0C0E13;

	private static Runnable open;
	private static String title = "";
	private static float fromX;
	private static float fromY;
	private static long startedAt;
	private static long revealAt;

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
		float e = PaneAnim.easeOut(t);
		float x = fromX * (1f - e);
		float y = fromY * (1f - e);
		float w = 24f + (vw - 24f) * e;
		float h = 24f + (vh - 24f) * e;
		x = Math.max(0f, x - 12f * (1f - e));
		y = Math.max(0f, y - 12f * (1f - e));
		c.createNewRootLayer();
		float alpha = PaneUi.alpha;
		PaneUi.alpha = 1f;
		PaneUi.rrect(c, x, y, w, h, 14f * (1f - e), PaneUi.fade(0xFF000000 | SHEET, Math.min(1f, t * 2.5f)));
		PaneUi.alpha = PaneAnim.clamp01(t * 2f - 0.8f);
		var tr = MinecraftClient.getInstance().textRenderer;
		float tw = PaneUi.width(tr, title, 1.2f, true);
		PaneUi.text(c, tr, title, (vw - tw) / 2f, vh / 2f - 5f, PaneUi.TEXT, 1.2f, true, false);
		PaneUi.alpha = alpha;
	}

	/** Opens the screen once the sheet is full; not from inside drawing. */
	static void tick(MinecraftClient mc) {
		if (open == null || System.currentTimeMillis() - startedAt < GROW_MS) {
			return;
		}
		Runnable action = open;
		open = null;
		if (mc.currentScreen instanceof PaneTitleScreen) {
			revealAt = System.currentTimeMillis();
			action.run();
		}
	}

	/** Called after every screen has drawn itself. */
	public static void reveal(DrawContext c, int width, int height) {
		long age = System.currentTimeMillis() - revealAt;
		if (age >= REVEAL_MS) {
			return;
		}
		float left = 1f - PaneAnim.easeOut(age / (float) REVEAL_MS);
		c.createNewRootLayer();
		c.fill(0, 0, width, height, Math.round(255f * left) << 24 | SHEET);
	}
}
