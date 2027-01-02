package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import javax.imageio.ImageIO;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * The loading screen for resources, at startup and while reloading: the same full screen design for both. Vanilla's
 * fonts are not there at startup, so the words and digits are pictures. A part that is switched off is simply not
 * drawn, so you see through it.
 */
public final class PaneSplash {
	private static final long FADE_IN_MS = 250L;
	private static final long FADE_MS = 500L;
	/** Width of one cell of splash/digits.png, its height, and how far each of 0-9 and % moves on. */
	private static final int CELL = 55, DIGIT_H = 91;
	private static final int[] ADVANCE = {41, 22, 37, 38, 41, 41, 41, 36, 41, 41, 51};
	/** Height of the P and "ane" pictures, which share one baseline. */
	private static final float LOGO_H = 287f;
	private static final Map<String, PaneImages.Tex> PICTURES = new HashMap<>();
	private static float progress;
	private static Object current;
	private static long startedAt;

	private PaneSplash() {
	}

	/** Returns how visible the overlay still is: 1 while loading, 0 when it can be removed. */
	public static float draw(DrawContext c, Object overlay, float real, boolean reloading, long doneFor,
			int mouseX, int mouseY, float delta) {
		long now = System.currentTimeMillis();
		if (overlay != current) {
			current = overlay;
			startedAt = now;
			progress = 0f;
		}
		progress += (real - progress) * 0.08f;
		float left = doneFor < 0L ? 1f : 1f - Math.min(1f, doneFor / (float) FADE_MS);
		MinecraftClient mc = MinecraftClient.getInstance();
		// what you were looking at stays behind it; at startup the menu appears behind the fade
		if (mc.currentScreen != null && (reloading || doneFor >= 0L)) {
			mc.currentScreen.renderWithTooltip(c, -1, -1, delta);
		}
		c.createNewRootLayer();
		float in = reloading ? Math.min(1f, (now - startedAt) / (float) FADE_IN_MS) : 1f;
		screen(c, mc, reloading, in * left);
		return left;
	}

	private static int fade(int color, float alpha) {
		return Math.round((color >>> 24) * alpha) << 24 | color & 0xFFFFFF;
	}

	private static void screen(DrawContext c, MinecraftClient mc, boolean reloading, float alpha) {
		PaneConfig cfg = PaneConfig.get();
		int w = c.getScaledWindowWidth();
		int h = c.getScaledWindowHeight();
		float px = (float) mc.getWindow().getScaleFactor();
		PaneUi.px = px;
		if (cfg.loadingBackground) {
			c.fillGradient(0, 0, w, h, fade(0xFF0B0D16, alpha), fade(0xFF121A36, alpha));
		}
		PaneUi.alpha = alpha;

		// the blue P, then "ane" in Poppins
		float logoH = Math.min(h * 0.17f, w * 0.5f * LOGO_H / 956f);
		int tall = Math.max(8, Math.round(logoH * px));
		float top = h * 0.5f - logoH * 0.9f;
		PaneImages.Tex p = cfg.loadingLogo ? picture("p", tall) : null;
		PaneImages.Tex name = cfg.loadingName
			? picture(cfg.loadingLogo ? "ane" : "pane", cfg.loadingLogo ? tall : Math.round(tall * 311f / LOGO_H))
			: null;
		float gap = p != null && name != null ? logoH * 0.04f : 0f;
		float total = (p == null ? 0f : p.w / px) + gap + (name == null ? 0f : name.w / px);
		float x = (w - total) / 2f;
		if (p != null) {
			p.draw(c, x, top, p.w / px, p.h / px);
			x += p.w / px + gap;
		}
		if (name != null) {
			name.draw(c, x, top, name.w / px, name.h / px);
		}

		float barW = Math.max(120f, Math.min(280f, w * 0.4f));
		float barX = (w - barW) / 2f;
		float barY = h * 0.5f + logoH * 0.45f;
		float done = PaneAnim.clamp01(progress);
		if (cfg.loadingBar) {
			PaneUi.rrect(c, barX, barY, barW, 5f, 2.5f, 0x2EFFFFFF);
			PaneUi.rrect(c, barX, barY, Math.max(5f, barW * done), 5f, 2.5f, 0xFF000000 | cfg.accentColor());
		}

		// under the bar: what is going on on the left, how far on the right; alone each one is centred
		int small = Math.max(8, Math.round(12f * px));
		float textY = barY + 11f;
		String percent = Math.round(done * 100f) + "%";
		float percentW = 0f;
		for (int i = 0; i < percent.length(); i++) {
			percentW += ADVANCE[digit(percent.charAt(i))] * (small / (float) DIGIT_H) / px;
		}
		if (cfg.loadingText) {
			PaneImages.Tex word = picture(reloading ? "reloading" : "loading", small);
			float at = cfg.loadingPercent ? barX : (w - word.w / px) / 2f;
			word.draw(c, at, textY, word.w / px, word.h / px);
		}
		if (cfg.loadingPercent) {
			int cell = Math.round(CELL * small / (float) DIGIT_H);
			PaneImages.Tex digits = picture("digits", small, cell * ADVANCE.length);
			float at = cfg.loadingText ? barX + barW - percentW : (w - percentW) / 2f;
			for (int i = 0; i < percent.length(); i++) {
				int d = digit(percent.charAt(i));
				digits.region(c, at, textY, d * cell, cell);
				at += ADVANCE[d] * (small / (float) DIGIT_H) / px;
			}
		}
		PaneUi.alpha = 1f;
	}

	private static int digit(char c) {
		return c == '%' ? 10 : c - '0';
	}

	private static PaneImages.Tex picture(String name, int tall) {
		return picture(name, tall, 0);
	}

	/** splash/name.png at exactly this many screen pixels high (and wide, when given), so it stays smooth. */
	private static PaneImages.Tex picture(String name, int tall, int wide) {
		PaneImages.Tex tex = PICTURES.get(name);
		if (tex != null && tex.h == tall) {
			return tex;
		}
		try (InputStream in = PaneSplash.class.getResourceAsStream("/assets/pane/splash/" + name + ".png")) {
			var source = ImageIO.read(in);
			int width = wide > 0 ? wide : Math.max(1, Math.round(source.getWidth() * tall / (float) source.getHeight()));
			if (tex != null) {
				tex.close();
			}
			tex = PaneImages.texture(PaneImages.scale(source, width, tall));
			PICTURES.put(name, tex);
			return tex;
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
