package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.screen.slot.Slot;
import nl.coolmenu.mixin.HandledScreenAccessor;

import java.util.Map;
import java.util.WeakHashMap;

/** Zelf getekende UI-onderdelen (geen texturen, dus texture packs kunnen dit niet overschrijven). */
public final class CoolRender {
	private static final Map<ClickableWidget, Float> HOVER = new WeakHashMap<>();

	/** Wordt true zodra een eigen kist-paneel is getekend; dan krijgen labels een lichte kleur. */
	public static boolean panelDrawn = false;

	private CoolRender() {
	}

	public static void roundedRect(DrawContext c, int x1, int y1, int x2, int y2, int r, int color) {
		int w = x2 - x1;
		int h = y2 - y1;
		r = Math.min(r, Math.min(w, h) / 2);
		if (r <= 0) {
			c.fill(x1, y1, x2, y2, color);
			return;
		}
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int inset = (int) Math.ceil(r - Math.sqrt(r * r - dy * dy));
			c.fill(x1 + inset, y1 + i, x2 - inset, y1 + i + 1, color);
			c.fill(x1 + inset, y2 - i - 1, x2 - inset, y2 - i, color);
		}
		c.fill(x1, y1 + r, x2, y2 - r, color);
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

	public static void drawButton(DrawContext c, ClickableWidget w) {
		MinecraftClient mc = MinecraftClient.getInstance();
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
		int textColor = w.active ? 0xFFFFFFFF : 0xFF70758A;

		roundedRect(c, x, y, x + wd, y + ht, 4, border);
		roundedRect(c, x + 1, y + 1, x + wd - 1, y + ht - 1, 3, fill);
		c.drawCenteredTextWithShadow(mc.textRenderer, w.getMessage(), x + wd / 2, y + (ht - 8) / 2, textColor);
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

		roundedRect(c, x, y, x + wd, y + ht, 4, border);
		roundedRect(c, x + 1, y + 1, x + wd - 1, y + ht - 1, 3, track);
		if (w.active) {
			// gevuld deel tot aan het handvat
			roundedRect(c, x + 1, y + 1, hx + 5, y + ht - 1, 3, lerp(track, accent, 0.35f));
			// handvat
			int handle = lerp(accent, 0xFFFFFFFF, 0.25f * cur);
			roundedRect(c, hx, y, hx + 8, y + ht, 3, handle);
		}
		int textColor = w.active ? 0xFFFFFFFF : 0xFF70758A;
		c.drawCenteredTextWithShadow(mc.textRenderer, w.getMessage(), x + wd / 2, y + (ht - 8) / 2, textColor);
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

		roundedRect(c, x, y, x + w, y + h, 6, lerp(0xFF2E3A66, accent, 0.5f));
		roundedRect(c, x + 1, y + 1, x + w - 1, y + h - 1, 5, 0xFF11152A);

		for (Slot slot : screen.getScreenHandler().slots) {
			int sx = x + slot.x;
			int sy = y + slot.y;
			roundedRect(c, sx - 1, sy - 1, sx + 17, sy + 17, 2, 0xFF222A4A);
			roundedRect(c, sx, sy, sx + 16, sy + 16, 2, 0xFF0A0D1B);
		}
		panelDrawn = true;
	}
}
