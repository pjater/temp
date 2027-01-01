package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** The right-click menu of skins and screenshots: pops out of the cursor, rows slide in, icons move on hover. */
final class PaneMenu {
	enum Icon {
		VIEW, EDIT, DOWNLOAD, OPEN, FOLDER, DELETE
	}

	private PaneMenu() {
	}

	/** 0..1 since a moment; always done when animations are off. */
	static float since(long at, float ms) {
		return PaneAnim.enabled() ? PaneAnim.clamp01((System.currentTimeMillis() - at) / ms) : 1f;
	}

	/** Draws the box; everything up to {@link #end} scales with it. */
	static void begin(DrawContext c, float menuX, float menuY, float x, float y, float w, float h, long openedAt,
			boolean live, float open) {
		// pops out of the cursor with a little bounce, and shrinks back when it closes
		float size = live ? 0.45f + 0.55f * PaneAnim.easeOutBack(since(openedAt, 260f)) : 0.85f + 0.15f * open;
		float ax = Math.max(x, Math.min(menuX, x + w));
		float ay = Math.max(y, Math.min(menuY, y + h));
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(ax, ay);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-ax, -ay);
		PaneUi.alpha = open;
		PaneUi.glass(c, x, y, w, h, 10f, 0xFA151821, 0x38FFFFFF);
	}

	static void end(DrawContext c) {
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	/**
	 * One row of 19 units high. armedLeft is the part of the time to confirm that is left (1..0), or below zero
	 * when this row is not waiting for a second click.
	 */
	static void item(PaneTitleScreen s, DrawContext c, TextRenderer tr, long openedAt, boolean live, float open, int row,
			Icon icon, String id, String label, float x, float y, float w, float armedLeft, float shake, Runnable action) {
		float hv = s.area(id, x + 4f, y, w - 8f, 19f, action, null);
		float t = live ? since(openedAt + 30L + row * 50L, 240f) : 1f;
		boolean waiting = armedLeft >= 0f;
		float slide = (1f - PaneAnim.easeOutBack(t)) * -16f + (waiting ? shake : 0f);
		boolean danger = icon == Icon.DELETE;
		int color = danger ? PaneUi.RED : PaneUi.TEXT;
		PaneUi.alpha = open * PaneAnim.easeOut(t);
		PaneUi.pushHover(c, id, s.hovering(x + 4f, y, w - 8f, 19f), x + 4f, y, w - 8f, 19f);
		PaneUi.rrect(c, x + 4f, y, w - 8f, 19f, 6f, PaneUi.fade(danger ? 0x55CF4E45 : 0x30FFFFFF, waiting ? 1f : hv));
		if (waiting) {
			// runs out with the time you have to confirm
			PaneUi.rrect(c, x + 8f, y + 16.5f, (w - 16f) * armedLeft, 1.5f, 0.75f, PaneUi.RED);
		}
		icon(c, icon, x + 14f + slide, y + 9.5f, hv, waiting, color);
		PaneUi.text(c, tr, label, x + 23f + slide, y + 5.5f, color, 0.85f, false, false);
		PaneUi.popHover(c);
		PaneUi.alpha = open;
	}

	private static void icon(DrawContext c, Icon icon, float ix, float iy, float hv, boolean waiting, int color) {
		switch (icon) {
			case EDIT -> {
				float lift = 1.2f * hv;
				PaneUi.line(c, ix - 3f + lift, iy + 3f - lift, ix + 2.5f + lift, iy - 2.5f - lift, 1.8f, color);
				PaneUi.line(c, ix - 3.5f, iy + 4.5f, ix - 3.5f + 7f * hv, iy + 4.5f, 0.9f, color);
			}
			case DOWNLOAD -> {
				float drop = 1.5f * hv;
				PaneUi.line(c, ix, iy - 4f + drop, ix, iy + 1f + drop, 1.2f, color);
				PaneUi.line(c, ix - 2.5f, iy - 1.5f + drop, ix, iy + 1f + drop, 1.2f, color);
				PaneUi.line(c, ix + 2.5f, iy - 1.5f + drop, ix, iy + 1f + drop, 1.2f, color);
				PaneUi.line(c, ix - 3.5f, iy + 4.5f, ix + 3.5f, iy + 4.5f, 1.2f, color);
			}
			case VIEW -> {
				// an eye; the pupil grows
				PaneUi.line(c, ix - 4.5f, iy, ix - 2f, iy - 2.8f, 1f, color);
				PaneUi.line(c, ix - 2f, iy - 2.8f, ix + 2f, iy - 2.8f, 1f, color);
				PaneUi.line(c, ix + 2f, iy - 2.8f, ix + 4.5f, iy, 1f, color);
				PaneUi.line(c, ix - 4.5f, iy, ix - 2f, iy + 2.8f, 1f, color);
				PaneUi.line(c, ix - 2f, iy + 2.8f, ix + 2f, iy + 2.8f, 1f, color);
				PaneUi.line(c, ix + 2f, iy + 2.8f, ix + 4.5f, iy, 1f, color);
				PaneUi.disc(c, ix, iy, 1.2f + 0.7f * hv, color);
			}
			case OPEN -> {
				float out = 1.3f * hv;
				PaneUi.line(c, ix - 3f + out, iy + 3f - out, ix + 3f + out, iy - 3f - out, 1.2f, color);
				PaneUi.line(c, ix - 1f + out, iy - 3f - out, ix + 3f + out, iy - 3f - out, 1.2f, color);
				PaneUi.line(c, ix + 3f + out, iy - 3f - out, ix + 3f + out, iy + 1f - out, 1.2f, color);
			}
			case FOLDER -> {
				float tilt = 1.5f * hv;
				PaneUi.line(c, ix - 4f, iy - 3f, ix - 1.5f, iy - 3f, 1.1f, color);
				PaneUi.line(c, ix - 1.5f, iy - 3f, ix, iy - 1.5f, 1.1f, color);
				PaneUi.line(c, ix, iy - 1.5f, ix + 4f, iy - 1.5f, 1.1f, color);
				PaneUi.line(c, ix - 4f, iy - 3f, ix - 4f, iy + 3.5f, 1.1f, color);
				PaneUi.line(c, ix - 4f, iy + 3.5f, ix + 4f, iy + 3.5f, 1.1f, color);
				PaneUi.line(c, ix + 4f, iy - 1.5f, ix + 4f, iy + 3.5f, 1.1f, color);
				PaneUi.line(c, ix - 4f + tilt, iy + 0.5f, ix + 4f, iy + 0.5f, 0.9f, color);
			}
			case DELETE -> {
				// the lid lifts
				float lid = waiting ? 2f : 1.8f * hv;
				PaneUi.line(c, ix - 3.5f, iy - 2f - lid, ix + 3.5f, iy - 2f - lid * 1.4f, 1f, color);
				PaneUi.line(c, ix - 1.2f, iy - 3.5f - lid, ix + 1.2f, iy - 3.5f - lid * 1.2f, 1f, color);
				PaneUi.line(c, ix - 2.5f, iy - 1f, ix - 2f, iy + 4f, 1f, color);
				PaneUi.line(c, ix - 2f, iy + 4f, ix + 2f, iy + 4f, 1f, color);
				PaneUi.line(c, ix + 2f, iy + 4f, ix + 2.5f, iy - 1f, 1f, color);
			}
		}
	}
}
