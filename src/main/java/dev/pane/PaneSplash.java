package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/**
 * The loading screen for resources. At startup it covers the window; fonts and textures are not there yet, so it
 * is built from plain rectangles only. While reloading later, the game stays visible with a small see-through card.
 */
public final class PaneSplash {
	private static final long FADE_MS = 500L;
	private static float progress;
	private static Object current;
	/** The letters of PANE, five wide and seven high. */
	private static final String[][] LETTERS = {
		{"####.", "#...#", "#...#", "####.", "#....", "#....", "#...."},
		{".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"},
		{"#...#", "##..#", "##..#", "#.#.#", "#..##", "#..##", "#...#"},
		{"#####", "#....", "#....", "####.", "#....", "#....", "#####"}};

	private PaneSplash() {
	}

	/** Returns how visible the overlay still is: 1 while loading, 0 when it can be removed. */
	public static float draw(DrawContext c, Object overlay, float real, boolean reloading, long doneFor,
			int mouseX, int mouseY, float delta) {
		if (overlay != current) {
			current = overlay;
			progress = 0f;
		}
		progress += (real - progress) * 0.08f;
		float left = doneFor < 0L ? 1f : 1f - Math.min(1f, doneFor / (float) FADE_MS);
		int w = c.getScaledWindowWidth();
		int h = c.getScaledWindowHeight();
		MinecraftClient mc = MinecraftClient.getInstance();
		// the menu you were on stays on screen; at startup it appears behind the fade
		if (mc.currentScreen != null && (reloading || doneFor >= 0L)) {
			mc.currentScreen.renderWithTooltip(c, -1, -1, delta);
		}
		c.createNewRootLayer();
		if (reloading) {
			card(c, mc, w, left);
		} else {
			startup(c, w, h, left);
		}
		return left;
	}

	private static int fade(int color, float alpha) {
		return Math.round((color >>> 24) * alpha) << 24 | color & 0xFFFFFF;
	}

	private static void card(DrawContext c, MinecraftClient mc, int w, float left) {
		int cw = 160;
		int x = (w - cw) / 2;
		int y = 8;
		c.fill(x + 1, y, x + cw - 1, y + 30, fade(0x8C10131A, left));
		c.fill(x, y + 1, x + 1, y + 29, fade(0x8C10131A, left));
		c.fill(x + cw - 1, y + 1, x + cw, y + 29, fade(0x8C10131A, left));
		if (left > 0.05f) {
			String percent = Math.round(progress * 100f) + "%";
			c.drawText(mc.textRenderer, "Reloading", x + 10, y + 8, fade(0xFFF2F4FA, left), true);
			c.drawText(mc.textRenderer, percent, x + cw - 10 - mc.textRenderer.getWidth(percent), y + 8,
				fade(0xFFAAB0C0, left), true);
		}
		bar(c, x + 10, y + 21, cw - 20, 3, left);
	}

	private static void bar(DrawContext c, int x, int y, int w, int h, float alpha) {
		c.fill(x, y, x + w, y + h, fade(0x40FFFFFF, alpha));
		c.fill(x, y, x + Math.round(w * Math.max(0f, Math.min(1f, progress))), y + h,
			fade(0xFF000000 | PaneConfig.get().accentColor(), alpha));
	}

	private static void startup(DrawContext c, int w, int h, float left) {
		c.fill(0, 0, w, h, fade(0xFF0E1016, left));
		int px = Math.max(2, Math.min(6, w / 90));
		int x = (w - 23 * px) / 2;
		int y = h / 2 - 7 * px;
		double time = System.currentTimeMillis() / 220.0;
		for (int i = 0; i < LETTERS.length; i++) {
			// the letters ride a slow wave
			int lift = (int) Math.round(Math.sin(time - i * 0.7) * px * 0.6);
			for (int row = 0; row < 7; row++) {
				for (int col = 0; col < 5; col++) {
					if (LETTERS[i][row].charAt(col) == '#') {
						int bx = x + (i * 6 + col) * px;
						int by = y + row * px + lift;
						c.fill(bx, by, bx + px, by + px, fade(0xFFF2F4FA, left));
					}
				}
			}
		}
		int bw = Math.min(220, w - 40);
		bar(c, (w - bw) / 2, h / 2 + 4 * px, bw, 4, left);
	}
}
