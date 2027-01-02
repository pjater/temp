package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.List;
import java.util.function.Supplier;

/** The account dropdown under your name and the "Add account" popup. */
final class PaneAccountMenu {
	private final PaneTitleScreen s;
	private final MinecraftClient client = MinecraftClient.getInstance();
	private boolean menuOpen;
	private int menuScroll;
	private float pillRight;
	private boolean popup;
	private boolean busy;
	private String code;
	private long copiedAt;
	private String website;
	private String status = "";
	/** Raised on cancel, so an old sign-in thread stops and can no longer change this screen. */
	private int attempt;

	PaneAccountMenu(PaneTitleScreen screen) {
		this.s = screen;
	}

	void toggleMenu() {
		menuOpen = !menuOpen;
		menuScroll = 0;
		s.news.close();
	}

	void accountMenu(DrawContext c, TextRenderer tr) {
		float open = s.fadeTo("pane.menu", menuOpen);
		if (open < 0.02f) {
			return;
		}
		List<PaneAccounts.Account> saved = PaneAccounts.data().accounts;
		int visible = Math.min(5, saved.size());
		menuScroll = Math.max(0, Math.min(menuScroll, saved.size() - visible));
		float w = 158f;
		float h = 8f + 22f * (visible + 1) + 26f;
		float x = Math.max(10f, pillRight - w);
		float y = 42f - (1f - open) * 10f;
		if (menuOpen) {
			// click outside closes it
			s.hit(0, 0, s.vw, s.vh, () -> menuOpen = false);
			s.hit(x, y, w, h, () -> { });
		}
		// while closing it is only a picture: nothing in it reacts any more
		s.inert = !menuOpen;
		PaneUi.alpha = open;
		PaneUi.glass(c, x, y, w, h, 10f, 0xF5151821, 0x30FFFFFF);

		float ry = y + 4f;
		accountRow(c, tr, "pane.acc.launch", PaneAccounts.launchName(), PaneFace.skin(PaneAccounts.launchUuid()), x + 4f, ry, w - 8f, () -> {
			PaneAccounts.useLaunchAccount();
			menuOpen = false;
			s.say("Now playing as " + PaneAccounts.launchName());
			s.reload();
		}, null);
		ry += 22f;
		for (int i = menuScroll; i < menuScroll + visible; i++) {
			PaneAccounts.Account account = saved.get(i);
			accountRow(c, tr, "pane.acc." + account.uuid, account.name, PaneFace.skin(account.uuid), x + 4f, ry, w - 8f, () -> {
				if (!busy) {
					busy = true;
					menuOpen = false;
					s.say("Signing in as " + account.name + "...");
					PaneAccounts.switchTo(account, listener(++attempt));
				}
			}, () -> PaneAccounts.remove(account));
			ry += 22f;
		}

		PaneUi.rrect(c, x + 8f, ry + 2f, w - 16f, 1f / PaneUi.px, 0f, 0x22FFFFFF);
		float hv = s.area("pane.acc.add", x + 4f, ry + 5f, w - 8f, 20f, this::addAccount, null);
		PaneUi.rrect(c, x + 4f, ry + 5f, w - 8f, 20f, 7f, PaneUi.fade(PaneUi.accent(), 0.18f + 0.30f * hv));
		float tw = PaneUi.width(tr, "Add account", 0.9f, false);
		float left = x + (w - tw - 11f) / 2f;
		PaneUi.iconPlus(c, left + 3.5f, ry + 15f, 7f, PaneUi.TEXT);
		PaneUi.text(c, tr, "Add account", left + 11f, ry + 11f, PaneUi.TEXT, 0.9f, false, false);
		PaneUi.alpha = 1f;
		s.inert = false;
	}

	void accountRow(DrawContext c, TextRenderer tr, String id, String name, Supplier<SkinTextures> face,
			float x, float y, float w, Runnable pick, Runnable remove) {
		float hv = s.area(id, x, y, w, 21f, pick, null);
		PaneUi.pushHover(c, id, s.hovering(x, y, w, 21f), x, y, w, 21f);
		PaneUi.rrect(c, x, y, w, 21f, 7f, PaneUi.fade(0x26FFFFFF, hv));
		// the face of the signed-in account is already loaded for the top bar
		Identifier picked = PaneWardrobe.worn(name);
		if (picked != null) {
			PaneFace.draw(c, picked, x + 5f, y + 3.5f, 14f, 4f);
		} else {
			s.head(c, name.equals(s.username) && s.skin != null ? s.skin : face, x + 5f, y + 3.5f, 14f);
		}
		PaneUi.text(c, tr, s.fit(tr, name, w - 42f, 0.95f), x + 23f, y + 6.2f, PaneUi.TEXT, 0.95f, false, false);
		if (name.equals(s.username)) {
			int tick = PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.35f);
			PaneUi.line(c, x + w - 13f, y + 10.5f, x + w - 10.8f, y + 12.8f, 1.2f, tick);
			PaneUi.line(c, x + w - 10.8f, y + 12.8f, x + w - 6.5f, y + 8.2f, 1.2f, tick);
		} else if (remove != null && s.over(x, y, w, 21f)) {
			float rh = s.area(id + ".x", x + w - 17f, y + 3f, 15f, 15f, remove, null);
			PaneUi.text(c, tr, "x", x + w - 12f, y + 5.8f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.RED, rh), 1f, false, false);
		}
		PaneUi.popHover(c);
	}

	void addAccount() {
		menuOpen = false;
		popup = true;
		busy = true;
		code = null;
		status = "";
		int mine = ++attempt;
		PaneAccounts.addAccount((user, url) -> client.execute(() -> {
			if (mine == attempt) {
				code = user;
				website = url;
			}
		}), () -> mine != attempt, listener(mine));
	}

	private java.util.function.BiConsumer<String, Boolean> listener(int mine) {
		return (message, done) -> client.execute(() -> {
			if (mine != attempt) {
				return;
			}
			s.say(message);
			if (done) {
				busy = false;
				if (!message.startsWith("Now playing")) {
					code = null;
				} else {
					popup = false;
					if (client.currentScreen == s) {
						s.reload();
					}
				}
			}
		});
	}

	void closePopup() {
		attempt++;
		popup = false;
		busy = false;
	}

	void accountPopup(DrawContext c, TextRenderer tr) {
		float open = s.fadeTo("pane.popup", popup);
		if (open < 0.02f) {
			return;
		}
		if (popup) {
			s.hit(0, 0, s.vw, s.vh, () -> { });
		}
		s.inert = !popup;
		PaneUi.alpha = open;
		PaneUi.rrect(c, 0, 0, s.vw, s.vh, 0f, 0x99000000);
		float w = 230f;
		float h = 156f;
		float x = Math.round((s.vw - w) / 2f);
		float y = (s.vh - h) / 2f + (1f - open) * 14f;
		PaneUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		s.centered(c, tr, "Add account", x + w / 2f, y + 12f, PaneUi.TEXT, 1.15f, true);

		if (code != null) {
			s.centered(c, tr, "Enter this code on the Microsoft website", x + w / 2f, y + 32f, PaneUi.TEXT_DIM, 0.85f, false);
			PaneUi.rrect(c, x + 12f, y + 48f, w - 24f, 30f, 8f, PaneUi.FIELD);
			s.centered(c, tr, code, x + w / 2f, y + 56f, PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.55f), 1.6f, true);
			copyButton(c, x + w - 38f, y + 52f);
			s.popupButton(c, tr, "pane.pop.open", "Open website", x + 12f, y + 100f, w - 24f, true,
				() -> Util.getOperatingSystem().open(URI.create(website)));
			s.popupButton(c, tr, "pane.pop.cancel", "Cancel", x + 12f, y + 130f, w - 24f, false, this::closePopup);
		} else {
			s.centered(c, tr, s.fit(tr, status.isEmpty() ? "Contacting Microsoft..." : status, w - 20f, 0.9f), x + w / 2f, y + 58f,
				busy ? PaneUi.TEXT_DIM : PaneUi.YELLOW, 0.9f, false);
			if (!busy) {
				s.popupButton(c, tr, "pane.pop.retry", "Try again", x + 12f, y + 106f, w - 24f, true, this::addAccount);
			}
			s.popupButton(c, tr, "pane.pop.cancel", "Cancel", x + 12f, y + 130f, w - 24f, false, this::closePopup);
		}
		PaneUi.alpha = 1f;
		s.inert = false;
	}

	void copyButton(DrawContext c, float x, float y) {
		boolean copied = System.currentTimeMillis() - copiedAt < 1800L;
		s.iconButton(c, "pane.pop.copy", x, y, 22f, () -> {
			client.keyboard.setClipboard(code);
			copiedAt = System.currentTimeMillis();
		}, null, (d, cx, cy, col) -> {
			if (copied) {
				PaneUi.line(d, cx - 4f, cy, cx - 1f, cy + 3f, 1.4f, PaneUi.GREEN);
				PaneUi.line(d, cx - 1f, cy + 3f, cx + 4.5f, cy - 3f, 1.4f, PaneUi.GREEN);
			} else {
				PaneUi.rrectBorder(d, cx - 1.5f, cy - 5f, 6.5f, 8f, 1.8f, Math.max(1f, PaneUi.px), col);
				PaneUi.rrect(d, cx - 5f, cy - 2f, 6.5f, 8f, 1.8f, PaneUi.HOLE);
				PaneUi.rrectBorder(d, cx - 5f, cy - 2f, 6.5f, 8f, 1.8f, Math.max(1f, PaneUi.px), col);
			}
		}, PaneUi.TEXT);
	}

	boolean menuOpen() {
		return menuOpen;
	}

	boolean popupOpen() {
		return popup;
	}

	/** Also opened by mods that add a button for their own menu. */
	void open() {
		menuOpen = true;
		menuScroll = 0;
	}

	void closeMenu() {
		menuOpen = false;
	}

	void cancelPopup() {
		closePopup();
	}

	void wheel(double vertical) {
		menuScroll = Math.max(0, menuScroll - (int) Math.signum(vertical));
	}

	/** The right edge of the name pill in the top bar; the menu hangs under it. */
	void anchor(float right) {
		pillRight = right;
	}

	void status(String message) {
		status = message;
	}
}
