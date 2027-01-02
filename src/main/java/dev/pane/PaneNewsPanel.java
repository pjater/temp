package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

/** The News tab and the notifications popup under the bell. */
final class PaneNewsPanel {
	private final PaneTitleScreen s;
	private boolean notesOpen;
	/** Unread at the moment the list was opened, so they stay marked while it is open. */
	private int notesFresh;
	private final PaneScroll notesScroll = new PaneScroll();
	private float bellRight;

	PaneNewsPanel(PaneTitleScreen screen) {
		this.s = screen;
	}

	void newsPanel(DrawContext c, TextRenderer tr) {
		float[] r = s.panel(c, tr, "News");
		float top = r[1] + 32f;
		float view = r[3] - 38f;
		float content = 0f;
		for (PaneNews.Item item : PaneNews.ITEMS) {
			content += 30f + item.lines().size() * 12f;
		}
		s.listScroll.update(content, view, s.dt);
		s.beginContent(c, r[0] + 1f, top, r[2] - 2f, view);
		s.beginList(c, r[0] + 8f, top, r[2] - 20f, view);
		float y = top - s.listScroll.pos;
		for (PaneNews.Item item : PaneNews.ITEMS) {
			float h = 24f + item.lines().size() * 12f;
			float x = r[0] + 10f;
			float w = r[2] - 26f;
			PaneUi.rrect(c, x, y, w, h, 8f, PaneUi.FIELD);
			PaneUi.text(c, tr, item.title(), x + 9f, y + 7f, PaneUi.TEXT, 1f, true, false);
			float vw2 = PaneUi.width(tr, item.version(), 0.75f, false);
			PaneUi.text(c, tr, item.version(), x + w - 9f - vw2, y + 8f,
				PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.4f), 0.75f, false, false);
			float ly = y + 21f;
			for (String line : item.lines()) {
				PaneUi.text(c, tr, s.fit(tr, line, w - 18f, 0.85f), x + 9f, ly, PaneUi.TEXT_DIM, 0.85f, false, false);
				ly += 12f;
			}
			y += h + 6f;
		}
		s.endList(c);
		s.scrollBar(c, s.listScroll, r[0] + r[2] - 9f, top, view);
		s.endContent(c);
		PaneUi.alpha = 1f;
	}

	void notesPopup(DrawContext c, TextRenderer tr) {
		float open = s.fadeTo("pane.notes", notesOpen);
		if (open < 0.02f) {
			return;
		}
		List<PaneNotify.Note> notes = PaneNotify.list();
		float row = 30f;
		float view = Math.max(1, Math.min(5, notes.size())) * row;
		float w = 196f;
		float h = 30f + view;
		float x = Math.max(10f, bellRight + 40f - w);
		float y = 42f - (1f - open) * 10f;
		if (notesOpen) {
			s.hit(0, 0, s.vw, s.vh, () -> notesOpen = false);
			s.hit(x, y, w, h, () -> { });
		}
		s.inert = !notesOpen;
		PaneUi.alpha = open;
		PaneUi.glass(c, x, y, w, h, 10f, 0xF8151821, 0x30FFFFFF);
		PaneUi.text(c, tr, "Notifications", x + 11f, y + 10f, PaneUi.TEXT, 0.95f, true, false);
		if (!notes.isEmpty()) {
			float hv = s.area("pane.notes.clear", x + w - 52f, y + 5f, 45f, 16f, PaneNotify::clear, null);
			PaneUi.rrect(c, x + w - 52f, y + 5f, 45f, 16f, 6f, PaneUi.fade(0x30FFFFFF, hv));
			s.centered(c, tr, "Clear all", x + w - 29.5f, y + 9.5f, PaneUi.TEXT_DIM, 0.75f, false);
		}
		float top = y + 25f;
		if (notes.isEmpty()) {
			s.centered(c, tr, "Nothing new", x + w / 2f, top + 11f, PaneUi.TEXT_DIM, 0.85f, false);
		} else {
			notesScroll.update(notes.size() * row, view, s.dt);
			s.beginList(c, x + 4f, top, w - 8f, view);
			for (int i = 0; i < notes.size(); i++) {
				PaneNotify.Note note = notes.get(i);
				float ry = top + i * row - notesScroll.pos;
				float hv = s.area("pane.note." + i, x + 6f, ry + 1f, w - 16f, row - 2f, () -> {
					notesOpen = false;
					s.tab = note.tab;
					s.listScroll.reset();
				}, null);
				PaneUi.rrect(c, x + 6f, ry + 1f, w - 16f, row - 2f, 7f, PaneUi.fade(0x30FFFFFF, 0.3f + 0.7f * hv));
				if (i < notesFresh) {
					PaneUi.disc(c, x + 13f, ry + row / 2f, 2.2f, PaneUi.accent());
				}
				PaneUi.text(c, tr, s.fit(tr, note.title, w - 40f, 0.85f), x + 20f, ry + 6f, PaneUi.TEXT, 0.85f, false, false);
				PaneUi.text(c, tr, s.fit(tr, note.text, w - 40f, 0.72f), x + 20f, ry + 18f, PaneUi.TEXT_DIM, 0.72f, false, false);
			}
			s.endList(c);
			s.scrollBar(c, notesScroll, x + w - 8f, top, view);
		}
		PaneUi.alpha = 1f;
		s.inert = false;
	}

	boolean open() {
		return notesOpen;
	}

	void close() {
		notesOpen = false;
	}

	/** The bell in the top bar. */
	void toggle() {
		notesOpen = !notesOpen;
		if (notesOpen) {
			notesFresh = PaneNotify.unread();
			notesScroll.reset();
			PaneNotify.markRead();
		}
	}

	void anchor(float right) {
		bellRight = right;
	}

	void wheel(double vertical) {
		notesScroll.wheel(vertical);
	}
}
