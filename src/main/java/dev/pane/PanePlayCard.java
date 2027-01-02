package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.text.Text;
import dev.pane.PaneTitleScreen.Drag;

/** The bottom right of the main menu: singleplayer or multiplayer, and "Play last played". */
final class PanePlayCard {
	private final PaneTitleScreen s;
	private final MinecraftClient client = MinecraftClient.getInstance();
	private boolean multiplayer;
	private int savedServers;
	private String firstServer;
	/** Folder and shown name of the world played last; null without worlds. */
	private String lastWorld;
	private String lastWorldName;
	private float segX;
	private float segW = 1f;
	private float segPos = Float.NaN;
	private float segDrag;
	private boolean segPressed;

	PanePlayCard(PaneTitleScreen screen) {
		this.s = screen;
	}

	void playCard(DrawContext c, TextRenderer tr) {
		float p = PaneAnim.openProgress(150f, 380f);
		PaneUi.alpha = p * s.contentProgress();
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * 26f, 0f);

		int accent = PaneUi.accent();
		float cardW = 176f;
		float cardH = 172f;
		float x = s.vw - 10f - cardW;
		float y = s.vh - 10f - cardH;
		PaneUi.glass(c, x, y, cardW, cardH, 10f);

		float sx = x + 10f;
		float sy = y + 10f;
		float sw = cardW - 20f;
		float sh = 20f;
		PaneUi.rrect(c, sx, sy, sw, sh, 8f, PaneUi.FIELD);
		PaneUi.rrectBorder(c, sx, sy, sw, sh, 8f, 1f, 0x1CFFFFFF);
		segX = sx + 2f;
		segW = (sw - 4f) / 2f;
		// no bounce: the pill glides, or follows the cursor while it is held
		boolean sliding = s.drag == Drag.SEGMENT && s.dragMoved;
		segPos = s.ease(segPos, sliding ? segDrag : (multiplayer ? 1f : 0f), sliding ? 30f : 12f);
		float held = s.fadeTo("pane.segheld", s.drag == Drag.SEGMENT);
		float pillX = segX + segPos * segW;
		PaneUi.rrect(c, pillX, sy + 2f, segW, sh - 4f, 6f, PaneUi.fade(accent, 0.38f + 0.17f * held));
		PaneUi.rrectBorder(c, pillX, sy + 2f, segW, sh - 4f, 6f, 1f, PaneUi.fade(accent, 0.9f));
		String[] labels = {"Singleplayer", "Multiplayer"};
		for (int i = 0; i < 2; i++) {
			final boolean mp = i == 1;
			float cellX = sx + 2f + i * segW;
			s.area("pane.seg." + i, cellX, sy, segW, sh, () -> {
				if (multiplayer != mp) {
					multiplayer = mp;
					return;
				}
				s.drag = Drag.SEGMENT;
				segPressed = mp;
				segDrag = segPos;
				s.pressX = s.mx;
				s.dragMoved = false;
			}, null);
			float on = i == 0 ? 1f - segPos : segPos;
			float lw = PaneUi.width(tr, labels[i], 0.95f, false);
			PaneUi.text(c, tr, labels[i], cellX + (segW - lw) / 2f, sy + sh / 2f - 4.3f,
				PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on), 0.95f, false, false);
		}

		// ---- center display
		float icx = x + cardW / 2f;
		float icy = y + 50f;
		PaneUi.disc(c, icx, icy, 17f, PaneUi.fade(accent, 0.14f));
		PaneUi.circleRing(c, icx, icy, 17f, 1f / PaneUi.px, PaneUi.fade(accent, 0.35f));
		if (multiplayer) {
			PaneUi.iconGlobe(c, icx, icy, 11f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.45f));
		} else {
			PaneUi.iconPerson(c, icx, icy, 10f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.45f));
		}

		String last = multiplayer ? PaneConfig.get().lastServerName : lastWorldName;
		String status;
		String sub;
		if (multiplayer) {
			status = savedServers == 0 ? "No servers yet" : savedServers + (savedServers == 1 ? " server" : " servers");
		} else {
			status = "Your worlds";
		}
		if (last != null) {
			sub = s.fit(tr, "Last: " + last, cardW - 30f, 0.8f);
		} else if (multiplayer) {
			sub = savedServers == 0 ? "Add one to get started" : s.fit(tr, firstServer == null ? "" : firstServer,
				cardW - 30f, 0.8f);
		} else {
			sub = "Jump back into your adventure";
		}
		float stW = PaneUi.width(tr, status, 1f, true);
		PaneUi.text(c, tr, status, icx - stW / 2f, y + 70f, PaneUi.TEXT, 1f, true, false);
		float subW = PaneUi.width(tr, sub, 0.8f, false);
		PaneUi.text(c, tr, sub, icx - subW / 2f, y + 82f, PaneUi.TEXT_DIM, 0.8f, false, false);

		// + Add server (opens the server list, where servers are added)
		// the plus is drawn as a shape, so it is exactly centred next to the label
		String addLabel = multiplayer ? "Add server" : "New world";
		float lw = PaneUi.width(tr, addLabel, 0.85f, false);
		// same size for both labels, so the two buttons look and hover exactly alike
		float aw = 84f;
		float ax = icx - aw / 2f;
		float ay = y + 94f;
		float ah = 14f;
		float plus = ax + (aw - lw - 11f) / 2f;
		float av = s.area("pane.add", ax, ay, aw, ah, this::openAdd, null);
		float ag = s.grow("pane.add", ax, ay, aw, ah);
		PaneUi.rrect(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, PaneUi.fade(0x30FFFFFF, 0.5f + 0.5f * av));
		PaneUi.rrectBorder(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, 1f, 0x26FFFFFF);
		int addColor = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, av);
		PaneUi.iconPlus(c, plus + 3f, ay + ah / 2f, 6f, addColor);
		PaneUi.text(c, tr, addLabel, plus + 11f, ay + ah / 2f - 3.9f, addColor, 0.85f, false, false);

		// ---- primary button
		float bx = x + 10f;
		float by = y + 114f;
		float bw = cardW - 20f;
		float bh = 26f;
		float hv = s.area("pane.cta", bx, by, bw, bh, this::play, null);
		float cg = s.grow("pane.cta", bx, by, bw, bh);
		bx -= cg;
		by -= cg;
		bw += 2 * cg;
		bh += 2 * cg;
		PaneUi.rrect(c, bx - 3f, by - 3f, bw + 6f, bh + 6f, 12f, PaneUi.fade(accent, 0.07f + 0.10f * hv));
		PaneUi.rrect(c, bx - 1f, by - 1f, bw + 2f, bh + 2f, 10f, PaneUi.fade(accent, 0.16f + 0.16f * hv));
		PaneUi.rrect(c, bx, by, bw, bh, 9f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.12f * hv));
		PaneUi.rrect(c, bx + 9f, by + 1f / PaneUi.px, bw - 18f, 1f / PaneUi.px, 0f, 0x38FFFFFF);
		String cta = multiplayer ? "Server list" : "World list";
		float cw = PaneUi.width(tr, cta, 1f, true);
		PaneUi.text(c, tr, cta, bx + (bw - cw) / 2f, by + bh / 2f - 4.5f, 0xFFFFFFFF, 1f, true, false);

		boolean can = multiplayer ? PaneConfig.get().lastServerAddress != null : lastWorld != null;
		float lx = x + 10f;
		float ly = y + 145f;
		float lwide = cardW - 20f;
		float lh = 20f;
		float fh = s.area("pane.last", lx, ly, lwide, lh, can ? this::playLast : null, null);
		PaneUi.rrect(c, lx, ly, lwide, lh, 8f, PaneUi.fade(0x30FFFFFF, can ? 0.5f + 0.5f * fh : 0.25f));
		PaneUi.rrectBorder(c, lx, ly, lwide, lh, 8f, 1f, 0x26FFFFFF);
		int fcol = can ? PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, fh) : PaneUi.TEXT_FAINT;
		String lastLabel = can ? "Play last played" : "Nothing played yet";
		float llw = PaneUi.width(tr, lastLabel, 0.85f, false);
		float start = lx + (lwide - llw - (can ? 11f : 0f)) / 2f;
		if (can) {
			PaneUi.iconPlay(c, start + 3f, ly + lh / 2f, fcol);
			start += 11f;
		}
		PaneUi.text(c, tr, lastLabel, start, ly + lh / 2f - 3.9f, fcol, 0.85f, false, false);

		c.getMatrices().popMatrix();
	}

	void play() {
		if (multiplayer) {
			client.setScreen(new MultiplayerScreen(s));
		} else {
			client.setScreen(new SelectWorldScreen(s));
		}
	}

	/** Both buttons go straight to the screen that creates the thing. */
	void openAdd() {
		if (!multiplayer) {
			CreateWorldScreen.show(client, () -> client.setScreen(s));
			return;
		}
		ServerInfo info = new ServerInfo(I18n.translate("selectServer.defaultName"), "", ServerInfo.ServerType.OTHER);
		client.setScreen(new AddServerScreen(s, Text.translatable("manageServer.add.title"), confirmed -> {
			if (confirmed) {
				ServerList list = new ServerList(client);
				list.loadFile();
				list.add(info, false);
				list.saveFile();
			}
			client.setScreen(s);
		}, info));
	}

	void playLast() {
		if (!multiplayer) {
			if (lastWorld != null) {
				client.createIntegratedServerLoader().start(lastWorld, () -> client.setScreen(s));
			}
			return;
		}
		String address = PaneConfig.get().lastServerAddress;
		if (address == null) {
			return;
		}
		ServerList list = new ServerList(client);
		list.loadFile();
		ServerInfo info = list.get(address);
		if (info == null) {
			String name = PaneConfig.get().lastServerName;
			info = new ServerInfo(name == null ? address : name, address, ServerInfo.ServerType.OTHER);
		}
		ConnectScreen.connect(s, client, ServerAddress.parse(address), info, false, null);
	}

	void findLastWorld() {
		try {
			var storage = client.getLevelStorage();
			storage.loadSummaries(storage.getLevelList()).thenAccept(worlds -> client.execute(() -> {
				var last = worlds.stream().filter(w -> w.isSelectable() && !w.getName().startsWith(PaneEditorWorld.NAME))
					.max(java.util.Comparator.comparingLong(w -> w.getLastPlayed())).orElse(null);
				lastWorld = last == null ? null : last.getName();
				lastWorldName = last == null ? null : last.getDisplayName();
			}));
		} catch (Throwable t) {
			lastWorld = null;
		}
	}

	/** Looks up what there is to play, every time the menu opens. */
	void load() {
		try {
			ServerList list = new ServerList(client);
			list.loadFile();
			savedServers = list.size();
			firstServer = savedServers > 0 ? list.get(0).name : null;
		} catch (Throwable t) {
			savedServers = 0;
			firstServer = null;
		}
		findLastWorld();
	}

	/** The mouse moved while the singleplayer / multiplayer switch is held. */
	void drag(float x) {
		segDrag = PaneAnim.clamp01((x - segX - segW / 2f) / segW);
		if (s.dragMoved) {
			multiplayer = segDrag > 0.5f;
		}
	}

	// a plain click picks what was pressed, a drag picks where the handle was let go
	void release() {
		multiplayer = s.dragMoved ? segDrag > 0.5f : segPressed;
	}
}
