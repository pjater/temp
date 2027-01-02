package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** The Wardrobe tab of the menu: skins, capes, favorites and the large preview. */
final class PaneWardrobeTab {
	/** Set when leaving for Essential's wardrobe, so coming back lands on ours again. */
	static boolean resume;
	private static boolean essentialPending;

	private final PaneTitleScreen s;
	final PaneSearch search = new PaneSearch("looks");
	private String lastQuery = "";
	private List<PaneWardrobe.Look> looks = List.of();
	/** Where each skin card is drawn right now: {x, y, pop-in}. */
	private final java.util.Map<String, float[]> cardAt = new java.util.HashMap<>();
	private boolean ownWardrobe;
	private boolean capeTab;
	private String looksSignature = "";
	private long looksChecked;
	private long essentialChecked;
	private boolean importing;
	private final PanePlayer cardModel = new PanePlayer();
	private final PanePlayer previewModel = new PanePlayer();
	private float previewYaw = 0.45f;
	private float previewPitch = 0.2f;
	private long previewResetAt;
	/** Where the figure turns to after the reset button or the elytra switch. */
	private float turnTo = 0.45f;
	private long refreshedAt;
	private boolean elytra;
	private boolean running;

	PaneWardrobeTab(PaneTitleScreen screen) {
		this.s = screen;
	}

	void setOwn(boolean own) {
		ownWardrobe = own;
	}

	void turn(float dx, float dy) {
		previewYaw += dx * 0.03f;
		previewPitch = Math.max(-1.35f, Math.min(1.35f, previewPitch + dy * 0.01f));
	}

	/** Stays the same when a skin or cape is renamed. */
	private static String key(byte[] png) {
		return png.length + ":" + Arrays.hashCode(png);
	}

	private static boolean favorite(List<String> list, byte[] png) {
		return list.contains(key(png));
	}

	/** The star in the top left corner of a card: gold for a favorite, otherwise only there on hover. */
	private void star(DrawContext c, String id, float x, float y, float w, float h, List<String> list, byte[] png) {
		boolean on = favorite(list, png);
		if (!on && !s.hovering(x, y, w, h)) {
			return;
		}
		float hv = s.area(id, x + 3f, y + 3f, 13f, 13f, () -> {
			if (!list.remove(key(png))) {
				list.add(key(png));
			}
			PaneConfig.save();
			loadLooks();
		}, null);
		// appears and grows like the edit and delete buttons
		float in = PaneAnim.appear(id.hashCode(), 16f);
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * in;
		y -= (1f - in) * 5f;
		float g = 1.2f * hv;
		PaneUi.rrect(c, x + 3f - g, y + 3f - g, 13f + 2f * g, 13f + 2f * g, 4f + g,
			PaneRender.lerp(0xE0151821, PaneUi.accent(), hv));
		float cx = x + 9.5f;
		float cy = y + 9.8f;
		float[] px = new float[10];
		float[] py = new float[10];
		for (int i = 0; i < 10; i++) {
			double a = -Math.PI / 2 + i * Math.PI / 5;
			float d = i % 2 == 0 ? 4.6f : 2.1f;
			px[i] = cx + (float) Math.cos(a) * d;
			py[i] = cy + (float) Math.sin(a) * d;
		}
		for (int i = 0; i < 10; i++) {
			PaneUi.line(c, px[i], py[i], px[(i + 1) % 10], py[(i + 1) % 10], 1f, on ? PaneUi.YELLOW : PaneUi.TEXT);
		}
		if (on) {
			PaneUi.disc(c, cx, cy, 2.2f, PaneUi.YELLOW);
		}
		PaneUi.alpha = alpha;
	}

	void loadLooks() {
		this.looksSignature = PaneWardrobe.signature(ownWardrobe);
		List<PaneWardrobe.Look> all = new ArrayList<>(ownWardrobe ? PaneWardrobe.own() : PaneWardrobe.launcher());
		// favorites on top; the sort keeps the order within both groups
		all.sort(Comparator.comparing(look -> !favorite(PaneConfig.get().favoriteSkins, look.png())));
		this.looks = all;
	}

	/** Reloads the list when a file changed, and finishes an Essential import that was waiting. */
	private void refreshWardrobe() {
		long now = System.currentTimeMillis();
		if (now - looksChecked > 1000L) {
			looksChecked = now;
			if (!PaneWardrobe.signature(ownWardrobe).equals(looksSignature)) {
				loadLooks();
			}
		}
		if (essentialPending && !importing && now - essentialChecked > 1500L) {
			essentialChecked = now;
			if (PaneWardrobe.essentialCount() > 0) {
				importEssential();
			}
		}
	}

	private void importEssential() {
		if (importing) {
			return;
		}
		if (PaneWardrobe.essentialCount() == 0) {
			essentialPending = true;
			s.say("Essential has not loaded your skins yet");
			return;
		}
		essentialPending = false;
		importing = true;
		s.say("Importing from Essential...");
		PaneWardrobe.importEssential(message -> {
			importing = false;
			s.say(message);
			s.listScroll.reset();
			loadLooks();
			PaneNotify.add("import", "Essential import", message, PaneTitleScreen.TAB_WARDROBE);
		});
	}

	void render(DrawContext c, TextRenderer tr) {
		refreshWardrobe();
		// asked for already, so your capes are there when you open that tab
		PaneCape.list();
		float[] r = s.panel(c, tr, "Wardrobe");
		float previewW = Math.max(130f, Math.min(230f, r[2] * 0.42f));
		float listW = r[2] - previewW - 8f;
		int tab = capeTab ? 2 : ownWardrobe ? 1 : 0;
		s.choice(c, tr, "pane.ward.tab", new String[] {"Launcher", "Pane", "Capes"}, tab, r[0] + 10f, r[1] + 28f,
			40f, i -> {
				if (tab != i) {
					s.changeContent(i > tab ? 1 : -1);
					capeTab = i == 2;
					ownWardrobe = i == 1;
					s.listScroll.reset();
					cardAt.clear();
					loadLooks();
				}
			});
		float bx = r[0] + listW - 20f;
		refreshButton(c, bx, r[1] + 28f);
		if (ownWardrobe || capeTab) {
			s.folderButton(c, "pane.ward.folder", bx - 23f, r[1] + 28f,
				capeTab ? PaneCape.folder() : PaneWardrobe.folder());
		}
		float fx = r[0] + 90f;
		float fw = Math.max(60f, listW - 94f);
		search.draw(c, tr, fx, r[1] + 8f, fw, s.area("pane.ward.search", fx, r[1] + 8f, fw, 16f, search::focus, null));
		if (!search.query.equals(lastQuery)) {
			lastQuery = search.query;
			s.listScroll.reset();
		}
		s.beginContent(c, r[0] + 1f, r[1] + 50f, listW, r[3] - 51f);
		if (capeTab) {
			capeList(c, tr, r, listW);
		} else {
			wardrobeList(c, tr, r, listW);
		}
		s.endContent(c);
		// the preview is the same on both tabs, so it stays still
		preview(c, tr, r[0] + listW + 2f, r[1] + 8f, previewW - 2f, r[3] - 16f);
		PaneUi.alpha = 1f;
	}

	private void capeList(DrawContext c, TextRenderer tr, float[] r, float listW) {
		float top = r[1] + 54f;
		smallButton(c, tr, "pane.ward.addcape", "Add cape", r[0] + 10f, top, false, () -> PaneCape.addFromFile(s::say));
		top += 24f;
		float view = r[1] + r[3] - 6f - top;
		List<PaneCape.Cape> capes = new java.util.ArrayList<>();
		capes.add(null);
		PaneCape.list().stream().filter(cape -> search.query.isBlank() || search.matches(cape.name()))
			.sorted(Comparator.comparing(cape -> !favorite(PaneConfig.get().favoriteCapes, cape.png())))
			.forEach(capes::add);
		int cols = Math.max(1, (int) ((listW - 18f) / 60f));
		float cellW = (listW - 22f - (cols - 1) * 5f) / cols;
		float cellH = 88f;
		int rows = (capes.size() + cols - 1) / cols;
		s.listScroll.update(rows * (cellH + 5f) + 4f, view, s.dt);
		s.beginList(c, r[0] + 3f, top, listW - 11f, view);
		for (int i = 0; i < capes.size(); i++) {
			PaneCape.Cape cape = capes.get(i);
			float x = r[0] + 8f + (i % cols) * (cellW + 5f);
			float y = top + 2f + (i / cols) * (cellH + 5f) - s.listScroll.pos;
			if (y + cellH < top || y > top + view) {
				continue;
			}
			// your own capes have a right-click menu
			float hv = s.area("pane.cape." + i, x, y, cellW, cellH, () -> PaneCape.wear(cape, s::say),
				cape != null && cape.file() != null ? () -> s.skins.openCapeMenu(cape, s.mx, s.my) : null);
			PaneUi.rrect(c, x, y, cellW, cellH, 8f, PaneUi.fade(0x30FFFFFF, 0.4f + 0.6f * hv));
			if (cape == null ? PaneCape.noneWorn() : PaneCape.isWorn(cape)) {
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.accent());
			}
			Identifier id = cape == null ? null : PaneCape.texture(cape.png());
			if (id != null) {
				// the outside of the cape: 10x16 at 1,1 of a 64x32 layout
				c.getMatrices().pushMatrix();
				// grows, lifts and sways under the cursor, like a skin card
				float sway = (float) Math.sin(System.currentTimeMillis() / 260.0) * 0.06f * hv;
				c.getMatrices().translate(x + cellW / 2f, y + 7f - 2f * hv);
				c.getMatrices().rotate(PaneAnim.enabled() ? sway : 0f);
				c.getMatrices().scale(4f + 0.3f * hv, 4f + 0.3f * hv);
				c.getMatrices().translate(-5f, 0f);
				c.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, id, 0, 0, 1f, 1f, 10, 16, 64, 32,
					PaneUi.a(0xFFFFFFFF));
				c.getMatrices().popMatrix();
			}
			s.centered(c, tr, s.fit(tr, cape == null ? "No cape" : cape.name(), cellW - 6f, 0.75f), x + cellW / 2f,
				y + cellH - 11f, PaneUi.TEXT, 0.75f, false);
			if (cape != null) {
				star(c, "pane.cape.star." + i, x, y, cellW, cellH, PaneConfig.get().favoriteCapes, cape.png());
			}
			if (cape != null && cape.file() != null && (s.over(x, y, cellW, cellH)
					&& s.over(r[0] + 3f, top, listW - 11f, view) || s.skins.armed(cape))) {
				s.cardButton(c, "pane.cape.edit." + i, x + cellW - 31f, y + 3f, false, () -> s.skins.openRename(cape));
				s.cardButton(c, "pane.cape.del." + i, x + cellW - 16f, y + 3f, true, () -> s.skins.deleteCape(cape));
				if (s.skins.armed(cape)) {
					PaneUi.rrect(c, x + 3f, y + 19f, cellW - 6f, 12f, 5f, 0xE69E332E);
					s.centered(c, tr, "Click again", x + cellW / 2f, y + 22f, 0xFFFFFFFF, 0.65f, true);
				}
			}
		}
		s.endList(c);
		s.scrollBar(c, s.listScroll, r[0] + listW - 5f, top, view);
	}

	private float wardrobeTools(DrawContext c, TextRenderer tr, float x, float y, float w) {
		float used = smallButton(c, tr, "pane.ward.add", "Add skin", x, y, false, s.skins::openAdd);
		if (!PaneEssential.present()) {
			return 24f;
		}
		long last = PaneWardrobe.essentialImported();
		String label = importing ? "Importing..." : last > 0 ? "Essential imported" : "Import Essential";
		smallButton(c, tr, "pane.ward.import", label, x + used + 5f, y, last > 0 && !importing, this::importEssential);
		if (last <= 0) {
			return 24f;
		}
		String when = new java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date(last));
		PaneUi.text(c, tr, s.fit(tr, "Last import " + when + ". Importing again only adds new skins.", w, 0.7f), x + 2f,
			y + 21f, PaneUi.TEXT_DIM, 0.7f, false, false);
		return 33f;
	}

	private float smallButton(DrawContext c, TextRenderer tr, String id, String label, float x, float y, boolean done,
			Runnable action) {
		float w = PaneUi.width(tr, label, 0.8f, false) + 27f;
		s.hint(id, x, y, w, 17f);
		float hv = s.area(id, x, y, w, 17f, action, null);
		PaneUi.rrect(c, x, y, w, 17f, 6f, PaneUi.fade(PaneUi.accent(), (done ? 0.16f : 0.32f) + 0.3f * hv));
		PaneUi.rrectBorder(c, x, y, w, 17f, 6f, 1f, PaneUi.fade(done ? PaneUi.GREEN : PaneUi.accent(), 0.65f));
		float ix = x + 11f;
		float iy = y + 8.5f;
		if (done) {
			PaneUi.line(c, ix - 3.5f, iy, ix - 1f, iy + 2.5f, 1.2f, PaneUi.GREEN);
			PaneUi.line(c, ix - 1f, iy + 2.5f, ix + 3.5f, iy - 2.5f, 1.2f, PaneUi.GREEN);
		} else if (id.startsWith("pane.ward.add")) {
			PaneUi.iconPlus(c, ix, iy, 7f, PaneUi.TEXT);
		} else {
			PaneUi.line(c, ix, iy - 4f, ix, iy + 1.5f, 1.2f, PaneUi.TEXT);
			PaneUi.line(c, ix - 2.5f, iy - 1f, ix, iy + 1.5f, 1.2f, PaneUi.TEXT);
			PaneUi.line(c, ix + 2.5f, iy - 1f, ix, iy + 1.5f, 1.2f, PaneUi.TEXT);
			PaneUi.line(c, ix - 3.5f, iy + 4f, ix + 3.5f, iy + 4f, 1.2f, PaneUi.TEXT);
		}
		PaneUi.text(c, tr, label, x + 19f, y + 4.8f, PaneUi.TEXT, 0.8f, false, false);
		return w;
	}

	private void wardrobeList(DrawContext c, TextRenderer tr, float[] r, float listW) {
		float top = r[1] + 54f;
		if (ownWardrobe) {
			top += wardrobeTools(c, tr, r[0] + 10f, top, listW - 16f);
			if (essentialPending && PaneEssential.present()) {
				float iw = listW - 16f;
				PaneUi.rrect(c, r[0] + 8f, top, iw, 46f, 8f, PaneUi.fade(PaneUi.YELLOW, 0.14f));
				PaneUi.rrectBorder(c, r[0] + 8f, top, iw, 46f, 8f, 1f, PaneUi.fade(PaneUi.YELLOW, 0.6f));
				s.centered(c, tr, s.fit(tr, "Open Essential once, then come back", iw - 10f, 0.85f), r[0] + 8f + iw / 2f,
					top + 7f, PaneUi.TEXT, 0.85f, false);
				float half = (iw - 18f) / 2f;
				s.popupButton(c, tr, "pane.ward.essential", "Open Essential", r[0] + 14f, top + 20f, half, true, () -> {
					resume = !s.inGame();
					PaneEssential.openWardrobe(s::say);
				});
				s.popupButton(c, tr, "pane.ward.retry", "Refresh now", r[0] + 20f + half, top + 20f, half, false, () -> {
					loadLooks();
					importEssential();
				});
				top += 52f;
			}
		}
		float view = r[1] + r[3] - 6f - top;
		List<PaneWardrobe.Look> looks = search.query.isBlank() ? this.looks
			: this.looks.stream().filter(l -> search.matches(l.name())).toList();
		if (looks.isEmpty() && !this.looks.isEmpty()) {
			s.centered(c, tr, "Nothing found", r[0] + listW / 2f, top + view / 2f - 6f, PaneUi.TEXT_DIM, 0.85f, false);
			return;
		}
		if (looks.isEmpty()) {
			float cx = r[0] + listW / 2f;
			String first = ownWardrobe ? "No skins here yet"
				: PaneWardrobe.launcherFound() ? "No saved skins in the launcher" : "Launcher skin file not found";
			String second = ownWardrobe ? "Press Add skin to get started"
				: "Save a skin in the launcher, it shows up here";
			s.centered(c, tr, s.fit(tr, first, listW - 16f, 0.95f), cx, top + view / 2f - 12f, PaneUi.TEXT, 0.95f, false);
			s.centered(c, tr, s.fit(tr, second, listW - 16f, 0.8f), cx, top + view / 2f + 2f, PaneUi.TEXT_DIM, 0.8f, false);
			float cw = (listW - 22f - 5f * Math.max(0, (int) ((listW - 18f) / 60f) - 1))
				/ Math.max(1, (int) ((listW - 18f) / 60f));
			deletedCard(c, r[0] + 8f, top + 1f, cw, 98f);
			return;
		}
		int cols = Math.max(1, (int) ((listW - 18f) / 60f));
		float cellW = (listW - 22f - (cols - 1) * 5f) / cols;
		float cellH = 98f;
		int rows = (looks.size() + cols - 1) / cols;
		// room around the cards, so one that grows (picked, just saved) is not cut off by the edge of the list
		float room = 7f;
		s.listScroll.update(rows * (cellH + 5f) + 2f * room, view, s.dt);
		Identifier wornNow = PaneWardrobe.worn(s.username);
		s.beginList(c, r[0] + 3f, top, listW - 11f, view);
		for (int i = 0; i < looks.size(); i++) {
			PaneWardrobe.Look look = looks.get(i);
			float tx = (i % cols) * (cellW + 5f);
			float ty = (i / cols) * (cellH + 5f);
			// cards glide to their new place; a new one pops in
			boolean first = cardAt.isEmpty();
			float[] at = cardAt.computeIfAbsent(cardKey(look), key -> new float[] {tx, ty, first ? 1f : 0f});
			at[0] = s.ease(at[0], tx, 12f);
			at[1] = s.ease(at[1], ty, 12f);
			at[2] = s.ease(at[2], 1f, 9f);
			float x = r[0] + 8f + at[0];
			float y = top + room + at[1] - s.listScroll.pos;
			if (y + cellH < top || y > top + view) {
				continue;
			}
			boolean editable = look.file() != null;
			float hv = s.area("pane.look." + i, x, y, cellW, cellH, () -> PaneWardrobe.wear(look, s::say),
				editable ? () -> s.skins.openMenu(look, s.mx, s.my) : null);
			float picked = PaneAnim.approach(("pane.look.pick." + i).intern(), s.skins.menuFor(look) ? 1f : 0f, 14f);
			float flash = s.skins.savedFlash(look);
			boolean armed = s.skins.armed(look);
			float size = (0.5f + 0.5f * PaneAnim.easeOutBack(at[2]))
				* (1f + 0.06f * picked + 0.08f * (float) Math.sin(flash * Math.PI));
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(x + cellW / 2f + (armed ? s.skins.shake() : 0f), y + cellH / 2f);
			c.getMatrices().scale(size, size);
			c.getMatrices().translate(-x - cellW / 2f, -y - cellH / 2f);
			PaneUi.rrect(c, x, y, cellW, cellH, 8f, PaneUi.fade(0x30FFFFFF, 0.4f + 0.6f * Math.max(hv, picked)));
			if (armed) {
				PaneUi.rrect(c, x, y, cellW, cellH, 8f, 0x40CF4E45);
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.RED);
			}
			if (picked > 0.01f) {
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.fade(0xFFFFFFFF, picked));
			}
			if (flash > 0f) {
				PaneUi.rrect(c, x, y, cellW, cellH, 8f, PaneUi.fade(0x667DB45C, flash));
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 2f, PaneUi.fade(PaneUi.GREEN, flash));
			}
			Identifier skinId = PaneWardrobe.texture(look);
			if (skinId != null) {
				cardModel.layers = false;
				cardModel.cape = false;
				cardModel.model(c, skinId, look.slim(), x + cellW / 2f, y + cellH - 19f - 2f * hv, 2.15f + 0.1f * hv,
					0.45f + 0.25f * hv, 0.2f);
				if (skinId.equals(wornNow)) {
					PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.accent());
				}
			}
			s.centered(c, tr, s.fit(tr, look.name(), cellW - 6f, 0.75f), x + cellW / 2f, y + cellH - 11f,
				PaneUi.TEXT, 0.75f, false);
			star(c, "pane.look.star." + i, x, y, cellW, cellH, PaneConfig.get().favoriteSkins, look.png());
			if (editable && (s.over(x, y, cellW, cellH) && s.clip != null && s.over(s.clip[0], s.clip[1], s.clip[2], s.clip[3])
					|| s.skins.armed(look))) {
				s.cardButton(c, "pane.look.edit." + i, x + cellW - 31f, y + 3f, false, () -> s.skins.openEdit(look));
				s.cardButton(c, "pane.look.del." + i, x + cellW - 16f, y + 3f, true, () -> s.skins.delete(look));
				if (s.skins.armed(look)) {
					PaneUi.rrect(c, x + 3f, y + 19f, cellW - 6f, 12f, 5f, 0xE69E332E);
					s.centered(c, tr, "Click again", x + cellW / 2f, y + 22f, 0xFFFFFFFF, 0.65f, true);
					PaneUi.rrect(c, x + 5f, y + 33f, (cellW - 10f) * s.skins.armedLeft(), 1.5f, 0.75f, PaneUi.RED);
				}
			}
			c.getMatrices().popMatrix();
		}
		deletedCard(c, r[0] + 8f, top + room - s.listScroll.pos, cellW, cellH);
		s.endList(c);
		s.scrollBar(c, s.listScroll, r[0] + listW - 5f, top, view);
	}

	private static String cardKey(PaneWardrobe.Look look) {
		return look.file() != null ? look.file().getName() : "launcher." + key(look.png()) + look.slim();
	}

	private void deletedCard(DrawContext c, float left, float top, float w, float h) {
		PaneWardrobe.Look gone = s.skins.ghost();
		float[] at = gone == null ? null : cardAt.get(cardKey(gone));
		if (at == null) {
			return;
		}
		float t = s.skins.ghostProgress();
		float cx = left + at[0] + w / 2f;
		float cy = top + at[1] + h / 2f;
		float size = 1f - t * t;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx, cy);
		c.getMatrices().rotate(t * t * 0.5f);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-cx, -cy);
		PaneUi.rrect(c, cx - w / 2f, cy - h / 2f, w, h, 8f, PaneUi.fade(0x80CF4E45, 1f - t));
		Identifier skinId = PaneWardrobe.texture(gone);
		if (skinId != null) {
			cardModel.layers = false;
			cardModel.model(c, skinId, gone.slim(), cx, cy + h / 2f - 19f, 2.15f, 0.45f + t * 3f, 0.2f);
		}
		c.getMatrices().popMatrix();
		float out = PaneAnim.easeOut(t);
		for (int i = 0; i < 10; i++) {
			double angle = i * Math.PI / 5;
			PaneUi.disc(c, cx + (float) Math.cos(angle) * 36f * out, cy + (float) Math.sin(angle) * 46f * out,
				2.5f * (1f - t), PaneUi.fade(PaneUi.RED, 1f - t));
		}
	}

	private void refreshButton(DrawContext c, float x, float y) {
		PaneUi.rrect(c, x, y, 20f, 20f, 6f, PaneUi.FIELD);
		s.iconButton(c, "pane.ward.refresh", x, y, 20f, () -> {
			refreshedAt = System.currentTimeMillis();
			loadLooks();
			PaneCape.refresh();
			s.say("List refreshed");
		}, null, (d, cx, cy, col) -> {
			// an open circle, clockwise, with a head that points along the circle; one turn after a click
			float t = PaneAnim.enabled() ? PaneAnim.clamp01((System.currentTimeMillis() - refreshedAt) / 500f) : 1f;
			double turn = (1f - (1f - t) * (1f - t)) * Math.PI * 2;
			float rad = 4.6f * PaneUi.iconScale;
			double from = turn + Math.toRadians(20);
			double to = turn + Math.toRadians(300);
			float lx = cx + rad * (float) Math.cos(from);
			float ly = cy + rad * (float) Math.sin(from);
			for (int i = 1; i <= 18; i++) {
				double a = from + (to - from) * i / 18;
				float nx = cx + rad * (float) Math.cos(a);
				float ny = cy + rad * (float) Math.sin(a);
				PaneUi.line(d, lx, ly, nx, ny, 1.3f, col);
				lx = nx;
				ly = ny;
			}
			float ax = (float) -Math.sin(to);
			float ay = (float) Math.cos(to);
			float tipX = lx + ax * 3.2f;
			float tipY = ly + ay * 3.2f;
			for (int i = -3; i <= 3; i++) {
				float side = i / 3f * 2.6f;
				PaneUi.line(d, lx + (float) Math.cos(to) * side, ly + (float) Math.sin(to) * side, tipX, tipY, 0.9f, col);
			}
		}, PaneUi.TEXT);
	}

	/** A click without dragging on the large figure: a jump (a sprint jump while "Sprinting" is on). */
	void poke() {
		previewModel.jump();
	}

	/** Your current skin, large. Drag to turn it; the switch keeps it turning. */
	private void preview(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.FIELD);
		s.centered(c, tr, "Current skin", x + w / 2f, y + 8f, PaneUi.TEXT_DIM, 0.85f, false);
		PaneConfig cfg = PaneConfig.get();
		if (cfg.previewSpin && s.drag != PaneTitleScreen.Drag.PREVIEW) {
			previewYaw = (previewYaw + s.dt * 0.9f) % ((float) Math.PI * 2f);
		}
		if (System.currentTimeMillis() - previewResetAt < 900L && s.drag != PaneTitleScreen.Drag.PREVIEW) {
			float full = (float) Math.PI * 2f;
			float off = ((previewYaw - turnTo) % full + full * 1.5f) % full - full / 2f;
			previewYaw = turnTo + s.ease(off, 0f, 9f);
			previewPitch = s.ease(previewPitch, 0.2f, 9f);
		}
		float stageH = h - 104f;
		s.area("pane.ward.turn", x + 2f, y + 18f, w - 4f, stageH, () -> {
			s.drag = PaneTitleScreen.Drag.PREVIEW;
			s.grabFigure();
			s.dragMoved = false;
			previewResetAt = 0L;
			s.ownSound = true;
		}, null);
		// room above the head for the jump
		float unit = Math.max(1.5f, Math.min((stageH - 10f) / 43f, (w - 12f) / 19f));
		float feet = y + 18f + stageH / 2f + 18f * unit;
		PaneUi.ellipse(c, x + w / 2f, feet + unit, 9f * unit, 2.6f * unit, 0x55000000);
		try {
			Identifier picked = PaneWardrobe.worn(s.username);
			Identifier id = picked;
			boolean slim = PaneWardrobe.wornSlim(s.username);
			if (id == null && s.skin != null) {
				SkinTextures textures = s.skin.get();
				id = textures.body().texturePath();
				slim = textures.model() == PlayerSkinType.SLIM;
			}
			if (id != null) {
				previewModel.elytra = elytra;
				previewModel.running = running;
				previewModel.mid = 16f;
				previewModel.idle = true;
				previewModel.model(c, id, slim, x + w / 2f, feet, unit, previewYaw, previewPitch);
			}
		} catch (Throwable t) {
			s.skin = null;
		}
		PaneUi.rrect(c, x + w - 23f, y + 5f, 18f, 18f, 6f, PaneUi.FIELD);
		s.iconButton(c, "pane.ward.reset", x + w - 23f, y + 5f, 18f, () -> {
			turnTo = 0.45f;
			previewResetAt = System.currentTimeMillis();
			cfg.previewSpin = false;
			PaneConfig.save();
		}, null, (d, cx, cy, col) -> {
			PaneUi.circleRing(d, cx, cy, 3.6f, 1.1f, col);
			PaneUi.disc(d, cx, cy, 1.2f, col);
			PaneUi.line(d, cx - 6f, cy, cx - 3.6f, cy, 1.1f, col);
			PaneUi.line(d, cx + 3.6f, cy, cx + 6f, cy, 1.1f, col);
			PaneUi.line(d, cx, cy - 6f, cx, cy - 3.6f, 1.1f, col);
			PaneUi.line(d, cx, cy + 3.6f, cx, cy + 6f, 1.1f, col);
		}, PaneUi.TEXT);
		s.settingSwitch(c, tr, "pane.ward.run", "Sprinting", x + 1f, y + h - 82f, w + 3f, running,
			() -> running = !running);
		s.settingSwitch(c, tr, "pane.ward.elytra", "Elytra", x + 1f, y + h - 62f, w + 3f, elytra, () -> {
			elytra = !elytra;
			if (elytra) {
				// turn around, so the wings are in sight
				turnTo = (float) Math.PI + 0.45f;
				previewResetAt = System.currentTimeMillis();
			}
		});
		s.settingSwitch(c, tr, "pane.ward.layers", "3D layers", x + 1f, y + h - 42f, w + 3f, cfg.skinLayers,
			() -> cfg.skinLayers = !cfg.skinLayers);
		s.settingSwitch(c, tr, "pane.ward.spin", "Auto rotate", x + 1f, y + h - 22f, w + 3f, cfg.previewSpin,
			() -> cfg.previewSpin = !cfg.previewSpin);
	}
}
