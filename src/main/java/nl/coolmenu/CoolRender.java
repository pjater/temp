package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.TexturedButtonWidget;
import net.minecraft.client.gui.widget.TextIconButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.screen.slot.Slot;
import nl.coolmenu.mixin.HandledScreenAccessor;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Zelf getekende UI-onderdelen (geen texturen, dus texture packs kunnen dit niet overschrijven). */
public final class CoolRender {
	private static final Map<ClickableWidget, Float> HOVER = new WeakHashMap<>();

	/** Wordt true zodra een eigen kist-paneel is getekend; dan krijgen labels een lichte kleur. */
	public static boolean panelDrawn = false;

	private static Boolean recolored;

	private CoolRender() {
	}

	/** True when the build recolored the vanilla GUI textures (marker file in the mod). */
	public static boolean isRecolored() {
		if (recolored == null) {
			try {
				recolored = MinecraftClient.getInstance().getResourceManager()
					.getResource(Identifier.of("coolmenu", "recolored.txt")).isPresent();
			} catch (Exception e) {
				recolored = false;
			}
		}
		return recolored;
	}

	private static int scaleAlpha(int color, double f) {
		int a = (int) Math.round(((color >> 24) & 0xFF) * f);
		return (a << 24) | (color & 0xFFFFFF);
	}

	/** Corner coverage masks (0-255) per radius in real screen pixels. */
	private static final Map<Integer, int[][]> CORNERS = new HashMap<>();

	private static int[][] cornerMask(int r) {
		return CORNERS.computeIfAbsent(r, rr -> {
			int[][] m = new int[rr][rr];
			final int n = 6; // 6x6 samples per pixel
			for (int i = 0; i < rr; i++) {
				for (int j = 0; j < rr; j++) {
					int hit = 0;
					for (int sy = 0; sy < n; sy++) {
						for (int sx = 0; sx < n; sx++) {
							double px = j + (sx + 0.5) / n - rr;
							double py = i + (sy + 0.5) / n - rr;
							if (px * px + py * py <= (double) rr * rr) {
								hit++;
							}
						}
					}
					m[i][j] = Math.round(255f * hit / (n * n));
				}
			}
			return m;
		});
	}

	/** Rounded rectangle in real screen pixels (anti-aliased, independent of the GUI scale). */
	private static void roundedRectPx(DrawContext c, int x1, int y1, int x2, int y2, int r, int color) {
		int w = x2 - x1;
		int h = y2 - y1;
		r = Math.min(r, Math.min(w, h) / 2);
		if (r <= 0) {
			c.fill(x1, y1, x2, y2, color);
			return;
		}
		int[][] m = cornerMask(r);
		int a0 = (color >>> 24) & 0xFF;
		for (int i = 0; i < r; i++) {
			int[] row = m[i];
			int full = r;
			for (int j = 0; j < r; j++) {
				if (row[j] >= 255) {
					full = j;
					break;
				}
			}
			for (int j = 0; j < full; j++) {
				int cov = row[j];
				if (cov <= 4) {
					continue;
				}
				int col = (Math.round(a0 * cov / 255f) << 24) | (color & 0xFFFFFF);
				c.fill(x1 + j, y1 + i, x1 + j + 1, y1 + i + 1, col);
				c.fill(x2 - j - 1, y1 + i, x2 - j, y1 + i + 1, col);
				c.fill(x1 + j, y2 - i - 1, x1 + j + 1, y2 - i, col);
				c.fill(x2 - j - 1, y2 - i - 1, x2 - j, y2 - i, col);
			}
			c.fill(x1 + full, y1 + i, x2 - full, y1 + i + 1, color);
			c.fill(x1 + full, y2 - i - 1, x2 - full, y2 - i, color);
		}
		c.fill(x1, y1 + r, x2, y2 - r, color);
	}

	/**
	 * Smooth rounded rectangle. Coordinates are GUI units; drawing happens in real screen
	 * pixels so the corners stay sharp and smooth at every GUI scale.
	 */
	public static void roundedRect(DrawContext c, int x1, int y1, int x2, int y2, int r, int color) {
		int s = Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
		if (s == 1) {
			roundedRectPx(c, x1, y1, x2, y2, r, color);
			return;
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1.0f / s, 1.0f / s);
		roundedRectPx(c, x1 * s, y1 * s, x2 * s, y2 * s, r * s, color);
		c.getMatrices().popMatrix();
	}

	/** Alleen gewone tekstknoppen worden herschilderd; icoonknoppen blijven heel. */
	public static boolean shouldTheme(ClickableWidget w) {
		if (w instanceof TexturedButtonWidget) {
			return false;
		}
		if (!(w instanceof ButtonWidget) && !(w instanceof CyclingButtonWidget)) {
			return false;
		}
		if (w.getWidth() <= 24) {
			return false;
		}
		return !w.getMessage().getString().isEmpty();
	}

	/** Tekst netjes in het midden; te lange tekst wordt ingekort met "...". */
	private static void drawLabel(DrawContext c, ClickableWidget w, int color) {
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		int cx = w.getX() + w.getWidth() / 2;
		int ty = w.getY() + (w.getHeight() - 8) / 2;
		Text msg = w.getMessage();
		int max = w.getWidth() - 10;
		if (tr.getWidth(msg) <= max) {
			c.drawCenteredTextWithShadow(tr, msg, cx, ty, color);
		} else {
			String cut = tr.trimToWidth(msg.getString(), max - tr.getWidth("...")) + "...";
			c.drawCenteredTextWithShadow(tr, Text.literal(cut), cx, ty, color);
		}
	}

	public static int lerp(int a, int b, float t) {
		int out = 0;
		for (int shift = 24; shift >= 0; shift -= 8) {
			int ca = (a >> shift) & 0xFF;
			int cb = (b >> shift) & 0xFF;
			int cc = Math.round(ca + (cb - ca) * t);
			out |= (cc & 0xFF) << shift;
		}
		return out;
	}

	private static float anim(ClickableWidget w, boolean hot) {
		float cur = HOVER.getOrDefault(w, 0f);
		float target = hot ? 1f : 0f;
		cur += (target - cur) * 0.3f;
		if (Math.abs(target - cur) < 0.01f) {
			cur = target;
		}
		HOVER.put(w, cur);
		return cur;
	}

	/** True for small icon-only buttons (language, accessibility, ...): only their frame is themed. */
	public static boolean isIconButton(ClickableWidget w) {
		if (w instanceof TextIconButtonWidget) {
			return w.getWidth() <= 40;
		}
		return w instanceof ButtonWidget && w.getWidth() <= 24;
	}

	/** Draws only the rounded frame; the icon/label is drawn afterwards by vanilla. */
	public static void drawButtonFrame(DrawContext c, ClickableWidget w) {
		CoolConfig cfg = CoolConfig.get();
		int x = w.getX();
		int y = w.getY();
		int wd = w.getWidth();
		int ht = w.getHeight();

		boolean hot = w.active && (w.isHovered() || w.isFocused());
		float cur = anim(w, hot);

		int accent = 0xFF000000 | cfg.accentColor();
		int baseFill = 0xFF12162B;
		int fill = w.active ? lerp(baseFill, lerp(baseFill, accent, 0.6f), cur) : 0xFF0E1019;
		int border = w.active ? lerp(0xFF2E3A66, accent, cur) : 0xFF1E2233;

		roundedRect(c, x, y, x + wd, y + ht, 6, border);
		roundedRect(c, x + 1, y + 1, x + wd - 1, y + ht - 1, 5, fill);
	}

	public static void drawButton(DrawContext c, ClickableWidget w) {
		drawButtonFrame(c, w);
		drawLabel(c, w, w.active ? 0xFFFFFFFF : 0xFF70758A);
	}

	/** Checkmark drawn in real screen pixels (smooth at every GUI scale). */
	private static void drawCheck(DrawContext c, int x, int y, int size) {
		int s = Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1.0f / s, 1.0f / s);
		float px = size * s;
		float ox = x * s;
		float oy = y * s;
		int rad = Math.max(1, Math.round(px * 0.075f));
		float[][] pts = {{0.24f, 0.52f}, {0.44f, 0.72f}, {0.78f, 0.30f}};
		for (int seg = 0; seg < pts.length - 1; seg++) {
			float ax = ox + pts[seg][0] * px;
			float ay = oy + pts[seg][1] * px;
			float bx = ox + pts[seg + 1][0] * px;
			float by = oy + pts[seg + 1][1] * px;
			int steps = Math.max(2, (int) (Math.hypot(bx - ax, by - ay) / Math.max(1f, rad * 0.5f)));
			for (int i = 0; i <= steps; i++) {
				float t = i / (float) steps;
				int cx = Math.round(ax + (bx - ax) * t);
				int cy = Math.round(ay + (by - ay) * t);
				roundedRectPx(c, cx - rad, cy - rad, cx + rad, cy + rad, rad, 0xFFFFFFFF);
			}
		}
		c.getMatrices().popMatrix();
	}

	/**
	 * Replaces vanilla text-field and checkbox sprites with smooth code-drawn versions.
	 * Returns true when the sprite was handled (the caller then cancels the vanilla draw).
	 */
	public static boolean drawThemedSprite(DrawContext c, Identifier id, int x, int y, int w, int h) {
		if (!"minecraft".equals(id.getNamespace())) {
			return false;
		}
		String path = id.getPath();
		boolean field = path.equals("widget/text_field") || path.equals("widget/text_field_highlighted");
		boolean box = path.equals("widget/checkbox") || path.equals("widget/checkbox_highlighted")
			|| path.equals("widget/checkbox_selected") || path.equals("widget/checkbox_selected_highlighted");
		if (!field && !box) {
			return false;
		}
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.enabled || !cfg.themeInputs) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world != null && !cfg.buttonsInWorld) {
			return false;
		}
		int accent = 0xFF000000 | cfg.accentColor();
		boolean hot = path.endsWith("_highlighted");
		if (field) {
			int border = hot ? accent : 0xFF2E3A66;
			roundedRect(c, x, y, x + w, y + h, 6, border);
			roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 5, 0xFF0A0D1B);
			return true;
		}
		boolean checked = path.contains("selected");
		int border = hot || checked ? accent : 0xFF2E3A66;
		int fill = checked ? lerp(0xFF12162B, accent, 0.75f) : 0xFF12162B;
		roundedRect(c, x, y, x + w, y + h, 4, border);
		roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 3, fill);
		if (checked) {
			drawCheck(c, x, y, Math.min(w, h));
		}
		return true;
	}

	public static void drawSlider(DrawContext c, ClickableWidget w, double value) {
		MinecraftClient mc = MinecraftClient.getInstance();
		CoolConfig cfg = CoolConfig.get();
		int x = w.getX();
		int y = w.getY();
		int wd = w.getWidth();
		int ht = w.getHeight();

		boolean hot = w.active && (w.isHovered() || w.isFocused());
		float cur = anim(w, hot);

		int accent = 0xFF000000 | cfg.accentColor();
		int track = 0xFF12162B;
		int border = w.active ? lerp(0xFF2E3A66, accent, cur) : 0xFF1E2233;
		double v = Math.max(0.0, Math.min(1.0, value));
		int hx = x + (int) (v * (wd - 8));

		roundedRect(c, x, y, x + wd, y + ht, 6, border);
		roundedRect(c, x + 1, y + 1, x + wd - 1, y + ht - 1, 5, track);
		if (w.active) {
			// gevuld deel tot aan het handvat
			roundedRect(c, x + 1, y + 1, hx + 5, y + ht - 1, 5, lerp(track, accent, 0.35f));
			// handvat
			int handle = lerp(accent, 0xFFFFFFFF, 0.25f * cur);
			roundedRect(c, hx, y, hx + 8, y + ht, 4, handle);
		}
		int textColor = w.active ? 0xFFFFFFFF : 0xFF70758A;
		drawLabel(c, w, textColor);
	}

	public static boolean isThemedContainer(Object screen) {
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.enabled || !cfg.themedGuis) {
			return false;
		}
		return screen instanceof GenericContainerScreen
			|| screen instanceof ShulkerBoxScreen
			|| screen instanceof HopperScreen
			|| screen instanceof Generic3x3ContainerScreen;
	}

	public static void drawContainerPanel(DrawContext c, HandledScreen<?> screen) {
		HandledScreenAccessor a = (HandledScreenAccessor) screen;
		int x = a.coolmenu$getX();
		int y = a.coolmenu$getY();
		int w = a.coolmenu$getBackgroundWidth();
		int h = a.coolmenu$getBackgroundHeight();
		int accent = 0xFF000000 | CoolConfig.get().accentColor();

		roundedRect(c, x, y, x + w, y + h, 8, lerp(0xFF2E3A66, accent, 0.5f));
		roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 7, 0xFF11152A);

		for (Slot slot : screen.getScreenHandler().slots) {
			int sx = x + slot.x;
			int sy = y + slot.y;
			roundedRect(c, sx - 1, sy - 1, sx + 17, sy + 17, 3, 0xFF222A4A);
			roundedRect(c, sx, sy, sx + 16, sy + 16, 2, 0xFF0A0D1B);
		}
		panelDrawn = true;
	}

	/** Own smooth title instead of the pixel logo (hidden through resources). */
	public static void drawTitleLogo(DrawContext c, int screenWidth) {
		MinecraftClient mc = MinecraftClient.getInstance();
		TextRenderer tr = mc.textRenderer;
		int accent = 0xFF000000 | CoolConfig.get().accentColor();

		float scale = 4.5f;
		String title = "MINECRAFT";
		int tw = tr.getWidth(title);
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(scale, scale);
		c.drawTextWithShadow(tr, title, (int) ((screenWidth / 2f) / scale - tw / 2f), (int) (26 / scale), 0xFFFFFFFF);
		c.getMatrices().popMatrix();

		int barW = 56;
		c.fill(screenWidth / 2 - barW / 2, 26 + (int) (9 * scale) + 4, screenWidth / 2 + barW / 2, 26 + (int) (9 * scale) + 6, accent);

		String sub = "J A V A   E D I T I O N";
		c.drawCenteredTextWithShadow(tr, Text.literal(sub), screenWidth / 2, 26 + (int) (9 * scale) + 12, 0xFF8FA0D8);
	}
}
