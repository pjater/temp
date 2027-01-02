package dev.pane;

import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.registry.Registries;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.TranslatableTextContent;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.TextIconButtonWidget;
import net.minecraft.client.gui.widget.TexturedButtonWidget;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.GrindstoneScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.SmithingScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import dev.pane.mixin.HandledScreenAccessor;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/** UI parts drawn in code (no textures, so texture packs cannot override them). */
public final class PaneRender {
	/** True once an own chest panel is drawn; labels then get a light colour. */
	public static boolean panelDrawn = false;

	private PaneRender() {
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
			final int n = 6;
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

	/** Hovered, or focused with the keyboard (a mouse click must not leave a button lit). */
	private static boolean hot(ClickableWidget w) {
		return w.isHovered() || w.isFocused() && MinecraftClient.getInstance().getNavigationType().isKeyboard();
	}

	/** Only plain text buttons are repainted; icon buttons stay as they are. */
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
		// the recipe book's "show craftable" toggle is an icon; its label would become unreadably small
		if (w instanceof CyclingButtonWidget && w.getWidth() == 26 && w.getHeight() == 16) {
			return false;
		}
		return !w.getMessage().getString().isEmpty();
	}

	/** Centred text; text that is too long is cut off with "...". */
	private static void drawLabel(DrawContext c, ClickableWidget w, int color) {
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		int cx = w.getX() + w.getWidth() / 2;
		int ty = w.getY() + (w.getHeight() - 8) / 2;
		Text msg = w.getMessage();
		int max = w.getWidth() - 10;
		if (tr.getWidth(msg) <= max) {
			c.drawText(tr, msg, cx - tr.getWidth(msg) / 2, ty, color, false);
		} else {
			// shrink long labels of other mods instead of cutting them off
			float s = max / (float) tr.getWidth(msg);
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(cx, ty + 4f);
			c.getMatrices().scale(s, s);
			c.drawText(tr, msg, -tr.getWidth(msg) / 2, -4, color, false);
			c.getMatrices().popMatrix();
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

	/** Hover tween of a widget (time based, 0..1). */
	private static float anim(ClickableWidget w, boolean hot) {
		return PaneAnim.approach(w, 0, hot ? 1f : 0f, 16f);
	}

	private static int mouseX() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return (int) (mc.mouse.getX() * mc.getWindow().getScaledWidth() / (double) mc.getWindow().getWidth());
	}

	private static int mouseY() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return (int) (mc.mouse.getY() * mc.getWindow().getScaledHeight() / (double) mc.getWindow().getHeight());
	}

	private static boolean mouseIn(int x, int y, int w, int h) {
		int mx = mouseX();
		int my = mouseY();
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static boolean mouseDown() {
		try {
			long handle = MinecraftClient.getInstance().getWindow().getHandle();
			return GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			return false;
		}
	}

	private static long key(int x, int y, int salt) {
		return PaneAnim.key(x, y, salt);
	}

	private static void glow(DrawContext c, int x, int y, int wd, int ht, int r, int accent, float amount) {
		if (amount <= 0.02f) {
			return;
		}
		roundedRect(c, x - 3, y - 3, x + wd + 3, y + ht + 3, r + 3, scaleAlpha(accent, 0.10f * amount));
		roundedRect(c, x - 1, y - 1, x + wd + 1, y + ht + 1, r + 1, scaleAlpha(accent, 0.22f * amount));
	}

	private static void pill(DrawContext c, int x, int y, int wd, int ht, int r, int border, int fill) {
		roundedRect(c, x, y, x + wd, y + ht, r, border);
		roundedRect(c, x + 1, y + 1, x + wd - 1, y + ht - 1, Math.max(1, r - 1), fill);
	}

	/** Glowing line: base colour with a beam of light that moves along it. */
	public static void drawSweep(DrawContext c, int x, int y, int w, int h, int base, int hi, long periodMs, int band) {
		c.fill(x, y, x + w, y + h, base);
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.glowAnimation || !cfg.animations || w <= 0) {
			return;
		}
		float t = (System.currentTimeMillis() % periodMs) / (float) periodMs;
		int centre = x - band + (int) (t * (w + 2 * band));
		int step = Math.max(2, band / 12);
		for (int sx = centre - band; sx < centre + band; sx += step) {
			int x1 = Math.max(sx, x);
			int x2 = Math.min(sx + step, x + w);
			if (x2 <= x1) {
				continue;
			}
			float d = 1f - Math.abs((sx + step / 2f) - centre) / band;
			if (d <= 0f) {
				continue;
			}
			c.fill(x1, y, x2, y + h, lerp(base, hi, d * d));
		}
	}

	/** True for small icon-only buttons (language, accessibility, ...): only their frame is themed. */
	public static boolean isIconButton(ClickableWidget w) {
		if (w instanceof TextIconButtonWidget) {
			return w.getWidth() <= 40;
		}
		return w instanceof ButtonWidget && w.getWidth() <= 24;
	}

	/** Sets PaneUi up for drawing in plain GUI units (the main menu uses its own layout units). */
	static void glassUnits() {
		PaneUi.px = Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
		PaneUi.alpha = 1f;
	}

	private static boolean isWardrobeIcon(ClickableWidget w) {
		if (w.getWidth() > 24) {
			return false;
		}
		for (Class<?> type = w.getClass(); type != null; type = type.getSuperclass()) {
			try {
				java.lang.reflect.Field f = type.getDeclaredField("essentialId");
				f.setAccessible(true);
				return String.valueOf(f.get(w)).toLowerCase(java.util.Locale.ROOT).contains("wardrobe");
			} catch (ReflectiveOperationException ignored) {
			}
		}
		return false;
	}

	private static final Set<String> PRIMARY = Set.of("gui.done", "menu.returnToGame", "selectWorld.select",
		"selectWorld.create", "selectServer.select");

	private static boolean isPrimary(ClickableWidget w) {
		return w.getMessage().getContent() instanceof TranslatableTextContent t && PRIMARY.contains(t.getKey());
	}

	/** A glass top bar with the logo on list and settings screens, and a card behind the pause menu. */
	public static void drawChrome(DrawContext c, Screen screen) {
		if (!PaneConfig.get().themedGuis) {
			return;
		}
		glassUnits();
		PaneUi.alpha = PaneAnim.openProgress(0f, 240f);
		boolean boxes = PaneConfig.get().themeBoxes;
		if (screen instanceof GameMenuScreen && boxes) {
			int left = screen.width;
			int top = screen.height;
			int right = 0;
			int bottom = 0;
			for (Element e : screen.children()) {
				// only what fits inside the button column: corner and side buttons stay outside the card
				if (e instanceof ClickableWidget w && w.visible && !(w instanceof net.minecraft.client.gui.widget.TextWidget)
					&& w.getX() >= screen.width / 2 - 104 && w.getX() + w.getWidth() <= screen.width / 2 + 104) {
					left = Math.min(left, w.getX());
					top = Math.min(top, w.getY());
					right = Math.max(right, w.getX() + w.getWidth());
					bottom = Math.max(bottom, w.getY() + w.getHeight());
				}
			}
			if (right > left) {
				// the title belongs right above the buttons, inside the card
				for (Element e : screen.children()) {
					if (e instanceof net.minecraft.client.gui.widget.TextWidget t) {
						t.setY(top - 16);
					}
				}
				moveSideIcons(screen, left - 10, right + 10, top - 24, bottom + 10);
				PaneUi.glass(c, left - 10, top - 24, right - left + 20, bottom - top + 34, 10f);
			}
		} else if (screen instanceof MultiplayerScreen || screen instanceof SelectWorldScreen) {
			PaneLists.layout(c, screen);
		} else if (boxes && (screen instanceof OptionsScreen || screen instanceof GameOptionsScreen)) {
			int y = 4;
			int h = 22;
			PaneUi.glass(c, 6, y, screen.width - 12, h, 10f);
			PaneLogo.draw(c, 12, y + 3, h - 6);
			drawSweep(c, 20, y + h, screen.width - 40, 1, PaneUi.a(PaneUi.fade(PaneUi.accent(), 0.35f)),
				PaneUi.a(PaneUi.fade(0xFFFFFFFF, 0.55f)), 5200L, 120);
		}
		PaneUi.alpha = 1f;
	}

	/**
	 * Icon buttons of other mods (Flashback's record button) that sit against the column would stick
	 * into the card. They go just outside it, stacked from the top.
	 */
	private static void moveSideIcons(Screen screen, int left, int right, int top, int bottom) {
		int nextLeft = top;
		int nextRight = top;
		for (Element e : screen.children()) {
			if (!(e instanceof ClickableWidget w) || !w.visible || w.getWidth() > 24 || w.getHeight() > 24
				// Essential's stand-ins: moving one moves Essential's own button
				|| w.getMessage().getString().startsWith("<essential_")) {
				continue;
			}
			int x = w.getX();
			boolean inColumn = x >= screen.width / 2 - 104 && x + w.getWidth() <= screen.width / 2 + 104;
			boolean touches = x < right && x + w.getWidth() > left && w.getY() < bottom && w.getY() + w.getHeight() > top;
			if (inColumn || !touches) {
				continue;
			}
			if (x + w.getWidth() / 2 > screen.width / 2) {
				w.setPosition(right + 4, nextRight);
				nextRight += w.getHeight() + 4;
			} else {
				w.setPosition(left - 4 - w.getWidth(), nextLeft);
				nextLeft += w.getHeight() + 4;
			}
		}
	}

	/** Draws only the rounded frame; the icon/label is drawn afterwards by vanilla. */
	public static void drawButtonFrame(DrawContext c, ClickableWidget w) {
		int x = w.getX();
		int y = w.getY();
		int wd = w.getWidth();
		int ht = w.getHeight();

		float intro = PaneAnim.widgetIntro(w);
		boolean hot = w.active && hot(w);
		float cur = anim(w, hot);
		boolean down = w.active && w.isHovered() && mouseDown();
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		// grows a little on hover, squeezes while pressed
		float g = PaneAnim.spring(w, down ? -0.6f : (hot ? 0.8f : 0f));

		glassUnits();
		PaneUi.alpha = intro;
		c.getMatrices().pushMatrix();
		if (isWardrobeIcon(w)) {
			// only the wardrobe icon sits two screen pixels right and down of the middle
			float nudge = 2f / PaneUi.px;
			c.getMatrices().translate(nudge, nudge);
		}
		float bx = x - g;
		float by = y - g;
		float bw = wd + 2 * g;
		float bh = ht + 2 * g;
		float r = Math.min(7f, ht / 2f);
		if (PaneLists.openTab(w)) {
			PaneUi.rrect(c, bx, by, bw, bh, r, PaneUi.fade(accent, 0.85f));
		} else if (w.active) {
			// the same flat tiles as the main menu: glass, a light layer, accent for the main choice
			PaneUi.rrect(c, bx, by, bw, bh, r, PaneUi.GLASS);
			PaneUi.rrect(c, bx, by, bw, bh, r, isPrimary(w) ? lerp(accent, 0xFFFFFFFF, 0.14f * cur)
				: PaneUi.fade(0x40FFFFFF, 0.45f + 0.5f * cur));
		} else {
			PaneUi.rrect(c, bx, by, bw, bh, r, 0x8C14161C);
			PaneUi.rrectBorder(c, bx, by, bw, bh, r, 1f, 0x2AFFFFFF);
		}
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	public static void drawButton(DrawContext c, ClickableWidget w) {
		drawButtonFrame(c, w);
		float intro = PaneAnim.widgetIntro(w);
		float cur = anim(w, w.active && hot(w));
		int text = PaneLists.openTab(w) ? 0xFFFFFFFF
			: w.active ? lerp(PaneUi.TEXT_DIM, 0xFFFFFFFF, 0.6f + 0.4f * cur) : PaneUi.TEXT_FAINT;
		drawLabel(c, w, scaleAlpha(text, intro));
	}

	/** Check mark in real screen pixels; progress (0..1) draws it step by step. */
	private static void drawCheck(DrawContext c, int x, int y, int size, float progress) {
		if (progress <= 0.02f) {
			return;
		}
		int s = Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1.0f / s, 1.0f / s);
		float px = size * s;
		float ox = x * s;
		float oy = y * s;
		int rad = Math.max(1, Math.round(px * 0.075f));
		float[][] pts = {{0.24f, 0.52f}, {0.44f, 0.72f}, {0.78f, 0.30f}};
		float total = 0f;
		float[] lens = new float[pts.length - 1];
		for (int seg = 0; seg < lens.length; seg++) {
			lens[seg] = (float) Math.hypot(pts[seg + 1][0] - pts[seg][0], pts[seg + 1][1] - pts[seg][1]);
			total += lens[seg];
		}
		float done = 0f;
		for (int seg = 0; seg < pts.length - 1; seg++) {
			float ax = ox + pts[seg][0] * px;
			float ay = oy + pts[seg][1] * px;
			float bx = ox + pts[seg + 1][0] * px;
			float by = oy + pts[seg + 1][1] * px;
			int steps = Math.max(2, (int) (Math.hypot(bx - ax, by - ay) / Math.max(1f, rad * 0.5f)));
			for (int i = 0; i <= steps; i++) {
				float t = i / (float) steps;
				if ((done + lens[seg] * t) / total > progress) {
					continue;
				}
				int cx = Math.round(ax + (bx - ax) * t);
				int cy = Math.round(ay + (by - ay) * t);
				roundedRectPx(c, cx - rad, cy - rad, cx + rad, cy + rad, rad, 0xFFFFFFFF);
			}
			done += lens[seg];
		}
		c.getMatrices().popMatrix();
	}

	/** Width of the last effect card: 24 on the HUD, wider in the inventory. */
	private static int effectCardWidth;

	/** The box behind a status effect. Effects from a beacon get an accent edge. */
	private static void drawEffectCard(DrawContext c, boolean ambient, int x, int y, int w, int h) {
		effectCardWidth = w;
		glassUnits();
		PaneUi.glass(c, x, y, w, h, 8f, 0xE6151821,
			ambient ? PaneUi.fade(0xFF000000 | PaneConfig.get().accentColor(), 0.7f) : 0x30FFFFFF);
	}

	/** True while a HUD mod draws an effect icon: it brings its own background, without tile or bar. */
	static boolean plainEffectIcon;

	/** A tile and a bar in the effect's own colour, drawn under its icon. */
	private static void drawEffectTile(DrawContext c, Identifier effect, int x, int y, int w, int h) {
		var type = Registries.STATUS_EFFECT.get(effect);
		if (type == null) {
			return;
		}
		int color = 0xFF000000 | type.getColor();
		glassUnits();
		// solid colours: vanilla may pass through here twice for one icon
		PaneUi.rrect(c, x - 2, y - 2, w + 4, h + 4, 6f, lerp(0xFF1A1D26, color, 0.3f));
		if (effectCardWidth > 24) {
			PaneUi.rrect(c, x - 5.5f, y + 2, 2f, h - 4, 1f, color);
		} else {
			PaneUi.rrect(c, x + 3, y + h + 0.5f, w - 6, 1.5f, 0.7f, color);
		}
	}

	/**
	 * Replaces vanilla sprites (tooltips, text fields, checkboxes, scrollers, slot highlight,
	 * creative tabs, anvil/enchanting parts...) with smooth, animated, code-drawn versions.
	 * Returns true when the sprite was handled (the caller then cancels the vanilla draw).
	 */
	public static boolean drawThemedSprite(DrawContext c, Identifier id, int x, int y, int w, int h, int color) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || PaneCompat.rawSprites || "pane".equals(id.getNamespace())
			|| PanePacks.yields(Identifier.of(id.getNamespace(), "textures/gui/sprites/" + id.getPath() + ".png"))) {
			return false;
		}
		String path = id.getPath();
		if (cfg.themeButtons && (path.startsWith("widget/locked_button") || path.startsWith("widget/unlocked_button"))) {
			drawLock(c, path, x, y, w, h);
			return true;
		}
		if (cfg.themedGuis && path.contains("effect_background")) {
			drawEffectCard(c, path.endsWith("_ambient"), x, y, w, h);
			return true;
		}
		if (cfg.themedGuis && !plainEffectIcon && path.startsWith("mob_effect/")) {
			drawEffectTile(c, Identifier.of(id.getNamespace(), path.substring("mob_effect/".length())), x, y, w, h);
			return false; // vanilla draws the icon on top
		}
		if (!"minecraft".equals(id.getNamespace())) {
			// preview windows of other mods (for example ShulkerBoxTooltip)
			if (!cfg.themedGuis || !path.contains("tooltip") || path.startsWith("tooltip/") || w < 30 || h < 30) {
				return false;
			}
			drawModPreview(c, x, y, w, h, color);
			return true;
		}
		if (path.startsWith("hud/hotbar")) {
			return cfg.themedGuis && drawHotbarSprite(c, path, x, y, w, h, color);
		}
		if (path.startsWith("recipe_book/")) {
			return cfg.themedGuis && drawRecipeSprite(c, path.substring("recipe_book/".length()), x, y, w, h);
		}

		if (path.equals("widget/tab") || path.equals("widget/tab_selected") || path.equals("widget/tab_highlighted")
			|| path.equals("widget/tab_selected_highlighted")) {
			return drawTab(c, path, x, y, w, h);
		}

		// tooltips: the colour follows the accent
		if (path.startsWith("tooltip/") && !cfg.themeBoxes && tooltipTint == 0) {
			return false;
		}
		if (path.equals("tooltip/background")) {
			drawTooltip(c, x, y, w, h);
			return true;
		}
		if (path.equals("tooltip/frame")) {
			return true;
		}

		if (path.startsWith("container/")) {
			return cfg.themedGuis && drawContainerSprite(c, path, x, y, w, h);
		}

		if (path.startsWith("server_list/move_")) {
			drawMove(c, path, x, y);
			return true;
		}

		if (path.equals("widget/scroller") || path.equals("widget/scroller_background")
			|| path.equals("world_list/join") || path.equals("world_list/join_highlighted")
			|| path.equals("server_list/join") || path.equals("server_list/join_highlighted")) {
			if (path.startsWith("widget/scroller") && !cfg.themeScrollbars) {
				return false;
			}
			return drawMisc(c, path, x, y, w, h);
		}
		boolean field = path.equals("widget/text_field") || path.equals("widget/text_field_highlighted");
		boolean box = path.equals("widget/checkbox") || path.equals("widget/checkbox_highlighted")
			|| path.equals("widget/checkbox_selected") || path.equals("widget/checkbox_selected_highlighted");
		if (!field && !box) {
			return false;
		}
		if (!cfg.themeInputs) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		int accent = 0xFF000000 | cfg.accentColor();
		// vanilla keeps a clicked checkbox "highlighted", so check the mouse as well
		boolean hot = path.endsWith("_highlighted")
			&& (field || mouseIn(x, y, w, h) || mc.getNavigationType().isKeyboard());
		if (field) {
			float f = PaneAnim.approachKey(key(x, y, 1), hot ? 1f : 0f, 14f);
			glow(c, x, y, w, h, 6, accent, f * 0.8f);
			glassUnits();
			PaneUi.glass(c, x, y, w, h, 7f, lerp(0xD00F1117, 0xE8181B24, f), lerp(PaneUi.BORDER, accent, f));
			return true;
		}
		boolean checked = path.contains("selected");
		float hv = PaneAnim.approachKey(key(x, y, 2), hot ? 1f : 0f, 16f);
		float ck = PaneAnim.approachKey(key(x, y, 3), checked ? 1f : 0f, 14f);
		int border = lerp(lerp(pal(0xFF2E3A66), accent, hv), accent, ck);
		int fill = lerp(pal(0xFF12162B), accent, 0.75f * ck);
		glow(c, x, y, w, h, 4, accent, Math.max(hv, ck * 0.5f));
		roundedRect(c, x, y, x + w, y + h, 4, border);
		roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 3, fill);
		drawCheck(c, x, y, Math.min(w, h), ck);
		return true;
	}

	/** The difficulty lock next to the difficulty button. */
	private static void drawLock(DrawContext c, String path, int x, int y, int w, int h) {
		boolean locked = path.startsWith("widget/locked");
		boolean hot = path.endsWith("_highlighted");
		float hv = PaneAnim.approachKey(key(x, y, 9), hot ? 1f : 0f, 16f);
		glassUnits();
		PaneUi.rrect(c, x, y, w, h, 7f, PaneUi.GLASS);
		PaneUi.rrect(c, x, y, w, h, 7f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.5f * hv));
		int col = path.endsWith("_disabled") ? PaneUi.TEXT_FAINT : PaneUi.TEXT;
		float cx = x + w / 2f;
		float cy = y + h / 2f;
		PaneUi.rrect(c, cx - 4.5f, cy - 0.5f, 9f, 6.5f, 1.8f, col);
		float lift = locked ? 0f : 2f;
		PaneUi.line(c, cx - 2.8f, cy - 0.5f, cx - 2.8f, cy - 3.5f - lift, 1.4f, col);
		PaneUi.line(c, cx - 2.8f, cy - 3.5f - lift, cx, cy - 5.5f - lift, 1.4f, col);
		PaneUi.line(c, cx, cy - 5.5f - lift, cx + 2.8f, cy - 3.5f - lift, 1.4f, col);
		PaneUi.line(c, cx + 2.8f, cy - 3.5f - lift, cx + 2.8f, cy - (locked ? 0.5f : 3.5f), 1.4f, col);
	}

	/** Reorder arrows of a server: two small chips in the left half of the icon, where vanilla clicks them. */
	private static void drawMove(DrawContext c, String path, int x, int y) {
		boolean up = path.startsWith("server_list/move_up");
		float hv = PaneAnim.approachKey(key(x, y, up ? 10 : 11), path.endsWith("_highlighted") ? 1f : 0f, 18f);
		glassUnits();
		float bx = x + 2f;
		float by = y + (up ? 2f : 17f);
		float g = hv * 0.8f;
		PaneUi.rrect(c, bx - g, by - g, 12f + 2 * g, 13f + 2 * g, 4f,
			lerp(0xD9151821, 0xFF000000 | PaneConfig.get().accentColor(), hv));
		float cx = bx + 6f;
		float cy = by + 6.5f - (up ? 1f : -1f) * hv;
		float d = up ? -1.8f : 1.8f;
		PaneUi.line(c, cx - 3f, cy - d, cx, cy + d, 1.3f, PaneUi.TEXT);
		PaneUi.line(c, cx, cy + d, cx + 3f, cy - d, 1.3f, PaneUi.TEXT);
	}

	/** Set while a tooltip of a coloured box is drawn. */
	static int tooltipTint;

	/** One inventory slot as Pane (or, with its GUIs off, the game) draws it; x and y of the item. */
	static void slot(DrawContext c, int x, int y) {
		if (PaneConfig.get().themedGuis) {
			roundedRect(c, x - 1, y - 1, x + 17, y + 17, 3, pal(0xFF222A4A));
			roundedRect(c, x, y, x + 16, y + 16, 2, pal(0xFF0A0D1B));
		} else {
			c.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
				Identifier.ofVanilla("container/slot"), x - 1, y - 1, 18, 18);
		}
	}

	private static void drawTooltip(DrawContext c, int sx, int sy, int sw, int sh) {
		PaneConfig cfg = PaneConfig.get();
		// the sprite has a 9px transparent margin all round
		int x1 = sx + 9;
		int y1 = sy + 9;
		int x2 = sx + sw - 9;
		int y2 = sy + sh - 9;
		int accent = 0xFF000000 | cfg.accentColor();
		int tint = tooltipTint;
		roundedRect(c, x1, y1, x2, y2, 5, tint == 0 ? 0x34FFFFFF : tint);
		roundedRect(c, x1 + 1, y1 + 1, x2 - 1, y2 - 1, 4, tint == 0 ? 0xF6151821 : lerp(0xF6151821, tint, 0.4f));
	}

	private static boolean drawMisc(DrawContext c, String path, int x, int y, int w, int h) {
		PaneConfig cfg = PaneConfig.get();
		int accent = 0xFF000000 | cfg.accentColor();
		if (path.equals("widget/scroller_background")) {
			roundedRect(c, x, y, x + w, y + h, Math.max(1, w / 2), scaleAlpha(pal(0xFF0A0D1B), 0.85f));
			return true;
		}
		if (path.equals("widget/scroller")) {
			boolean hot = mouseIn(x - 3, y, w + 6, h);
			float hv = PaneAnim.approachKey(key(x, y, 4), hot ? 1f : 0f, 16f);
			int grow = Math.round(hv);
			int col = lerp(pal(0xFF3A4A8A), accent, 0.35f + 0.65f * hv);
			roundedRect(c, x - grow, y, x + w + grow, y + h, Math.max(1, w / 2 + grow), col);
			return true;
		}
		boolean hot = path.endsWith("_highlighted");
		float hv = PaneAnim.approachKey(key(x, y, 7), hot ? 1f : 0f, 18f);
		int pad = Math.max(3, w / 5);
		int size = Math.min(w, h) - pad * 2;
		int cx = x + (w - size) / 2;
		int cy = y + (h - size) / 2;
		if (path.startsWith("server_list/")) {
			size = 14;
			cx = x + w - size - 2;
			cy = y + (h - size) / 2;
		}
		int grow = Math.round(hv * 2f);
		if (path.startsWith("server_list/")) {
			grow = Math.round(hv);
		}
		roundedRect(c, cx - grow, cy - grow, cx + size + grow, cy + size + grow, (size + grow * 2) / 2,
			lerp(scaleAlpha(pal(0xFF12162B), 0.9f), accent, hv));
		drawPlayIcon(c, cx - grow, cy - grow, size + grow * 2, lerp(0xFFB4BCDC, 0xFFFFFFFF, hv));
		return true;
	}

	/** Replaces the grey overlay square over world and server icons on hover. */
	public static boolean drawHoverTile(DrawContext c, int x1, int y1, int x2, int y2, int color) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.themeInputs) {
			return false;
		}
		float a = PaneAnim.appear(key(x1, y1, 8), 16f);
		int accent = 0xFF000000 | cfg.accentColor();
		roundedRect(c, x1, y1, x2, y2, 4, scaleAlpha(lerp(accent, 0xFFFFFFFF, 0.1f), 0.9f * a));
		roundedRect(c, x1 + 1, y1 + 1, x2 - 1, y2 - 1, 3,
			scaleAlpha(lerp(pal(0xFF0A0D1B), accent, 0.2f), 0.82f * a));
		return true;
	}

	/** Fill overrides: hover tile of world/server icons and the inventory slot glow (old system). */
	public static boolean drawFillOverride(DrawContext c, int x1, int y1, int x2, int y2, int color) {
		if (color == 0xA0909090) {
			return drawHoverTile(c, x1, y1, x2, y2, color);
		}
		if (color == 0x80FFFFFF && x2 - x1 == 16 && y2 - y1 == 16) {
			PaneConfig cfg = PaneConfig.get();
			if (cfg.enabled && cfg.themedGuis && MinecraftClient.getInstance().currentScreen instanceof HandledScreen<?>) {
				int accent = 0xFF000000 | cfg.accentColor();
				roundedRect(c, x1, y1, x2, y2, 3, scaleAlpha(accent, 0.45f));
				return true;
			}
		}
		return false;
	}

	public static void drawLoadingBar(DrawContext c, int x, int y, int width, int height, float progress) {
		// the signature can be (x, y, width, height) or (x1, y1, x2, y2): both are recognised
		int w = width;
		int h = height;
		if (height > y) {
			w = width - x;
			h = height - y;
		}
		if (w <= 0 || h <= 0) {
			return;
		}
		PaneConfig cfg = PaneConfig.get();
		int accent = 0xFF000000 | cfg.accentColor();
		float shown = PaneAnim.approachKey(key(0, 0, 9), PaneAnim.clamp01(progress), 8f);
		int r = Math.max(2, h / 2);
		roundedRect(c, x - 1, y - 1, x + w + 1, y + h + 1, r + 1, pal(0xFF2E3A66));
		roundedRect(c, x, y, x + w, y + h, r, pal(0xFF0A0D1B));
		if (shown < 0.002f) {
			return;
		}
		int fw = Math.max(r * 2, (int) (w * shown));
		fw = Math.min(fw, w);
		roundedRect(c, x, y, x + fw, y + h, r, lerp(accent, 0xFFFFFFFF, 0.12f));
		if (cfg.animations) {
			c.enableScissor(x, y, x + fw, y + h);
			float t = (System.currentTimeMillis() % 1400L) / 1400f;
			int bx = x - 30 + (int) (t * (fw + 60));
			roundedRect(c, bx, y, bx + 30, y + h, r, 0x44FFFFFF);
			c.disableScissor();
		}
	}

	private static boolean drawListBackground(DrawContext c, String file, int x, int y, int w, int h) {
		// drawn with plain fills: a list can be as wide as the screen, too big for a cached shape
		int fill = file.startsWith("inworld_") ? 0x9014161C : 0xB014161C;
		roundedRect(c, x + 6, y + 2, x + w - 6, y + h - 2, 10, fill);
		c.fill(x + 16, y + 2, x + w - 16, y + 3, PaneUi.BORDER);
		c.fill(x + 16, y + h - 3, x + w - 16, y + h - 2, PaneUi.BORDER);
		return true;
	}

	/** The list card has its own border, so vanilla's separator lines are simply left out. */
	private static boolean drawSeparator() {
		return true;
	}

	private static boolean drawTab(DrawContext c, String path, int x, int y, int w, int h) {
		boolean selected = path.contains("selected");
		boolean hot = path.endsWith("highlighted");
		float hv = PaneAnim.approachKey(key(x, y, 11), hot ? 1f : 0f, 16f);
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		glassUnits();
		PaneUi.glass(c, x + 2, y + 3, w - 4, h - 5, 8f,
			selected ? scaleAlpha(accent, 0.38f) : lerp(PaneUi.GLASS, 0xD02A2F3D, hv),
			selected ? scaleAlpha(accent, 0.9f) : PaneUi.BORDER);
		return true;
	}

	private static long glowKey = Long.MIN_VALUE;
	private static long glowStart;
	private static long glowSeen;
	private static long ghostAt;
	private static int glowX;
	private static int glowY;
	private static int ghostX;
	private static int ghostY;

	private static boolean drawContainerSprite(DrawContext c, String path, int x, int y, int w, int h) {
		if (path.equals("container/slot") || path.equals("container/bundle/slot_background")) {
			recess(c, x, y, x + w, y + h, 1f);
			return true;
		}
		if (path.equals("container/bundle/slot_highlight_back")) {
			slotGlowRect(c, x, y, 1f);
			return true;
		}
		if (path.equals("container/bundle/slot_highlight_front")) {
			return true;
		}
		if (path.startsWith("container/bundle/bundle_progressbar")) {
			int accent = 0xFF000000 | PaneConfig.get().accentColor();
			if (path.endsWith("_border")) {
				pill(c, x, y, w, h, 5, pal(0xFF2E3A66), pal(0xFF0A0D1B));
			} else {
				roundedRect(c, x, y, x + w, y + h, 4, path.endsWith("_full") ? 0xFFCF4E45 : accent);
			}
			return true;
		}
		if (path.equals("container/slot_highlight_back")) {
			drawSlotGlow(c, x, y);
			return true;
		}
		if (path.equals("container/slot_highlight_front")) {
			return true;
		}
		if (path.startsWith("container/creative_inventory/tab_")) {
			return drawCreativeTab(c, path, x, y, w, h);
		}
		if (path.equals("container/creative_inventory/scroller") || path.equals("container/creative_inventory/scroller_disabled")) {
			return PaneConfig.get().themeScrollbars && drawCreativeScroller(c, path.endsWith("_disabled"), x, y, w, h);
		}
		if (path.equals("container/anvil/text_field") || path.equals("container/anvil/text_field_disabled")) {
			int accent = 0xFF000000 | PaneConfig.get().accentColor();
			boolean off = path.endsWith("_disabled");
			pill(c, x, y, w, h, 5, off ? pal(0xFF1E2233) : lerp(pal(0xFF2E3A66), accent, 0.55f),
				off ? pal(0xFF0C0F1A) : pal(0xFF0A0D1B));
			return true;
		}
		if (path.startsWith("container/enchanting_table/enchantment_slot")) {
			boolean off = path.endsWith("_disabled");
			boolean hot = path.endsWith("_highlighted");
			int accent = 0xFF000000 | PaneConfig.get().accentColor();
			float hv = PaneAnim.approachKey(key(x, y, 6), hot ? 1f : 0f, 16f);
			int base = pal(0xFF12162B);
			if (!off) {
				glow(c, x, y, w, h, 4, accent, hv);
			}
			pill(c, x, y, w, h, 4,
				off ? pal(0xFF1E2233) : lerp(lerp(pal(0xFF2E3A66), accent, 0.3f), accent, hv),
				off ? pal(0xFF0E1019) : lerp(base, lerp(base, accent, 0.5f), hv));
			return true;
		}
		return false;
	}

	/** Hover on an inventory slot: soft accent glow that zooms in, while the previous slot fades out. */
	private static void drawSlotGlow(DrawContext c, int sx, int sy) {
		long now = System.nanoTime();
		long k = ((long) sx << 32) ^ (sy & 0xFFFFFFFFL);
		if (k != glowKey) {
			if (glowKey != Long.MIN_VALUE && now - glowSeen < 150_000_000L) {
				ghostX = glowX;
				ghostY = glowY;
				ghostAt = now;
			}
			glowKey = k;
			glowStart = now;
			glowX = sx;
			glowY = sy;
		} else if (now - glowSeen > 150_000_000L) {
			glowStart = now;
		}
		glowSeen = now;
		boolean anim = PaneAnim.enabled();
		if (anim && ghostAt != 0 && now - ghostAt < 160_000_000L) {
			slotGlowRect(c, ghostX, ghostY, 0.8f * (1f - (now - ghostAt) / 160_000_000f));
		}
		float p = anim ? PaneAnim.easeOut((now - glowStart) / 120_000_000f) : 1f;
		slotGlowRect(c, sx, sy, p);
	}

	private static void slotGlowRect(DrawContext c, int sx, int sy, float a) {
		if (a <= 0.02f) {
			return;
		}
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		roundedRect(c, sx + 1, sy + 1, sx + 23, sy + 23, 6, scaleAlpha(accent, 0.16f * a));
		roundedRect(c, sx + 3, sy + 3, sx + 21, sy + 21, 4, scaleAlpha(accent, 0.9f * a));
		roundedRect(c, sx + 4, sy + 4, sx + 20, sy + 20, 3, scaleAlpha(lerp(pal(0xFF0A0D1B), accent, 0.3f), a));
	}

	private static boolean drawCreativeTab(DrawContext c, String path, int x, int y, int w, int h) {
		boolean top = path.contains("tab_top");
		boolean selected = !path.contains("unselected");
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		int panel = pal(0xFF11152A);
		boolean hot = !selected && mouseIn(x, y, w, h);
		float hv = PaneAnim.approachKey(key(x, y, 5), hot ? 1f : 0f, 16f);
		int border = selected ? lerp(pal(0xFF2E3A66), accent, 0.7f) : lerp(pal(0xFF2E3A66), accent, 0.6f * hv);
		int fill = selected ? panel : lerp(pal(0xFF0D1022), lerp(panel, accent, 0.35f), hv);
		int lift = Math.round(2f * hv);
		if (selected) {
			// the selected tab runs on into the panel
			int ty = y;
			roundedRect(c, x, ty, x + w, ty + h, 6, border);
			roundedRect(c, x + 1, ty + 1, x + w - 1, ty + h - 1, 5, fill);
			if (top) {
				c.fill(x + 1, ty + h - 8, x + w - 1, ty + h, panel);
			} else {
				c.fill(x + 1, ty, x + w - 1, ty + 8, panel);
			}
			return true;
		}
		// not selected: only the visible part (4px disappears under the panel)
		int ty = top ? y - lift : y + 4 + lift;
		int th = h - 4 + lift;
		roundedRect(c, x, ty, x + w, ty + th, 6, border);
		roundedRect(c, x + 1, ty + 1, x + w - 1, ty + th - 1, 5, fill);
		return true;
	}

	private static boolean drawCreativeScroller(DrawContext c, boolean disabled, int x, int y, int w, int h) {
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		boolean hot = !disabled && (mouseIn(x - 2, y, w + 4, h) || (mouseDown() && mouseIn(x - 6, y - 40, w + 12, h + 80)));
		float hv = PaneAnim.approachKey(key(x, 0, 10), hot ? 1f : 0f, 16f);
		if (disabled) {
			pill(c, x, y, w, h, 5, pal(0xFF1E2233), pal(0xFF151A2E));
		} else {
			glow(c, x, y, w, h, 5, accent, hv * 0.8f);
			pill(c, x, y, w, h, 5, lerp(pal(0xFF3A4A8A), accent, 0.4f + 0.6f * hv), lerp(pal(0xFF1A2240), accent, 0.35f + 0.4f * hv));
		}
		return true;
	}

	private static boolean drawRecipeSprite(DrawContext c, String name, int x, int y, int w, int h) {
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		boolean hi = name.endsWith("_highlighted");
		int line = pal(0xFF2E3A66);
		int dark = pal(0xFF0A0D1B);
		int panel = pal(0xFF11152A);
		if (name.startsWith("button")) {
			pill(c, x, y, w, h, 5, hi ? accent : line, hi ? lerp(dark, accent, 0.4f) : dark);
			// the book itself is drawn in the last frames only while it is open
			boolean open = System.nanoTime() - recipeSeen < 120_000_000L;
			drawBookIcon(c, x + w / 2f, y + h / 2f, PaneAnim.approachKey(key(0, 0, 15), open ? 1f : 0f, 11f), hi);
			return true;
		}
		if (name.startsWith("tab")) {
			drawRecipeTab(c, name.equals("tab_selected"), x, y, h);
			return true;
		}
		if (name.startsWith("slot_")) {
			boolean off = name.contains("uncraftable");
			int border = off ? 0xFF7A3A44 : lerp(line, accent, 0.6f);
			if (name.contains("many")) {
				pill(c, x + 3, y + 3, w - 4, h - 4, 4, border, dark);
				pill(c, x + 1, y + 1, w - 4, h - 4, 4, border, off ? 0xFF22141A : panel);
			} else {
				pill(c, x + 1, y + 1, w - 2, h - 2, 4, border, off ? 0xFF22141A : panel);
			}
			return true;
		}
		if (name.startsWith("filter_") || name.startsWith("furnace_filter_")) {
			boolean on = name.contains("enabled");
			long now = System.nanoTime();
			if (on != filterOn && now - filterSeen < 250_000_000L) {
				recipeSwitch = now; // "show craftable" / "show all": the grid comes in again
			}
			filterOn = on;
			filterSeen = now;
			float f = PaneAnim.approachKey(key(0, 0, 17), on ? 1f : 0f, 12f);
			pill(c, x, y, w, h, 6, hi || on ? accent : line, lerp(dark, lerp(dark, accent, 0.45f), f));
			if (f < 0.98f) {
				glassUnits();
				float size = 3f * (1f - f);
				for (int i = 0; i < 4; i++) {
					float sx = x + w / 2f - 2.5f + (i % 2) * 5f;
					float sy = y + h / 2f - 2.5f + (i / 2) * 5f;
					PaneUi.rrect(c, sx - size / 2f, sy - size / 2f, size, size, 1f, 0xFFB4BCDC);
				}
			}
			drawCheck(c, x + (w - 14) / 2, y + (h - 14) / 2, 14, f);
			return true;
		}
		if (name.startsWith("page_")) {
			pill(c, x, y, w, h, 4, hi ? accent : line, hi ? lerp(dark, accent, 0.4f) : dark);
			boolean forward = name.startsWith("page_forward");
			// a press on an arrow: the next page comes in the same way
			boolean press = hi && mouseDown();
			if (press && !pagePressed) {
				recipeSwitch = System.nanoTime();
			}
			if (hi) {
				pagePressed = press;
			}
			int s = guiScale();
			c.getMatrices().pushMatrix();
			c.getMatrices().scale(1.0f / s, 1.0f / s);
			float cx = (x + w / 2f) * s;
			float cy = (y + h / 2f) * s;
			float d = (forward ? 1f : -1f) * 2.5f * s;
			fillTrianglePx(c, cx - d, cy - 4f * s, cx - d, cy + 4f * s, cx + d, cy, 0xFFFFFFFF);
			c.getMatrices().popMatrix();
			return true;
		}
		if (name.equals("overlay_recipe")) {
			pill(c, x, y, w, h, 6, lerp(line, accent, 0.6f), panel);
			return true;
		}
		if (name.startsWith("crafting_overlay") || name.startsWith("furnace_overlay")) {
			boolean off = name.contains("disabled");
			pill(c, x + 1, y + 1, w - 2, h - 2, 4, hi ? accent : (off ? 0xFF7A3A44 : line),
				off ? 0xFF22141A : (hi ? lerp(dark, accent, 0.35f) : dark));
			return true;
		}
		return false;
	}

	private static long recipeSwitch;
	private static long recipeOpened;
	private static long recipeSeen;
	private static long filterSeen;
	private static boolean filterOn;
	private static boolean pagePressed;

	/** A small book that folds open (t = 1) and shut (t = 0), with a page turning in between. */
	private static void drawBookIcon(DrawContext c, float cx, float cy, float t, boolean hi) {
		glassUnits();
		int cover = hi ? 0xFF55C466 : 0xFF3E9B4F;
		int shade = hi ? 0xFF3E9B4F : 0xFF2C7A3B;
		int paper = 0xFFF6EFD9;
		int ink = 0xFFB9AD8C;
		float spine = cx - 5f + 5f * t;
		float right = 10f - 2f * t;
		float left = 8f * t;
		float top = cy - 6.5f + 0.5f * t;
		float high = 13f - t;
		PaneUi.rrect(c, spine - left, top, left + right, high, 1.8f, cover);
		// closed: the spine, the edge of the pages and a bookmark
		float shut = 1f - t;
		if (shut > 0.02f) {
			PaneUi.rrect(c, spine, top, 2.4f, high, 1.2f, PaneUi.fade(shade, shut));
			PaneUi.rrect(c, spine + 2.4f, top + high - 2.6f, right - 3f, 1.4f, 0.7f, PaneUi.fade(paper, shut));
			PaneUi.rrect(c, spine + 4f, top + 2.6f, 4.2f, 2.4f, 0.8f, PaneUi.fade(paper, shut));
			PaneUi.rrect(c, spine + 6.6f, top + high - 1.4f, 1.6f, 3f, 0.5f, PaneUi.fade(0xFFE0574C, shut));
		}
		if (t > 0.02f) {
			PaneUi.rrect(c, spine - left + 1f, top + 0.8f, Math.max(0f, left - 1.2f), high - 2.4f, 1f,
				PaneUi.fade(paper, t));
			PaneUi.rrect(c, spine + 0.2f, top + 0.8f, Math.max(0f, right - 1.2f), high - 2.4f, 1f,
				PaneUi.fade(paper, t));
			for (int i = 0; i < 3; i++) {
				float ly = top + 2.8f + i * 2.6f;
				PaneUi.rrect(c, spine - 6f * t, ly, 4.5f * t, 0.9f, 0.4f, PaneUi.fade(ink, t));
				PaneUi.rrect(c, spine + 1.6f, ly, 4.5f * t, 0.9f, 0.4f, PaneUi.fade(ink, t));
			}
			PaneUi.line(c, spine, top + 0.8f, spine, top + high - 1.2f, 0.9f, PaneUi.fade(shade, t));
		}
		if (t > 0.03f && t < 0.97f) {
			float turn = (float) Math.cos(t * Math.PI) * 7f;
			PaneUi.rrect(c, Math.min(spine, spine + turn), top - 0.6f, Math.abs(turn), high - 1.6f, 1f, 0xFFFFFBEA);
		}
	}

	/** Progress (0 to 1) of the recipe grid sliding in after opening the book, changing tab or filtering. */
	public static float recipeTransition() {
		if (!PaneAnim.enabled()) {
			return 1f;
		}
		return PaneAnim.easeOut(PaneAnim.clamp01((System.nanoTime() - recipeSwitch) / 240_000_000f));
	}

	/** How far the recipe at this place has popped in; the ones further from the first corner come later. */
	public static float recipePop(int x, int y) {
		if (!PaneAnim.enabled()) {
			return 1f;
		}
		if (gridSwitch != recipeSwitch) {
			gridSwitch = recipeSwitch;
			gridX = x; // the first one drawn is the top left one
			gridY = y;
		}
		int steps = Math.max(0, Math.min(8, (x - gridX) / 25 + (y - gridY) / 25));
		return PaneAnim.clamp01((System.nanoTime() - recipeSwitch - steps * 22_000_000L) / 240_000_000f);
	}

	private static long gridSwitch;
	private static int gridX;
	private static int gridY;

	/** How far the icon of the tab that was just drawn has to move from where the game puts it. */
	public static float tabIconShift;

	/** A side tab that is attached to the book; the selected one slides out and merges with it. */
	private static void drawRecipeTab(DrawContext c, boolean selected, int x, int y, int h) {
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		// vanilla draws the selected tab 2px further left; the book itself starts here
		int edge = x + (selected ? 32 : 30);
		float sel = PaneAnim.approachKey(key(edge, y, 12), selected ? 1f : 0f, 13f);
		float hv = PaneAnim.approachKey(key(edge, y, 13), mouseIn(x, y, edge - x, h) ? 1f : 0f, 14f);
		float opened = PaneAnim.enabled()
			? PaneAnim.easeOut((System.nanoTime() - recipeOpened) / 260_000_000f) : 1f;
		int left = edge - Math.round((27f + 5f * sel + 2f * hv * (1f - sel)) * (0.6f + 0.4f * opened));
		tabIconShift = -2f * sel - 1.5f * hv * (1f - sel) - (selected ? -2f : 0f);
		int bookBorder = lerp(pal(0xFF2E3A66), accent, 0.5f);
		int border = lerp(lerp(pal(0xFF2E3A66), accent, 0.5f * hv), bookBorder, sel);
		int fill = lerp(lerp(pal(0xFF0A0D1B), accent, 0.2f * hv), pal(0xFF11152A), sel);
		// the selected tab covers the book's border, so both become one shape
		int end = selected ? edge + 1 : edge;
		c.enableScissor(left, y + 1, end, y + h - 1);
		roundedRect(c, left, y + 1, end + 8, y + h - 1, 6, border);
		roundedRect(c, left + 1, y + 2, end + 8, y + h - 2, 5, fill);
		c.disableScissor();
		if (selected) {
			// one bar for all tabs, which glides to the chosen one and stretches on the way
			float at = PaneAnim.approachKey(key(edge, 0, 16), y, 15f);
			float stretch = Math.min(10f, Math.abs(y - at) * 0.3f);
			glassUnits();
			PaneUi.rrect(c, edge - 30f, at + h / 2f - 8f - stretch / 2f, 2f, 16f + stretch, 1f, accent);
		}
	}

	private static boolean drawHotbarSprite(DrawContext c, String path, int x, int y, int w, int h, int color) {
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		float a = ((color >>> 24) & 0xFF) / 255f;
		int edge = scaleAlpha(lerp(pal(0xFF2E3A66), accent, 0.5f), a);
		int back = scaleAlpha(pal(0xD011152A), a);
		int slot = scaleAlpha(pal(0x900A0D1B), a);
		if (path.equals("hud/hotbar")) {
			roundedRect(c, x, y, x + w, y + h, 6, edge);
			roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 5, back);
			for (int i = 0; i < 9; i++) {
				roundedRect(c, x + 2 + i * 20, y + 2, x + 20 + i * 20, y + h - 2, 4, slot);
			}
			return true;
		}
		if (path.equals("hud/hotbar_selection")) {
			// glides to the newly chosen slot
			float sx = PaneAnim.approachKey(key(0, y, 14), x, 22f);
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(sx - x, 0f);
			roundedRect(c, x, y, x + w, y + h, 6, accent);
			roundedRect(c, x + 2, y + 2, x + w - 2, y + h - 2, 4, scaleAlpha(lerp(pal(0xFF11152A), accent, 0.3f), a));
			c.getMatrices().popMatrix();
			return true;
		}
		if (path.startsWith("hud/hotbar_offhand_")) {
			int left = path.endsWith("left") ? x : x + 7;
			roundedRect(c, left, y + 1, left + 22, y + 23, 6, edge);
			roundedRect(c, left + 1, y + 2, left + 21, y + 22, 5, back);
			return true;
		}
		return false;
	}

	/** The paper of the recipe book, including the magnifying glass next to the search field. */
	private static void drawRecipeBook(DrawContext c, int x, int y, int w, int h) {
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		long now = System.nanoTime();
		if (now - recipeSeen > 250_000_000L) {
			recipeSwitch = now; // the book has just been opened
			recipeOpened = now;
		}
		recipeSeen = now;
		int border = lerp(pal(0xFF2E3A66), accent, 0.5f);
		int fill = pal(0xFF11152A);
		pill(c, x, y, w, h, 8, border, fill);
		// tighter corners on the left: the side tabs there must meet a straight edge
		for (int top : new int[] {y, y + h - 9}) {
			c.enableScissor(x, top, x + 9, top + 9);
			int from = top == y ? y : y + h - 24;
			roundedRect(c, x, from, x + 24, from + 24, 3, border);
			roundedRect(c, x + 1, from + 1, x + 23, from + 23, 2, fill);
			c.disableScissor();
		}
		glassUnits();
		PaneUi.circleRing(c, x + 15f, y + 18.5f, 4f, 1.2f, 0xFFB4BCDC);
		PaneUi.line(c, x + 18f, y + 21.5f, x + 21f, y + 24.5f, 1.4f, 0xFFB4BCDC);
	}

	private static void drawModPreview(DrawContext c, int x, int y, int w, int h, int tint) {
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		int border = (tint & 0xFFFFFF) == 0xFFFFFF ? lerp(pal(0xFF2E3A66), accent, 0.5f) : 0xFF000000 | tint;
		pill(c, x, y, w, h, 6, border, pal(0xFF11152A));
		if ((w - 14) % 18 == 0 && (h - 14) % 18 == 0) {
			for (int sy = y + 7; sy < y + h - 7; sy += 18) {
				for (int sx = x + 7; sx < x + w - 7; sx += 18) {
					recess(c, sx, sy, sx + 18, sy + 18, 1f);
				}
			}
		}
	}

	private static final Map<Long, Integer> PALETTE = new HashMap<>();

	private static float[] rgbToHsv(int rgb) {
		float r = ((rgb >> 16) & 0xFF) / 255f;
		float g = ((rgb >> 8) & 0xFF) / 255f;
		float b = (rgb & 0xFF) / 255f;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float d = max - min;
		float h;
		if (d == 0) {
			h = 0;
		} else if (max == r) {
			h = ((g - b) / d) % 6f;
		} else if (max == g) {
			h = (b - r) / d + 2f;
		} else {
			h = (r - g) / d + 4f;
		}
		h /= 6f;
		if (h < 0) {
			h += 1f;
		}
		return new float[] {h, max == 0 ? 0 : d / max, max};
	}

	private static int hsvToRgb(float h, float s, float v) {
		float hh = (h - (float) Math.floor(h)) * 6f;
		int i = (int) Math.floor(hh);
		float f = hh - i;
		float p = v * (1 - s);
		float q = v * (1 - s * f);
		float t = v * (1 - s * (1 - f));
		float r;
		float g;
		float b;
		switch (i % 6) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
	}

	/** Turns one of the theme colours into the neutral graphite of the main menu, with a hint of the accent. */
	public static int pal(int argb) {
		int accent = PaneConfig.get().accentColor();
		long key = ((long) accent << 32) | (argb & 0xFFFFFFFFL);
		Integer cached = PALETTE.get(key);
		if (cached != null) {
			return cached;
		}
		float[] a = rgbToHsv(accent);
		float[] c = rgbToHsv(argb & 0xFFFFFF);
		int out = (argb & 0xFF000000) | hsvToRgb(a[0], c[1] * 0.3f, c[2]);
		PALETTE.put(key, out);
		return out;
	}

	private static void fillTrianglePx(DrawContext c, float ax, float ay, float bx, float by, float cx, float cy, int color) {
		float[] xs = {ax, bx, cx};
		float[] ys = {ay, by, cy};
		int minY = (int) Math.floor(Math.min(ay, Math.min(by, cy)));
		int maxY = (int) Math.ceil(Math.max(ay, Math.max(by, cy)));
		int minX = (int) Math.floor(Math.min(ax, Math.min(bx, cx)));
		int maxX = (int) Math.ceil(Math.max(ax, Math.max(bx, cx)));
		int wd = maxX - minX;
		if (wd <= 0 || maxY <= minY) {
			return;
		}
		int a0 = (color >>> 24) & 0xFF;
		final int sub = 4;
		float[] cov = new float[wd];
		for (int y = minY; y < maxY; y++) {
			java.util.Arrays.fill(cov, 0f);
			boolean any = false;
			for (int k = 0; k < sub; k++) {
				float yy = y + (k + 0.5f) / sub;
				float lo = Float.MAX_VALUE;
				float hi = -Float.MAX_VALUE;
				for (int e = 0; e < 3; e++) {
					int f = (e + 1) % 3;
					float y1 = ys[e];
					float y2 = ys[f];
					if (y1 == y2 || yy < Math.min(y1, y2) || yy > Math.max(y1, y2)) {
						continue;
					}
					float x = xs[e] + (yy - y1) / (y2 - y1) * (xs[f] - xs[e]);
					lo = Math.min(lo, x);
					hi = Math.max(hi, x);
				}
				if (hi <= lo) {
					continue;
				}
				any = true;
				for (int px = (int) Math.floor(lo); px < Math.ceil(hi); px++) {
					float o = Math.min(hi, px + 1) - Math.max(lo, px);
					if (o > 0 && px - minX >= 0 && px - minX < wd) {
						cov[px - minX] += o / sub;
					}
				}
			}
			if (!any) {
				continue;
			}
			int i = 0;
			while (i < wd) {
				int q = Math.round(Math.min(1f, cov[i]) * 32);
				int j = i + 1;
				while (j < wd && Math.round(Math.min(1f, cov[j]) * 32) == q) {
					j++;
				}
				if (q > 0) {
					int col = (Math.round(a0 * q / 32f) << 24) | (color & 0xFFFFFF);
					c.fill(minX + i, y, minX + j, y + 1, col);
				}
				i = j;
			}
		}
	}

	private static int guiScale() {
		return Math.max(1, MinecraftClient.getInstance().getWindow().getScaleFactor());
	}

	public static void drawPlayIcon(DrawContext c, int x, int y, int size, int color) {
		int s = guiScale();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1.0f / s, 1.0f / s);
		float px = size * s;
		float ox = x * s;
		float oy = y * s;
		fillTrianglePx(c,
			ox + px * 0.38f, oy + px * 0.27f,
			ox + px * 0.38f, oy + px * 0.73f,
			ox + px * 0.76f, oy + px * 0.50f, color);
		c.getMatrices().popMatrix();
	}

	/** Smooth arrow pointing right (GUI units), used where vanilla textures had one. */
	public static void drawArrow(DrawContext c, int x1, int x2, int cy, int color) {
		int s = guiScale();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1.0f / s, 1.0f / s);
		int t = Math.max(2, 3 * s);
		int head = 7 * s;
		int X1 = x1 * s;
		int X2 = x2 * s;
		int CY = cy * s;
		roundedRectPx(c, X1, CY - t / 2, X2 - head + s, CY + t / 2, t / 2, color);
		fillTrianglePx(c, X2 - head, CY - 5 * s, X2 - head, CY + 5 * s, X2, CY, color);
		c.getMatrices().popMatrix();
	}

	public static void drawSlider(DrawContext c, ClickableWidget w, double value) {
		PaneConfig cfg = PaneConfig.get();
		int x = w.getX();
		int y = w.getY();
		int wd = w.getWidth();
		int ht = w.getHeight();

		float intro = PaneAnim.widgetIntro(w);
		boolean hot = w.active && hot(w);
		float cur = anim(w, hot);
		boolean down = w.active && w.isHovered() && mouseDown();
		float press = PaneAnim.approach(w, 1, down ? 1f : 0f, 30f);

		int accent = 0xFF000000 | cfg.accentColor();
		float target = (float) Math.max(0.0, Math.min(1.0, value));
		float v = PaneAnim.approach(w, 2, target, 26f); // the handle glides along
		float hx = x + v * (wd - 8);

		glassUnits();
		PaneUi.alpha = intro;
		PaneUi.rrect(c, x, y, wd, ht, 7f, PaneUi.GLASS);
		PaneUi.rrect(c, x, y, wd, ht, 7f, PaneUi.fade(0x40FFFFFF, 0.3f + 0.3f * cur));
		if (w.active) {
			PaneUi.rrect(c, x, y, hx - x + 8, ht, 7f, PaneUi.fade(accent, 0.5f + 0.15f * cur));
			// fixed size: growing by less than a pixel snaps in visible steps, a fading halo does not
			PaneUi.rrect(c, hx, y + 1, 8, ht - 2, 4f, PaneUi.fade(0x60FFFFFF, Math.min(1f, cur * 0.7f + press * 0.3f)));
			PaneUi.rrect(c, hx + 2, y + 3, 4, ht - 6, 2f, 0xFFFFFFFF);
		}
		PaneUi.alpha = 1f;
		int textColor = w.active ? lerp(0xFFD6DBF2, 0xFFFFFFFF, cur) : pal(0xFF70758A);
		drawLabel(c, w, scaleAlpha(textColor, intro));
	}

	public static boolean isThemedContainer(Object screen) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.themedGuis) {
			return false;
		}
		return screen instanceof HandledScreen<?>;
	}

	public static void drawContainerPanel(DrawContext c, HandledScreen<?> screen) {
		drawContainerPanel(c, screen, null);
	}

	/** tex = file name of the vanilla background (to recognise things like creative tabs), or null. */
	public static void drawContainerPanel(DrawContext c, HandledScreen<?> screen, String tex) {
		PaneConfig cfg = PaneConfig.get();
		HandledScreenAccessor a = (HandledScreenAccessor) screen;
		int x = a.pane$getX();
		int y = a.pane$getY();
		int w = a.pane$getBackgroundWidth();
		int h = a.pane$getBackgroundHeight();
		int accent = 0xFF000000 | cfg.accentColor();
		float intro = PaneAnim.openProgress(0f, 200f);

		roundedRect(c, x, y, x + w, y + h, 10, scaleAlpha(0xFF33363F, intro));
		roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 9, scaleAlpha(0xFF171920, intro));

		drawPanelDecor(c, screen, x, y, w, h, tex, intro);
		boxTint(c, screen, x, y, w, h);

		for (Slot slot : screen.getScreenHandler().slots) {
			if (slot.x < -2 || slot.y < -2 || slot.x > w || slot.y > h) {
				continue; // slots outside the panel (creative) are skipped
			}
			// slots appear as a wave from the top left corner
			float si = Math.min(intro, PaneAnim.openProgress(30f + (slot.x / 18 + slot.y / 18) * 12f, 180f));
			int sx = x + slot.x;
			int sy = y + slot.y;
			roundedRect(c, sx - 1, sy - 1, sx + 17, sy + 17, 3, scaleAlpha(pal(0xFF222A4A), si));
			roundedRect(c, sx, sy, sx + 16, sy + 16, 2, scaleAlpha(pal(0xFF0A0D1B), si));
		}
		panelDrawn = true;
	}

	/** The colour of the shulker box you just opened, washed over its screen. */
	public static void boxTint(DrawContext c, HandledScreen<?> screen, int x, int y, int w, int h) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.box || !cfg.boxScreenTint
				|| !(screen instanceof net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen)) {
			return;
		}
		if (screen != tintScreen) {
			tintScreen = screen;
			tintColour = 0;
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc.world != null && mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit
					&& mc.world.getBlockState(hit.getBlockPos()).getBlock()
						instanceof net.minecraft.block.ShulkerBoxBlock shulker && shulker.getColor() != null) {
				tintColour = shulker.getColor().getEntityColor() & 0xFFFFFF;
			}
		}
		if (tintColour != 0) {
			roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 9, 0x48000000 | tintColour);
		}
	}

	private static Object tintScreen;
	private static int tintColour;

	private static void recess(DrawContext c, int x1, int y1, int x2, int y2, float a) {
		roundedRect(c, x1, y1, x2, y2, 4, scaleAlpha(pal(0xFF222A4A), a));
		roundedRect(c, x1 + 1, y1 + 1, x2 - 1, y2 - 1, 3, scaleAlpha(pal(0xFF0A0D1B), a));
	}

	private static final int[] ENCHANT_BOOK = {14, 14, 52, 45};
	private static final int[] INV_PLAYER = {26, 8, 75, 78};
	private static final int[] CREATIVE_PLAYER = {73, 6, 105, 49};
	private static final int[] CREATIVE_SEARCH = {80, 4, 171, 17};
	private static final int[] CREATIVE_TRACK = {174, 17, 188, 131};

	private static void drawPanelDecor(DrawContext c, HandledScreen<?> screen, int ox, int oy, int w, int h, String tex, float a) {
		ScreenHandler hd = screen.getScreenHandler();
		if (screen instanceof InventoryScreen) {
			recess(c, ox + INV_PLAYER[0], oy + INV_PLAYER[1], ox + INV_PLAYER[2], oy + INV_PLAYER[3], a);
		}
		if (tex != null) {
			if (tex.endsWith("tab_inventory.png")) {
				recess(c, ox + CREATIVE_PLAYER[0], oy + CREATIVE_PLAYER[1], ox + CREATIVE_PLAYER[2], oy + CREATIVE_PLAYER[3], a);
			} else {
				if (tex.endsWith("tab_item_search.png")) {
					recess(c, ox + CREATIVE_SEARCH[0], oy + CREATIVE_SEARCH[1], ox + CREATIVE_SEARCH[2], oy + CREATIVE_SEARCH[3], a);
				}
				if (tex.endsWith("tab_items.png") || tex.endsWith("tab_item_search.png")) {
					recess(c, ox + CREATIVE_TRACK[0], oy + CREATIVE_TRACK[1], ox + CREATIVE_TRACK[2], oy + CREATIVE_TRACK[3], a);
				}
			}
		}
		if (hd instanceof EnchantmentScreenHandler) {
			recess(c, ox + ENCHANT_BOOK[0], oy + ENCHANT_BOOK[1], ox + ENCHANT_BOOK[2], oy + ENCHANT_BOOK[3], a);
		}
		drawPanelArrow(c, screen, ox, oy);
	}

	private static void arrowBetween(DrawContext c, int ox, int oy, Slot from, Slot to, int col) {
		int gap = to.x - (from.x + 16);
		int len = Math.min(24, gap - 8);
		if (len >= 8) {
			int x1 = from.x + 16 + (gap - len) / 2;
			drawArrow(c, ox + x1, ox + x1 + len, oy + to.y + 8, col);
		}
	}

	private static void drawPanelArrow(DrawContext c, HandledScreen<?> screen, int ox, int oy) {
		ScreenHandler h = screen.getScreenHandler();
		PaneConfig cfg = PaneConfig.get();
		float pulse = cfg.glowAnimation && cfg.animations
			? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 800.0) : 0.5f;
		int col = lerp(pal(0xFF2E3A66), 0xFF000000 | cfg.accentColor(), 0.35f + 0.2f * pulse);
		try {
			if (h instanceof CraftingScreenHandler || h instanceof PlayerScreenHandler) {
				int inputs = h instanceof CraftingScreenHandler ? 9 : 4;
				Slot result = h.slots.get(0);
				int right = 0;
				for (int i = 1; i <= inputs; i++) {
					right = Math.max(right, h.slots.get(i).x + 16);
				}
				int gap = result.x - right;
				int len = Math.min(24, gap - 8);
				if (len >= 8) {
					int x1 = right + (gap - len) / 2;
					drawArrow(c, ox + x1, ox + x1 + len, oy + result.y + 8, col);
				}
			} else if (h instanceof AbstractFurnaceScreenHandler) {
				arrowBetween(c, ox, oy, h.slots.get(0), h.slots.get(2), col);
			} else if (h instanceof AnvilScreenHandler) {
				Slot a = h.slots.get(0);
				Slot b = h.slots.get(1);
				arrowBetween(c, ox, oy, b, h.slots.get(2), col);
				int cx = ox + (a.x + 16 + b.x) / 2;
				int cy = oy + a.y + 8;
				roundedRect(c, cx - 4, cy - 1, cx + 5, cy + 2, 1, col);
				roundedRect(c, cx - 1, cy - 4, cx + 2, cy + 5, 1, col);
			} else if (h instanceof SmithingScreenHandler) {
				arrowBetween(c, ox, oy, h.slots.get(2), h.slots.get(3), col);
			} else if (h instanceof GrindstoneScreenHandler) {
				arrowBetween(c, ox, oy, h.slots.get(1), h.slots.get(2), col);
			}
		} catch (RuntimeException ignored) {
		}
	}

	/**
	 * Replaces (a) the main background of all inventory screens, (b) the menu list backgrounds and
	 * (c) the separator lines with drawn versions that follow the accent.
	 */
	public static boolean drawThemedTexture(DrawContext c, Identifier id, int x, int y, float u, float v, int w, int h) {
		if (!"minecraft".equals(id.getNamespace())) {
			return false;
		}
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || PanePacks.yields(id)) {
			return false;
		}
		String p = id.getPath();
		if (p.equals("textures/gui/recipe_book.png")) {
			if (!cfg.themedGuis) {
				return false;
			}
			drawRecipeBook(c, x, y, w, h);
			return true;
		}
		if (!cfg.themeBoxes && (p.endsWith("menu_list_background.png") || p.endsWith("_separator.png")
			|| p.equals("textures/gui/tab_header_background.png"))) {
			return false;
		}
		if (p.equals("textures/gui/menu_list_background.png") || p.equals("textures/gui/inworld_menu_list_background.png")) {
			return drawListBackground(c, p.substring("textures/gui/".length()), x, y, w, h);
		}
		if (p.equals("textures/gui/header_separator.png") || p.equals("textures/gui/footer_separator.png")
			|| p.equals("textures/gui/inworld_header_separator.png") || p.equals("textures/gui/inworld_footer_separator.png")) {
			return drawSeparator();
		}
		if (p.equals("textures/gui/tab_header_background.png")) {
			c.fill(x, y, x + w, y + h, 0x9014161C);
			return true;
		}
		if (u != 0f || v != 0f || !p.startsWith("textures/gui/container/")) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!(mc.currentScreen instanceof HandledScreen<?> screen) || !isThemedContainer(screen)) {
			return false;
		}
		HandledScreenAccessor a = (HandledScreenAccessor) screen;
		if (w != a.pane$getBackgroundWidth() || h != a.pane$getBackgroundHeight()) {
			return false;
		}
		drawContainerPanel(c, screen, p);
		return true;
	}

	private static float hash01(int n) {
		int x = n * 0x9E3779B1;
		x ^= x >>> 15;
		x *= 0x85EBCA6B;
		x ^= x >>> 13;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}

	public static void drawParticles(DrawContext c, int w, int h) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.particles || !cfg.animations) {
			return;
		}
		int s = guiScale();
		long now = System.currentTimeMillis();
		int rgb = lerp(0xFF000000 | cfg.accentColor(), 0xFFFFFFFF, 0.35f) & 0xFFFFFF;
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1.0f / s, 1.0f / s);
		for (int i = 0; i < 34; i++) {
			float sx = hash01(i * 3 + 1);
			float sy = hash01(i * 3 + 2);
			float sp = 0.35f + hash01(i * 3 + 3) * 0.9f;
			double ph = ((now % 3_600_000L) / 14000.0) * sp + sy;
			float phase = (float) (ph - Math.floor(ph));
			float px = (w * sx + (float) Math.sin(now / 2200.0 + i * 1.7) * 7f) * s;
			float py = h * (1f - phase) * s;
			int d = Math.max(2, Math.round((1f + (i % 3)) * s * 0.6f));
			int alpha = (int) (Math.sin(phase * Math.PI) * (30 + (i % 4) * 14));
			if (alpha < 3) {
				continue;
			}
			roundedRectPx(c, (int) px, (int) py, (int) px + d, (int) py + d, d / 2, (alpha << 24) | rgb);
		}
		c.getMatrices().popMatrix();
	}

	/** Own smooth title instead of the pixel logo (hidden through resources), with an intro animation. */
	public static void drawTitleLogo(DrawContext c, int screenWidth) {
		MinecraftClient mc = MinecraftClient.getInstance();
		TextRenderer tr = mc.textRenderer;
		int accent = 0xFF000000 | PaneConfig.get().accentColor();

		float p1 = PaneAnim.openProgress(40f, 520f);
		float p2 = PaneAnim.openProgress(260f, 500f);
		float p3 = PaneAnim.openProgress(420f, 500f);

		float scale = 4.5f;
		String title = "MINECRAFT";
		int tw = tr.getWidth(title);
		int dy = Math.round((1f - p1) * -14f);
		int ta = (int) (255 * Math.min(1f, p1 * 1.4f));
		if (ta >= 8) {
			c.getMatrices().pushMatrix();
			c.getMatrices().scale(scale, scale);
			c.drawTextWithShadow(tr, title, (int) ((screenWidth / 2f) / scale - tw / 2f), (int) ((26 + dy) / scale), (ta << 24) | 0xFFFFFF);
			c.getMatrices().popMatrix();
		}

		int barW = (int) (56 * p2);
		int by = 26 + (int) (9 * scale) + 4;
		if (barW > 0) {
			drawSweep(c, screenWidth / 2 - barW / 2, by, barW, 2, accent, lerp(accent, 0xFFFFFFFF, 0.6f), 2600L, 28);
		}

		int sa = (int) (255 * p3);
		if (sa >= 8) {
			String sub = "J A V A   E D I T I O N";
			c.drawCenteredTextWithShadow(tr, Text.literal(sub), screenWidth / 2, 26 + (int) (9 * scale) + 12, (sa << 24) | (pal(0xFF8FA0D8) & 0xFFFFFF));
		}
	}
}
