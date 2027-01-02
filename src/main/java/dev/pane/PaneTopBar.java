package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import dev.pane.PaneTitleScreen.Drag;

/** The bar at the top: tabs with their gliding line, and the buttons on the right. */
final class PaneTopBar {
	private final PaneTitleScreen s;
	private final MinecraftClient client = MinecraftClient.getInstance();
	private final float[] tabCenter = new float[PaneTitleScreen.TABS.length];
	private final float[] tabWidth = new float[PaneTitleScreen.TABS.length];
	private int navPressed;
	private float navDrag;
	private float ulX = Float.NaN;
	private float ulW = Float.NaN;

	PaneTopBar(PaneTitleScreen screen) {
		this.s = screen;
	}

	/** The bar of the in-game version: the name of the page you opened from the pause menu, and Done. */
	void gameBar(DrawContext c, TextRenderer tr) {
		float w = Math.min(s.vw - 20f, 520f);
		float x = (s.vw - w) / 2f;
		PaneUi.alpha = PaneAnim.openProgress(0f, 240f);
		PaneUi.glass(c, x, 8f, w, 30f, 10f);
		PaneLogo.drawP(c, x + 9f, 16f, 11.9f);
		PaneUi.text(c, tr, s.tab == PaneTitleScreen.TAB_MODS ? "Mods" : "Wardrobe", x + 30f, 18.5f, PaneUi.TEXT, 1.15f, true, false);
		s.popupButton(c, tr, "pane.game.done", "Done", x + w - 60f, 13f, 52f, true, s::close);
		PaneUi.alpha = 1f;
	}

	void topBar(DrawContext c, TextRenderer tr) {
		float p = PaneAnim.openProgress(0f, 380f);
		PaneUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, (1f - p) * -16f);

		int accent = PaneUi.accent();
		float bx = 10f;
		float by = 8f;
		float bw = s.vw - 20f;
		float bh = 30f;
		float cy = by + bh / 2f;
		PaneUi.glass(c, bx, by, bw, bh, 10f);

		float lx = bx + 8f;
		PaneLogo.drawP(c, lx, cy - 7f, 11.9f);
		float brandX = lx + 12.8f;
		float brandW = PaneUi.text(c, tr, "ane", brandX, cy - 6f, PaneUi.TEXT, 1.5f, true, false);
		float leftEnd = brandX + brandW + 14f;

		String name = s.fit(tr, s.username, 62f, 0.95f);
		float nameW = PaneUi.width(tr, name, 0.95f, false);
		float pillW = 5f + 14f + 5f + nameW + 6f + 8f + 7f;
		float iconsW = 3 * 18f + 2 * 3f;
		float winW = 3 * 18f + 2 * 3f;
		float rightW = iconsW + 8f + pillW + 8f + winW;
		float rx = bx + bw - 8f - rightW;

		float[] tw = new float[PaneTitleScreen.TABS.length];
		float sum = 0f;
		for (int i = 0; i < PaneTitleScreen.TABS.length; i++) {
			tw[i] = PaneUi.width(tr, PaneTitleScreen.TABS[i], 1f, false);
			sum += tw[i];
		}
		float avail = (rx - 8f) - leftEnd;
		float pad = Math.max(4f, Math.min(11f, (avail - sum) / (2f * PaneTitleScreen.TABS.length)));
		float total = sum + 2f * pad * PaneTitleScreen.TABS.length;
		float tabsX = Math.max(leftEnd, Math.min(s.vw / 2f - total / 2f, rx - 8f - total));
		float tx = tabsX;
		for (int i = 0; i < PaneTitleScreen.TABS.length; i++) {
			float cellW = tw[i] + 2f * pad;
			final int index = i;
			tabCenter[i] = tx + cellW / 2f;
			tabWidth[i] = tw[i];
			// pressing anywhere on an item grabs the underline
			float hv = s.area("pane.tab." + i, tx, by + 2f, cellW, bh - 4f, () -> {
				if (s.tab != index) {
					s.tab = index; // a click only selects; only the selected item can be picked up
					s.listScroll.reset();
					return;
				}
				s.drag = Drag.NAV;
				navPressed = index;
				navDrag = tabCenter[index];
				s.pressX = s.mx;
				s.dragMoved = false;
			}, null);
			float on = s.tab == i ? 1f : 0f;
			int col = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, Math.max(hv, on));
			PaneUi.text(c, tr, PaneTitleScreen.TABS[i], tx + pad, cy - 5f, col, 1f, false, false);
			tx += cellW;
		}
		float uw = tabWidth[s.tab];
		float ux = tabCenter[s.tab] - uw / 2f;
		if (s.drag == Drag.NAV && s.dragMoved) {
			// while held, the line sits under the cursor and takes on the width of the items it passes
			int i = 0;
			while (i < PaneTitleScreen.TABS.length - 2 && navDrag > tabCenter[i + 1]) {
				i++;
			}
			float f = PaneAnim.clamp01((navDrag - tabCenter[i]) / Math.max(1f, tabCenter[i + 1] - tabCenter[i]));
			uw = tabWidth[i] + (tabWidth[i + 1] - tabWidth[i]) * f;
			ux = navDrag - uw / 2f;
			ulX = s.ease(ulX, ux, 30f);
			ulW = s.ease(ulW, uw, 30f);
		} else {
			ulX = s.ease(ulX, ux, 12f);
			ulW = s.ease(ulW, uw, 12f);
		}
		float held = s.fadeTo("pane.navheld", s.drag == Drag.NAV);
		float uy = by + bh - 6f;
		c.fillGradient(Math.round(ulX), Math.round(uy) - 9, Math.round(ulX + ulW), Math.round(uy),
			PaneUi.a(accent & 0xFFFFFF), PaneUi.a((0x38 << 24) | (accent & 0xFFFFFF)));
		PaneUi.rrect(c, ulX - 4f - held, uy - 2f - held, ulW + 8f + 2f * held, 6f + 2f * held, 3f + held,
			PaneUi.fade(accent, 0.22f + 0.2f * held));
		PaneUi.rrect(c, ulX, uy, ulW, 2f, 1f, accent);

		float ix0 = rx;
		float iy = cy - 9f;
		int unread = PaneNotify.unread();
		s.iconButton(c, "pane.bell", ix0, iy, 18f, () -> {
			s.news.toggle();
			s.accounts.closeMenu();
		}, null, PaneUi::iconBell, PaneUi.TEXT);
		if (unread > 0) {
			PaneUi.disc(c, ix0 + 13.5f, iy + 4.5f, 3.6f, PaneUi.RED);
			s.centered(c, tr, unread > 9 ? "+" : Integer.toString(unread), ix0 + 13.5f, iy + 2f, 0xFFFFFFFF, 0.55f, true);
		}
		s.news.anchor(ix0 + 18f);
		s.iconButton(c, "pane.mods", ix0 + 21f, iy, 18f, () -> {
			s.modsPopup.openModButtons();
		}, null, (d, midX, midY, col) -> {
			float size = 4.6f * PaneUi.iconScale;
			for (int gx = -1; gx <= 0; gx++) {
				for (int gy = -1; gy <= 0; gy++) {
					PaneUi.rrect(d, midX + gx * (size + 1.4f) + 0.7f, midY + gy * (size + 1.4f) + 0.7f, size, size, 1.3f, col);
				}
			}
		}, PaneUi.TEXT);
		s.iconButton(c, "pane.settings", ix0 + 42f, iy, 18f, s::openOptions, s::openPaneSettings, PaneUi::iconGear, PaneUi.TEXT);

		float pxl = ix0 + iconsW + 8f;
		float pill = s.area("pane.profile", pxl, cy - 10f, pillW, 20f, s.accounts::toggleMenu, null);
		s.accounts.anchor(pxl + pillW);
		PaneUi.glass(c, pxl, cy - 10f, pillW, 20f, 8f, PaneUi.fade(0x2AFFFFFF, 0.6f + 0.4f * pill), 0x26FFFFFF);
		s.head(c, s.skin, pxl + 5f, cy - 7f, 14f);
		PaneUi.text(c, tr, name, pxl + 5f + 14f + 5f, cy - 4.3f, PaneUi.TEXT, 0.95f, false, false);
		// arrow: points down when closed and turns upside down as the menu opens
		double turn = s.fadeTo("pane.arrow", s.accounts.menuOpen()) * Math.PI;
		float ax = pxl + pillW - 9.5f;
		float cos = (float) Math.cos(turn);
		float sin = (float) Math.sin(turn);
		int arrow = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, s.accounts.menuOpen() ? 1f : pill);
		PaneUi.line(c, ax - 2.8f * cos + 1.4f * sin, cy - 2.8f * sin - 1.4f * cos, ax - 1.4f * sin, cy + 1.4f * cos, 1.2f, arrow);
		PaneUi.line(c, ax - 1.4f * sin, cy + 1.4f * cos, ax + 2.8f * cos + 1.4f * sin, cy + 2.8f * sin - 1.4f * cos, 1.2f, arrow);

		float wx = pxl + pillW + 8f;
		s.iconButton(c, "pane.full", wx, iy, 18f, this::toggleFullscreen, null, (d, midX, midY, col) -> {
			// corners point outwards to go fullscreen, inwards to leave it
			boolean full = client.getWindow().isFullscreen();
			float grow = PaneUi.iconScale;
			float corner = (full ? 2f : 5f) * grow;
			float arm = (full ? 3f : -3f) * grow;
			for (int sx = -1; sx <= 1; sx += 2) {
				for (int sy = -1; sy <= 1; sy += 2) {
					float ex = midX + sx * corner;
					float ey = midY + sy * corner;
					s.roundCorner(d, ex, ey, sx * arm, sy * arm, 2.4f * grow, 1.4f * grow, col);
				}
			}
		}, PaneUi.TEXT);
		s.iconButton(c, "pane.restart", wx + 21f, iy, 18f, PaneRestart::restart, null, PaneUi::iconRestart, PaneUi.TEXT);
		s.iconButton(c, "pane.quit", wx + 42f, iy, 18f, () -> client.scheduleStop(), null, PaneUi::iconPower, PaneUi.RED);

		PaneRender.drawSweep(c, (int) (bx + 14f), (int) (by + bh), (int) (bw - 28f), 1,
			PaneUi.a(PaneUi.fade(accent, 0.35f)), PaneUi.a(PaneUi.fade(0xFFFFFFFF, 0.55f)), 5200L, 120);

		c.getMatrices().popMatrix();
	}

	void toggleFullscreen() {
		MinecraftClient mc = client;
		mc.getWindow().toggleFullscreen();
		mc.options.getFullscreen().setValue(mc.getWindow().isFullscreen());
	}

	/** The mouse moved while the line under the tabs is held. */
	void drag(float x) {
		navDrag = Math.max(tabCenter[0], Math.min(tabCenter[PaneTitleScreen.TABS.length - 1], x));
		if (s.dragMoved) {
			s.tab = nearestTab(navDrag);
		}
	}

	void release() {
		s.tab = s.dragMoved ? nearestTab(navDrag) : navPressed;
	}

	private int nearestTab(float x) {
		int best = 0;
		for (int i = 1; i < PaneTitleScreen.TABS.length; i++) {
			if (Math.abs(tabCenter[i] - x) < Math.abs(tabCenter[best] - x)) {
				best = i;
			}
		}
		return best;
	}
}
