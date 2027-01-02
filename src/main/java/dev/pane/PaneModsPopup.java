package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

/** The buttons other mods add to the title screen, in one popup. */
final class PaneModsPopup {
	private final PaneTitleScreen s;
	private final MinecraftClient client = MinecraftClient.getInstance();
	private boolean modsOpen;
	private List<PaneModButtons.Entry> modButtons = List.of();
	/** Collecting needs a frame to draw in, so it happens at the start of the next one. */
	private boolean modButtonsPending;
	private final PaneScroll modsScroll = new PaneScroll();

	PaneModsPopup(PaneTitleScreen screen) {
		this.s = screen;
	}

	void openModButtons() {
		modButtonsPending = true;
		modsOpen = true;
		s.accounts.closeMenu();
		modsScroll.reset();
	}

	void modsPopup(DrawContext c, TextRenderer tr) {
		float open = s.fadeTo("pane.mods.popup", modsOpen);
		if (open < 0.02f) {
			return;
		}
		float row = 26f;
		int count = modButtons.size();
		// with more than fits, the last row is cut in half to show that the list goes on
		float view = count > 6 ? 5.5f * row : Math.max(1, count) * row;
		float w = 220f;
		float h = 40f + view;
		float x = (s.vw - w) / 2f;
		float y = (s.vh - h) / 2f + (1f - open) * 14f;
		if (modsOpen) {
			s.hit(0, 0, s.vw, s.vh, () -> modsOpen = false);
			s.hit(x, y, w, h, () -> { });
		}
		s.inert = !modsOpen;
		PaneUi.alpha = open;
		PaneUi.rrect(c, 0, 0, s.vw, s.vh, 0f, 0x88000000);
		PaneUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		s.centered(c, tr, "Mod buttons", x + w / 2f, y + 12f, PaneUi.TEXT, 1.15f, true);
		s.iconButton(c, "pane.mods.close", x + w - 25f, y + 7f, 18f, () -> modsOpen = false, null,
			(d, midX, midY, col) -> {
				PaneUi.line(d, midX - 3f, midY - 3f, midX + 3f, midY + 3f, 1.4f, col);
				PaneUi.line(d, midX + 3f, midY - 3f, midX - 3f, midY + 3f, 1.4f, col);
			}, PaneUi.RED);
		float top = y + 32f;
		if (count == 0) {
			s.centered(c, tr, "No other mod added a button here", x + w / 2f, top + 7f, PaneUi.TEXT_DIM, 0.85f, false);
		}
		modsScroll.update(count * row, view, s.dt);
		s.beginList(c, x + 6f, top, w - 18f, view);
		for (int i = 0; i < count; i++) {
			float ry = top + i * row - modsScroll.pos + 1f;
			if (ry + row < top || ry > top + view) {
				continue;
			}
			PaneModButtons.Entry entry = modButtons.get(i);
			float bx = x + 12f;
			float bw = w - 30f;
			float hv = s.area("pane.mods." + i, bx, ry, bw, 23f, () -> {
				modsOpen = false;
				try {
					entry.action().run();
				} catch (Throwable t) {
					System.err.println("[Pane] Mod button failed: " + entry.label() + ": " + t);
					t.printStackTrace();
					s.say(entry.label() + " could not be opened");
				}
			}, null);
			float g = s.grow("pane.mods." + i, bx, ry, bw, 23f) * 0.6f;
			PaneUi.rrect(c, bx - g, ry - g, bw + 2 * g, 23f + 2 * g, 8f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.4f * hv));
			PaneUi.rrect(c, bx + 4f, ry + 2.5f, 18f, 18f, 5f, 0x30000000);
			PaneModButtons.icon(c, entry, bx + 5f, ry + 3.5f, 16f);
			PaneUi.text(c, tr, s.fit(tr, entry.label(), bw - 34f, 0.95f), bx + 28f, ry + 7.2f, PaneUi.TEXT,
				0.95f, false, false);
		}
		s.endList(c);
		s.scrollBar(c, modsScroll, x + w - 10f, top, view);
		PaneUi.alpha = 1f;
		s.inert = false;
	}

	/** Before anything of our own is drawn. */
	void collect(DrawContext c) {
		if (modButtonsPending) {
			modButtonsPending = false;
			modButtons = PaneModButtons.collect(client, c, s.accounts::open, s::say);
		}
	}

	boolean open() {
		return modsOpen;
	}

	void close() {
		modsOpen = false;
	}

	void wheel(double vertical) {
		modsScroll.wheel(vertical);
	}
}
