package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Screenshots tab: the grid, the per-row picker and the right-click menu. */
final class PaneShotsTab {
	private final PaneTitleScreen s;
	private final MinecraftClient client = MinecraftClient.getInstance();
	private List<File> shots = List.of();
	private File shotMenu;
	private float shotMenuX;
	private float shotMenuY;
	private long shotMenuAt;
	/** Kept while the menu fades out. */
	private File shotMenuShown;
	private File shotArmed;
	private long shotArmedUntil;
	private File shotGhost;
	private float[] shotGhostAt;
	private long shotGhostSince;
	// the cards glide to their new place when the number per row changes
	private final Map<File, float[]> shotCards = new HashMap<>();
	private long shotColumnsAt;
	private float[] columnsArea;

	PaneShotsTab(PaneTitleScreen screen) {
		this.s = screen;
	}

	void setColumns(int cols) {
		PaneConfig cfg = PaneConfig.get();
		int next = Math.max(3, Math.min(6, cols));
		if (next == cfg.shotColumns) {
			return;
		}
		cfg.shotColumns = next;
		PaneConfig.save();
		s.listScroll.reset();
		shotColumnsAt = System.currentTimeMillis();
		// a little higher for every step, so you can hear which way you went
		s.click(0.85f + (next - 3) * 0.18f);
	}

	/**
	 * 3 4 5 6 per row: a pill that springs to the pick and stretches while it travels, a tiny picture of the
	 * grid under each number, a ripple on the new pick and a click that rises with the number. Scrolling over
	 * it steps through.
	 */
	void columnsControl(DrawContext c, TextRenderer tr, float x, float y, int cols) {
		float cell = 26f;
		float h = 22f;
		columnsArea = new float[] {x, y, cell * 4 + 4f, h};
		int accent = PaneUi.accent();
		PaneUi.rrect(c, x, y, cell * 4 + 4f, h, 8f, PaneUi.FIELD);
		PaneUi.rrectBorder(c, x, y, cell * 4 + 4f, h, 8f, 1f, 0x1CFFFFFF);
		float index = cols - 3;
		float pos = PaneAnim.spring("shots.pill", index);
		float stretch = Math.min(8f, Math.abs(index - pos) * 9f);
		float px = x + 2f + pos * cell - stretch / 2f;
		PaneUi.rrect(c, px - 1f, y + 1f, cell + stretch + 2f, h - 2f, 7f, PaneUi.fade(accent, 0.22f));
		PaneUi.rrect(c, px, y + 2f, cell + stretch, h - 4f, 6f, PaneUi.fade(accent, 0.75f));
		float ripple = (System.currentTimeMillis() - shotColumnsAt) / 420f;
		if (ripple < 1f && PaneAnim.enabled()) {
			float grow = PaneAnim.easeOut(ripple) * 6f;
			PaneUi.rrectBorder(c, x + 2f + index * cell - grow, y + 2f - grow, cell + 2 * grow, h - 4f + 2 * grow,
				6f + grow, 1.5f, PaneUi.fade(accent, 1f - ripple));
		}
		for (int i = 0; i < 4; i++) {
			final int count = i + 3;
			float cx = x + 2f + i * cell;
			float hv = s.area("pane.shots.cols" + i, cx, y + 2f, cell, h - 4f, () -> {
				s.ownSound = true;
				setColumns(count);
			}, null);
			float squeeze = s.over(cx, y + 2f, cell, h - 4f) && s.mouseDown ? 0.8f : 0f;
			boolean active = count == cols;
			int col = active ? PaneUi.TEXT : PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, hv);
			s.centered(c, tr, Integer.toString(count), cx + cell / 2f, y + 3.5f + squeeze - 0.8f * hv, col, 0.9f, true);
			float bar = 16f;
			float dot = (bar - (count - 1)) / count;
			for (int d = 0; d < count; d++) {
				PaneUi.rrect(c, cx + (cell - bar) / 2f + d * (dot + 1f), y + 15f + squeeze, dot, 2.5f, 0.8f,
					PaneUi.fade(col, active ? 0.95f : 0.45f + 0.4f * hv));
			}
		}
	}

	void shotsPanel(DrawContext c, TextRenderer tr) {
		float[] r = s.panel(c, tr, "Screenshots (" + shots.size() + ")");
		PaneConfig cfg = PaneConfig.get();
		int cols = Math.max(3, Math.min(6, cfg.shotColumns));
		s.folderButton(c, "pane.shots.folder", r[0] + r[2] - 28f, r[1] + 7f, PaneShots.folder());
		columnsControl(c, tr, r[0] + r[2] - 34f - 108f, r[1] + 6f, cols);
		float top = r[1] + 34f;
		float view = r[3] - 40f;
		s.beginContent(c, r[0] + 1f, top - 2f, r[2] - 2f, r[3] - 35f);
		if (shots.isEmpty()) {
			s.centered(c, tr, "Press F2 in a world to take your first screenshot", r[0] + r[2] / 2f, r[1] + r[3] / 2f,
				PaneUi.TEXT_DIM, 0.9f, false);
		} else {
			float cellW = (r[2] - 26f - (cols - 1) * 6f) / cols;
			float cellH = cellW * 9f / 16f;
			int rows = (shots.size() + cols - 1) / cols;
			s.listScroll.update(rows * (cellH + 6f), view, s.dt);
			s.beginList(c, r[0] + 8f, top, r[2] - 20f, view);
			for (int i = 0; i < shots.size(); i++) {
				File file = shots.get(i);
				float tx = r[0] + 10f + (i % cols) * (cellW + 6f);
				float ty = 1f + (i / cols) * (cellH + 6f);
				float[] card = shotCards.computeIfAbsent(file, f -> new float[] {tx, ty, cellW});
				card[0] = s.ease(card[0], tx, 14f);
				card[1] = s.ease(card[1], ty, 14f);
				card[2] = s.ease(card[2], cellW, 14f);
				float x = card[0];
				float y = top + card[1] - s.listScroll.pos;
				float w = card[2];
				float h = w * 9f / 16f;
				if (y + h < top || y > top + view) {
					continue;
				}
				float hv = s.area("pane.shot." + i, x, y, w, h,
					() -> openViewer(file), () -> openShotMenu(file));
				boolean armed = shotArmed(file);
				float shake = armed ? shotShake() : 0f;
				c.getMatrices().pushMatrix();
				c.getMatrices().translate(shake, 0f);
				PaneShots.draw(c, file, x, y, w, h, cellW, cellH, 6f);
				if (hv > 0.02f || armed) {
					PaneUi.rrect(c, x, y, w, h, 6f, PaneUi.fade(0x66000000, armed ? 1f : hv));
					if (!armed) {
						s.centered(c, tr, "View", x + w / 2f, y + h / 2f - 4.5f, PaneUi.fade(PaneUi.TEXT, hv), 1f, true);
					}
					if (armed || s.over(x, y, w, h) && s.clip != null && s.over(s.clip[0], s.clip[1], s.clip[2], s.clip[3])) {
						// the same pencil and bin as on a skin card
						s.cardButton(c, "pane.shot.qedit" + i, x + w - 31f, y + 3f, false, () -> editShot(file));
						s.cardButton(c, "pane.shot.qdel" + i, x + w - 16f, y + 3f, true, () -> deleteShot(file));
					}
					if (armed) {
						float pill = Math.min(w - 8f, 56f);
						PaneUi.rrect(c, x + (w - pill) / 2f, y + h / 2f - 6f, pill, 12f, 5f, 0xE69E332E);
						s.centered(c, tr, "Click again", x + w / 2f, y + h / 2f - 3f, 0xFFFFFFFF, 0.65f, true);
						PaneUi.rrect(c, x + (w - pill) / 2f + 2f, y + h / 2f + 8f, (pill - 4f) * shotArmedLeft(), 1.5f,
							0.75f, PaneUi.RED);
					}
				}
				PaneUi.rrectBorder(c, x, y, w, h, 6f, Math.max(1f, PaneUi.px * 0.8f),
					armed ? PaneUi.RED : PaneUi.fade(0xFFFFFFFF, 0.12f + 0.75f * hv));
				c.getMatrices().popMatrix();
			}
			deletedShot(c);
			s.endList(c);
			s.scrollBar(c, s.listScroll, r[0] + r[2] - 9f, top, view);
		}
		s.endContent(c);
		PaneUi.alpha = 1f;
	}

	void openViewer(File file) {
		client.setScreen(new PaneViewerScreen(s, file).from(shotRect(file)));
	}

	/** Where the thumbnail of a screenshot is on screen, {x, y, w, h} in GUI pixels; null when it is not. */
	float[] shotRect(File file) {
		float[] card = shotCards.get(file);
		if (card == null || s.tab != PaneTitleScreen.TAB_SHOTS) {
			return null;
		}
		float top = 80f;
		float view = s.vh - 96f;
		float y = top + card[1] - s.listScroll.pos;
		float h = card[2] * 9f / 16f;
		if (y + h < top || y > top + view) {
			return null;
		}
		return new float[] {card[0] * s.k, y * s.k, card[2] * s.k, h * s.k};
	}

	void openShotMenu(File file) {
		shotMenu = file;
		shotMenuX = s.mx;
		shotMenuY = s.my;
		shotMenuAt = System.currentTimeMillis();
		shotArmed = null;
	}

	private boolean shotArmed(File file) {
		return file.equals(shotArmed) && System.currentTimeMillis() < shotArmedUntil;
	}

	private float shotArmedLeft() {
		return PaneAnim.clamp01((shotArmedUntil - System.currentTimeMillis()) / 3000f);
	}

	private float shotShake() {
		float t = PaneMenu.since(shotArmedUntil - 3000L, 380f);
		return (float) Math.sin(t * Math.PI * 7) * 2.5f * (1f - t);
	}

	/** Two clicks, like deleting a skin; true when the file is gone. */
	private boolean deleteShot(File file) {
		if (!shotArmed(file)) {
			shotArmed = file;
			shotArmedUntil = System.currentTimeMillis() + 3000L;
			return false;
		}
		shotArmed = null;
		float[] card = shotCards.get(file);
		if (!file.delete()) {
			s.say("Could not delete this file");
			return false;
		}
		if (card != null) {
			shotGhost = file;
			shotGhostAt = card.clone();
			shotGhostSince = System.currentTimeMillis();
		}
		shots = PaneShots.list();
		shotCards.keySet().retainAll(shots);
		s.say("Screenshot deleted");
		return true;
	}

	/** The deleted screenshot spins, shrinks away and bursts into red dots. */
	void deletedShot(DrawContext c) {
		if (shotGhost == null) {
			return;
		}
		float t = PaneMenu.since(shotGhostSince, 450f);
		if (t >= 1f) {
			shotGhost = null;
			return;
		}
		float w = shotGhostAt[2];
		float h = w * 9f / 16f;
		float cx = shotGhostAt[0] + w / 2f;
		float cy = 80f + shotGhostAt[1] - s.listScroll.pos + h / 2f;
		float size = 1f - t * t;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx, cy);
		c.getMatrices().rotate(t * t * 0.5f);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-cx, -cy);
		PaneShots.drawLast(c, shotGhost, cx - w / 2f, cy - h / 2f, w, h);
		PaneUi.rrect(c, cx - w / 2f, cy - h / 2f, w, h, 6f, PaneUi.fade(0x80CF4E45, 1f - t));
		c.getMatrices().popMatrix();
		float out = PaneAnim.easeOut(t);
		for (int i = 0; i < 10; i++) {
			double angle = i * Math.PI / 5;
			PaneUi.disc(c, cx + (float) Math.cos(angle) * w * 0.55f * out, cy + (float) Math.sin(angle) * h * 0.7f * out,
				2.5f * (1f - t), PaneUi.fade(PaneUi.RED, 1f - t));
		}
	}

	void editShot(File file) {
		try {
			client.setScreen(new PaneEditorScreen(new PaneViewerScreen(s, file), file,
				PaneImages.copy(PaneImages.read(file))).from(shotRect(file)).home(s));
		} catch (Exception e) {
			s.say("This picture could not be opened");
		}
	}

	void shotContextMenu(DrawContext c, TextRenderer tr) {
		if (shotMenu != null && s.tab != PaneTitleScreen.TAB_SHOTS) {
			shotMenu = null;
		}
		float open = PaneAnim.approach("pane.shot.ctx", shotMenu != null ? 1f : 0f, 18f);
		if (shotMenu != null) {
			shotMenuShown = shotMenu;
		}
		if (open < 0.02f || shotMenuShown == null) {
			return;
		}
		File file = shotMenuShown;
		boolean live = shotMenu != null;
		float w = 118f;
		float h = 5 * 20f + 8f;
		float x = Math.max(4f, Math.min(shotMenuX, s.vw - w - 4f));
		float y = Math.max(4f, Math.min(shotMenuY, s.vh - h - 4f));
		if (live) {
			s.block(0, 0, s.vw, s.vh, () -> shotMenu = null);
			s.block(x, y, w, h, () -> { });
		}
		s.inert = !live;
		PaneMenu.begin(c, shotMenuX, shotMenuY, x, y, w, h, shotMenuAt, live, open);
		PaneMenu.item(s, c, tr, shotMenuAt, live, open, 0, PaneMenu.Icon.VIEW, "pane.shot.m.view", "View", x, y + 4f, w,
			-1f, 0f, () -> {
				shotMenu = null;
				openViewer(file);
			});
		PaneMenu.item(s, c, tr, shotMenuAt, live, open, 1, PaneMenu.Icon.EDIT, "pane.shot.m.edit", "Edit", x, y + 24f, w,
			-1f, 0f, () -> {
				shotMenu = null;
				editShot(file);
			});
		PaneMenu.item(s, c, tr, shotMenuAt, live, open, 2, PaneMenu.Icon.OPEN, "pane.shot.m.open", "Open file", x, y + 44f,
			w, -1f, 0f, () -> {
				shotMenu = null;
				Util.getOperatingSystem().open(file);
			});
		PaneMenu.item(s, c, tr, shotMenuAt, live, open, 3, PaneMenu.Icon.FOLDER, "pane.shot.m.folder", "Show in folder", x,
			y + 64f, w, -1f, 0f, () -> {
				shotMenu = null;
				Util.getOperatingSystem().open(PaneShots.folder());
			});
		boolean waiting = shotArmed(file);
		PaneMenu.item(s, c, tr, shotMenuAt, live, open, 4, PaneMenu.Icon.DELETE, "pane.shot.m.del",
			waiting ? "Click again" : "Delete", x, y + 84f, w, waiting ? shotArmedLeft() : -1f, shotShake(), () -> {
				if (deleteShot(file)) {
					shotMenu = null;
				}
			});
		PaneMenu.end(c);
		s.inert = false;
	}

	/** Reads the folder again. */
	List<File> refresh() {
		shots = PaneShots.list();
		shotCards.keySet().retainAll(shots);
		return shots;
	}

	boolean menuOpen() {
		return shotMenu != null;
	}

	void closeMenu() {
		shotMenu = null;
	}

	/** Scrolling over the per-row picker steps through it; false when the mouse is somewhere else. */
	boolean wheel(double vertical) {
		if (columnsArea == null || !s.over(columnsArea[0], columnsArea[1], columnsArea[2], columnsArea[3])) {
			return false;
		}
		setColumns(PaneConfig.get().shotColumns - (int) Math.signum(vertical));
		return true;
	}
}
