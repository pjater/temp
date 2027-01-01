package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Small pieces shared by the browser, the toasts and the drop screen. */
final class PaneKit {
	private PaneKit() {
	}

	/** Text whose middle (not its top) sits on cy, so labels are really centred in their button. */
	static float mid(DrawContext c, TextRenderer tr, String s, float x, float cy, int color, float scale, boolean bold) {
		return PaneUi.text(c, tr, s, x, cy - 3.9f * scale, color, scale, bold, false);
	}

	static String fit(TextRenderer tr, String s, float maxW, float scale, boolean bold) {
		if (PaneUi.width(tr, s, scale, bold) <= maxW) {
			return s;
		}
		int end = s.length();
		while (end > 0 && PaneUi.width(tr, s.substring(0, end) + "...", scale, bold) > maxW) {
			end--;
		}
		return s.substring(0, end) + "...";
	}

	static boolean in(float mx, float my, float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** A button that glides and grows under the mouse; id keeps its animation apart from others. */
	static void live(DrawContext c, TextRenderer tr, String id, String icon, String label, float x, float y, float w,
			float h, float mx, float my, boolean primary, boolean enabled) {
		boolean hot = enabled && in(mx, my, x, y, w, h);
		float hv = PaneAnim.approach(("live." + id).intern(), hot ? 1f : 0f, 16f);
		float g = PaneAnim.spring(("live.g." + id).intern(), hot ? 1.3f : 0f);
		button(c, tr, icon, label, x - g, y - g, w + 2f * g, h + 2f * g, hv, primary, enabled);
	}

	/** Pill with an optional icon and label, centred together. hv is 0..1. */
	static void button(DrawContext c, TextRenderer tr, String icon, String label, float x, float y, float w, float h,
			float hv, boolean primary, boolean enabled) {
		int fill = !enabled ? 0x18FFFFFF
			: primary ? PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.16f * hv)
			: PaneUi.fade(0x50FFFFFF, 0.45f + 0.5f * hv);
		PaneUi.rrect(c, x, y, w, h, Math.min(8f, h / 2f), fill);
		int color = enabled ? 0xFFFFFFFF : PaneUi.TEXT_DIM;
		float text = label.isEmpty() ? 0f : PaneUi.width(tr, label, 0.8f, primary);
		float glyph = icon == null ? 0f : 10f;
		float left = x + (w - text - glyph - (glyph > 0 && text > 0 ? 4f : 0f)) / 2f;
		if (icon != null) {
			PaneUi.iconScale = 1f + 0.18f * hv;
			PaneUi.vector(c, icon, left + 5f, y + h / 2f, 10f, color);
			PaneUi.iconScale = 1f;
			left += 14f;
		}
		if (!label.isEmpty()) {
			mid(c, tr, label, left, y + h / 2f, color, 0.8f, primary);
		}
	}
}
