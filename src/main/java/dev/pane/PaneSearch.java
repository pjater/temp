package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

/** A small search field. Only one field has the keyboard at a time. */
final class PaneSearch {
	private static PaneSearch focused;
	private final String id;
	String query = "";

	PaneSearch(String id) {
		this.id = id;
	}

	static void blur() {
		focused = null;
	}

	void focus() {
		focused = this;
	}

	void clear() {
		query = "";
		if (focused == this) {
			focused = null;
		}
	}

	boolean active() {
		return focused == this;
	}

	/** True when every word of the query is somewhere in the given text. */
	boolean matches(String text) {
		String all = text.toLowerCase();
		for (String word : query.toLowerCase().trim().split(" ")) {
			if (!all.contains(word)) {
				return false;
			}
		}
		return true;
	}

	/** Draws the field, 16 high; hover is 0..1. The caller registers the click and calls focus(). */
	void draw(DrawContext c, TextRenderer tr, float x, float y, float w, float hover) {
		float f = PaneAnim.approach(("search." + id).intern(), active() ? 1f : 0f, 16f);
		PaneUi.rrect(c, x, y, w, 16f, 8f, PaneUi.fade(0x30FFFFFF, 0.45f + 0.35f * hover + 0.2f * f));
		if (f > 0.01f) {
			PaneUi.rrectBorder(c, x, y, w, 16f, 8f, PaneUi.px, PaneUi.fade(PaneUi.accent(), f));
		}
		PaneUi.vector(c, "search", x + 9f, y + 8f, 9f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, f));
		String shown = query;
		while (shown.length() > 1 && PaneUi.width(tr, shown, 0.8f, false) > w - 30f) {
			shown = shown.substring(1);
		}
		if (query.isEmpty() && !active()) {
			PaneUi.text(c, tr, "Search", x + 17f, y + 4.5f, PaneUi.TEXT_FAINT, 0.8f, false, false);
		} else {
			float tw = PaneUi.text(c, tr, shown, x + 17f, y + 4.5f, PaneUi.TEXT, 0.8f, false, false);
			if (active() && System.currentTimeMillis() % 1000L < 550L) {
				PaneUi.rrect(c, x + 18f + tw, y + 4f, 0.8f, 8f, 0f, PaneUi.TEXT);
			}
		}
	}

	boolean charTyped(CharInput input) {
		if (!active() || !input.isValidChar()) {
			return false;
		}
		if (query.length() < 40) {
			query += input.asString();
		}
		return true;
	}

	/** While focused the field takes every key, so typing never triggers a shortcut. */
	boolean keyPressed(KeyInput input) {
		if (!active()) {
			return false;
		}
		if (input.isEscape()) {
			clear();
		} else if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
			focused = null;
		} else if (input.key() == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
			query = input.hasCtrl() ? "" : query.substring(0, query.length() - 1);
		} else if (input.hasCtrl() && input.key() == GLFW.GLFW_KEY_V) {
			query += MinecraftClient.getInstance().keyboard.getClipboard().replace('\n', ' ');
		}
		return true;
	}
}
