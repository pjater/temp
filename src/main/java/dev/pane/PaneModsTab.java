package dev.pane;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.Util;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


/** The Mods tab of the main menu: our own client mods, and everything that is installed. */
final class PaneModsTab {
	private final PaneTitleScreen s;
	private boolean installedMods;
	private boolean showLibraries;
	private static int sort;
	private static final java.util.Map<String, long[]> FILES = new java.util.HashMap<>();
	/** Mod jars with a newer version; -1 until the check is done. */
	private static volatile int updates = -1;
	private static boolean checked;
	private String selectedMod;
	private long detailAt;
	private String selectedClient = "hud.FPS";
	private final PaneScroll clientScroll = new PaneScroll();
	private float listRight;
	/** 0 shows everything, otherwise one section. */
	private int filter;
	private boolean filterOpen;
	/** Folded sections; static, so they stay folded when the screen is opened again. */
	private static final Set<String> collapsed = new HashSet<>();
	private final PaneModPanel panel;
	private final PaneSearch search = new PaneSearch("mods");
	private String lastQuery = "";

	PaneModsTab(PaneTitleScreen screen) {
		this.s = screen;
		this.panel = new PaneModPanel();
	}

	void draw(DrawContext c, TextRenderer tr) {
		float[] r = s.panel(c, tr, "Mods");
		s.choice(c, tr, "pane.mods.tab", new String[] {"Client mods", "Installed"}, installedMods ? 1 : 0, r[0] + 10f,
			r[1] + 28f, 70f, i -> {
				if (installedMods != (i == 1)) {
					installedMods = i == 1;
					s.changeContent(i == 1 ? 1 : -1);
					s.listScroll.reset();
					search.clear();
				}
			});
		// the HUD editor, one click away
		float ex = r[0] + 162f;
		float eg = s.grow("pane.mods.editor.bg", ex, r[1] + 28f, 20f, 20f);
		PaneUi.rrect(c, ex - eg, r[1] + 28f - eg, 20f + 2f * eg, 20f + 2f * eg, 7f + eg, PaneUi.FIELD);
		s.iconButton(c, "pane.mods.editor", ex, r[1] + 28f, 20f, () -> PaneHudEditor.open(s), null,
			(d, x, y, col) -> {
				PaneUi.rrectBorder(d, x - 6f, y - 5f, 12f, 10f, 2f, PaneUi.px, col);
				PaneUi.rrect(d, x - 4f, y - 3f, 4f, 3f, 0.8f, col);
				PaneUi.rrect(d, x + 0.5f, y + 0.5f, 3.5f, 2.5f, 0.8f, col);
			}, PaneUi.TEXT);
		if (!installedMods) {
			clientPanel(c, tr, r);
		} else {
			installedPanel(c, tr, r);
		}
		PaneUi.alpha = 1f;
	}

	/** A named group of our own mods. A new section is one more line in SECTIONS. */
	private record Section(String title, List<String> ids) {
	}

	private static final List<Section> SECTIONS = List.of(
		new Section("HUD", hudIds()),
		new Section("Gameplay", List.of("zoom", "fullbright", "smelt")),
		new Section("Looks", List.of("gui", "layers", "crosshair", "lowfire", "lowshield", "loading")));

	/** What the HUD editor's drawer lists: every HUD and Looks mod; "#" marks a heading. */
	static List<String> editorList() {
		List<String> out = new ArrayList<>();
		for (Section section : SECTIONS) {
			if (!section.title().equals("Gameplay")) {
				out.add("#" + section.title());
				out.addAll(section.ids());
			}
		}
		return out;
	}

	private static List<String> hudIds() {
		List<String> list = new ArrayList<>();
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			list.add("hud." + m.name());
		}
		list.add("food");
		list.add("avatars");
		list.add("radar");
		list.add("peek");
		list.add("vitals");
		list.add("box");
		list.add("chattime");
		list.add("warnings");
		return list;
	}

	private void select(String id) {
		selectedClient = id;
		panel.show(id);
	}

	private void searchField(DrawContext c, TextRenderer tr, float[] r, float right) {
		float x = r[0] + 66f;
		float w = Math.max(60f, right - x);
		search.draw(c, tr, x, r[1] + 8f, w, s.area("pane.mods.search", x, r[1] + 8f, w, 16f, search::focus, null));
		if (!search.query.equals(lastQuery)) {
			lastQuery = search.query;
			clientScroll.reset();
			s.listScroll.reset();
		}
	}

	private String filterLabel(int i) {
		return i == 0 ? "All" : SECTIONS.get(i - 1).title();
	}

	/** All, or one section, as a dropdown. Drawn after the list so it lies on top and gets the clicks first. */
	private void filterDropdown(DrawContext c, TextRenderer tr, float x, float y) {
		float w = 100f;
		float hv = s.area("pane.mods.filter", x, y, w, 16f, () -> filterOpen = !filterOpen, null);
		if (filterOpen) {
			// a click anywhere else only closes the menu
			s.area("pane.mods.filter.away", 0f, 0f, 10000f, 10000f, () -> filterOpen = false, () -> filterOpen = false);
			s.area("pane.mods.filter.head", x, y, w, 16f, () -> filterOpen = false, null);
		}
		PaneUi.rrect(c, x, y, w, 16f, 6f, PaneUi.FIELD);
		PaneUi.rrect(c, x, y, w, 16f, 6f, PaneUi.fade(0x30FFFFFF, hv));
		PaneUi.text(c, tr, filterLabel(filter), x + 7f, y + 5f, PaneUi.TEXT, 0.72f, false, false);
		// 0 = closed, 1 = open; drives the arrow, the height and the fade, in both directions
		float open = PaneAnim.glide("pane.mods.filter.open", filterOpen ? 1f : 0f);
		float ax = x + w - 10f;
		float tip = 1.5f - 3f * open;
		PaneUi.line(c, ax - 3f, y + 8f - tip, ax, y + 8f + tip, 1f, PaneUi.TEXT_DIM);
		PaneUi.line(c, ax, y + 8f + tip, ax + 3f, y + 8f - tip, 1f, PaneUi.TEXT_DIM);
		if (open <= 0.01f) {
			return;
		}
		float top = y + 19f - (1f - open) * 3f;
		float h = ((SECTIONS.size() + 1) * 16f + 4f) * open;
		float radius = Math.min(7f, h / 2f);
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * Math.min(1f, open * 1.6f);
		PaneUi.rrect(c, x, top, w, h, radius, PaneUi.HOLE);
		PaneUi.rrectBorder(c, x, top, w, h, radius, 1f, 0x30FFFFFF);
		// while it folds shut the options no longer react
		boolean wasInert = s.inert;
		s.inert = wasInert || !filterOpen;
		// the options are uncovered as the menu unfolds
		c.enableScissor((int) Math.floor(x), (int) Math.floor(top), (int) Math.ceil(x + w), (int) Math.ceil(top + h));
		for (int i = 0; i <= SECTIONS.size(); i++) {
			int index = i;
			float iy = top + 2f + i * 16f;
			// only the uncovered part of an option can be clicked
			float seen = Math.max(0f, Math.min(16f, top + h - iy));
			float over = s.area("pane.mods.filter." + i, x + 2f, iy, w - 4f, seen, () -> {
				filterOpen = false;
				if (filter != index) {
					filter = index;
					// picking a category also unfolds it
					if (index > 0) {
						collapsed.remove(SECTIONS.get(index - 1).title());
					}
					clientScroll.reset();
				}
			}, null);
			if (i == filter) {
				PaneUi.rrect(c, x + 2f, iy + 1f, w - 4f, 14f, 5f, PaneUi.fade(PaneUi.accent(), 0.55f));
			}
			PaneUi.rrect(c, x + 2f, iy + 1f, w - 4f, 14f, 5f, PaneUi.fade(0x30FFFFFF, over));
			PaneUi.text(c, tr, filterLabel(i), x + 8f, iy + 5f,
				PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, i == filter ? 1f : over), 0.72f, false, false);
		}
		c.disableScissor();
		s.inert = wasInert;
		PaneUi.alpha = alpha;
	}

	/** 1 = unfolded, 0 = folded. A search always unfolds, so no match stays hidden. */
	private float openness(String title) {
		boolean open = !search.query.isEmpty() || !collapsed.contains(title);
		return PaneAnim.glide("pane.mods.section." + title, open ? 1f : 0f);
	}

	private void sectionHeader(DrawContext c, TextRenderer tr, String title, float x, float y, float w, float open) {
		// during a search everything stays unfolded, so there is nothing to click
		Runnable toggle = search.query.isEmpty() ? () -> {
			if (!collapsed.remove(title)) {
				collapsed.add(title);
			}
		} : null;
		float hv = s.area("pane.mods.section." + title, x, y, w, 15f, toggle, null);
		int color = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, toggle == null ? 0f : hv);
		PaneUi.text(c, tr, title, x + 2f, y + 4f, color, 0.75f, true, false);
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x + 9f + PaneUi.width(tr, title, 0.75f, true), y + 7f);
		c.getMatrices().rotate((open - 1f) * (float) (Math.PI / 2.0));
		PaneUi.line(c, -3f, -1.5f, 0f, 1.5f, 1f, color);
		PaneUi.line(c, 0f, 1.5f, 3f, -1.5f, 1f, color);
		c.getMatrices().popMatrix();
	}

	/** The empty list, with one button that undoes both the search and the category. */
	private void nothingFound(DrawContext c, TextRenderer tr, float x, float top) {
		PaneUi.text(c, tr, "Nothing found", x + 6f, top + 8f, PaneUi.TEXT_DIM, 0.85f, false, false);
		float by = top + 22f;
		float hv = s.area("pane.mods.clear", x + 6f, by, 80f, 16f, () -> {
			search.clear();
			filter = 0;
			clientScroll.reset();
		}, null);
		PaneUi.rrect(c, x + 6f, by, 80f, 16f, 8f, PaneUi.fade(PaneUi.accent(), 0.5f + 0.35f * hv));
		s.centered(c, tr, "Clear filters", x + 46f, by + 8f - 3.9f * 0.75f, PaneUi.TEXT, 0.75f, false);
	}

	private void clientPanel(DrawContext c, TextRenderer tr, float[] r) {
		float top = r[1] + 70f;
		float view = r[1] + r[3] - 6f - top;
		float listW = Math.max(160f, r[2] * 0.4f);
		float x = r[0] + 10f;
		// with the dropdown open, nothing underneath reacts to the mouse
		boolean wasInert = s.inert;
		s.inert = wasInert || filterOpen;
		listRight = r[0] + listW;
		searchField(c, tr, r, r[0] + listW - 8f);
		if (panel.id().isEmpty()) {
			panel.show(selectedClient);
		}

		s.beginContent(c, r[0] + 1f, top, listW - 2f, view);
		List<Section> shown = new ArrayList<>();
		float total = 0f;
		for (int n = 0; n < SECTIONS.size(); n++) {
			Section section = SECTIONS.get(n);
			if (filter != 0 && filter != n + 1) {
				continue;
			}
			List<String> ids = section.ids().stream().filter(id -> search.matches(PaneModPanel.name(id))).toList();
			if (!ids.isEmpty()) {
				shown.add(new Section(section.title(), ids));
				total += 15f + ids.size() * 34f * openness(section.title());
			}
		}
		clientScroll.update(total, view, s.dt);
		s.beginList(c, r[0] + 6f, top, listW - 12f, view);
		float y = top + 2f - clientScroll.pos;
		for (Section section : shown) {
			float open = openness(section.title());
			sectionHeader(c, tr, section.title(), x, y, listW - 20f, open);
			y += 15f;
			float body = section.ids().size() * 34f * open;
			if (body > 0.5f) {
				// while folding, the cards are cut off at the bottom of the section
				float[] outer = s.beginBand(c, y, body);
				float cy = y;
				for (String id : section.ids()) {
					if (cy + 30f >= top && cy <= top + view && cy < y + body) {
						clientCard(c, tr, id, x, cy, listW - 20f, id.equals(selectedClient));
					}
					cy += 34f;
				}
				s.endBand(c, outer);
			}
			y += body;
		}
		if (shown.isEmpty()) {
			nothingFound(c, tr, x, top);
		}
		s.endList(c);
		s.scrollBar(c, clientScroll, r[0] + listW - 8f, top, view);
		s.endContent(c);

		float sx = r[0] + listW + 2f;
		float sw = r[2] - listW - 10f;
		float sy = r[1] + 8f;
		float sh = r[3] - 16f;
		s.beginContent(c, sx, sy, sw, sh);
		s.area("pane.mods.panel", sx, sy, sw, sh, () -> panel.click(s.mx, s.my), null);
		panel.render(c, tr, sx, sy, sw, sh, s.inert ? -1f : s.mx, s.inert ? -1f : s.my, s.mouseDown, s.dt, null);
		s.endContent(c);
		s.inert = wasInert;
		filterDropdown(c, tr, x, r[1] + 51f);
	}

	/** Fixed size: only colour and position move, so hovering stays smooth. */
	private void clientCard(DrawContext c, TextRenderer tr, String id, float x, float y, float w, boolean picked) {
		float hv = s.area("pane.client." + id, x, y, w, 30f, () -> select(id), null);
		float sel = PaneAnim.approach(("pane.client.sel." + id).intern(), picked ? 1f : 0f, 14f);
		Boolean enabled = PaneModPanel.enabled(id);
		boolean on = enabled == null || enabled;
		int accent = PaneUi.accent();
		float cw = w - 2f;
		PaneUi.pushHover(c, "client." + id, s.hovering(x, y, w, 30f), x, y, w, 30f);
		PaneUi.rrect(c, x, y, cw, 30f, 8f, PaneUi.fade(0x40FFFFFF, 0.35f + 0.4f * hv + 0.2f * sel));
		PaneUi.rrect(c, x, y, cw, 30f, 8f, PaneUi.fade(accent, 0.2f * sel));
		PaneUi.rrect(c, x, y + 8f, 2.5f, 14f, 1.2f, PaneUi.fade(accent, sel));
		PaneUi.rrect(c, x + 6f, y + 5f, 20f, 20f, 6f, PaneUi.fade(accent, on ? 0.4f + 0.3f * hv : 0.12f + 0.15f * hv));
		PaneUi.iconScale = 1f + 0.14f * hv;
		PaneUi.vector(c, PaneModPanel.icon(id), x + 16f, y + 15f, 13f, on ? PaneUi.TEXT : PaneUi.TEXT_DIM);
		PaneUi.iconScale = 1f;
		float room = w - 34f - (enabled != null ? 32f : 6f);
		PaneUi.text(c, tr, s.fit(tr, PaneModPanel.name(id), room, 0.85f), x + 32f, y + 11f,
			PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on ? 1f : hv), 0.85f, false, false);
		if (enabled != null) {
			float tx = x + cw - 30f;
			s.area("pane.client." + id + ".on", tx - 2f, y + 4f, 30f, 22f, () -> PaneModPanel.flip(id), null);
			PaneUi.toggle(c, "client." + id, tx, y + 8.5f, enabled);
		}
		PaneUi.popHover(c);
	}

	/** The wheel over the list of our mods scrolls that list, over the settings it scrolls those. */
	boolean wheel(float x, double amount) {
		if (installedMods) {
			return false;
		}
		filterOpen = false;
		if (x < listRight) {
			clientScroll.wheel(amount);
		} else {
			panel.wheel(amount);
		}
		return true;
	}

	boolean keyPressed(KeyInput input) {
		if (filterOpen && input.key() == 256) { // Escape closes the dropdown first
			filterOpen = false;
			return true;
		}
		return search.keyPressed(input) || !installedMods && panel.keyPressed(input);
	}

	boolean charTyped(CharInput input) {
		return search.charTyped(input);
	}

	private void installedPanel(DrawContext c, TextRenderer tr, float[] r) {
		List<PaneMods.Info> mods = PaneMods.list().stream()
			.filter(m -> (showLibraries || !m.library()) && search.matches(m.name() + " " + m.id()))
			// the list is already by name; a stable sort keeps that for equal values
			.sorted((a, b) -> sort == 0 ? 0 : Long.compare(file(b.id())[sort - 1], file(a.id())[sort - 1])).toList();
		float listW = Math.max(242f, r[2] * 0.5f);
		float top = r[1] + 74f;
		float view = r[1] + r[3] - 6f - top;
		// the search stops short to leave room for the download and folder buttons
		searchField(c, tr, r, r[0] + listW - 56f);
		if (!checked) {
			checked = true;
			java.util.concurrent.CompletableFuture.runAsync(() -> {
				try {
					List<PaneStore.Update> found = PaneStore.updates(PaneStore.Kind.MOD, PaneJars.modsDir());
					PaneModExtras.found(found);
					updates = found.size();
				} catch (Exception ignored) {
				}
			});
		}
		downloadButton(c, tr, r[0] + listW - 52f, r[1] + 6f);
		s.choice(c, tr, "pane.mods.sort", new String[] {"Name", "Newest", "Size"}, sort, r[0] + 10f, r[1] + 51f, 46f, i -> {
			sort = i;
			s.listScroll.reset();
		});
		s.folderButton(c, "pane.mods.folder", r[0] + listW - 28f, r[1] + 6f,
			FabricLoader.getInstance().getGameDir().resolve("mods").toFile());
		float bx = r[0] + 166f;
		float by = r[1] + 53f;
		float bv = s.area("pane.mods.libs", bx, by, 58f, 16f, () -> {
			showLibraries = !showLibraries;
			s.listScroll.reset();
		}, null);
		float bg = s.grow("pane.mods.libs", bx, by, 58f, 16f);
		PaneUi.rrect(c, bx - bg, by - bg, 58f + 2f * bg, 16f + 2f * bg, 8f,
			showLibraries ? PaneUi.accent() : PaneUi.fade(0x30FFFFFF, 0.5f + 0.5f * bv));
		s.centered(c, tr, "Libraries", bx + 29f, by + 8f - 3.9f * 0.75f, PaneUi.TEXT, 0.75f, false);

		PaneMods.Info picked = mods.stream().filter(m -> m.id().equals(selectedMod)).findFirst()
			.orElse(mods.isEmpty() ? null : mods.get(0));
		s.beginContent(c, r[0] + 1f, top, listW - 2f, view);
		s.listScroll.update(mods.size() * 31f, view, s.dt);
		s.beginList(c, r[0] + 6f, top, listW - 12f, view);
		for (int i = 0; i < mods.size(); i++) {
			PaneMods.Info mod = mods.get(i);
			float y = top + i * 31f - s.listScroll.pos;
			if (y + 31f < top || y > top + view) {
				continue;
			}
			modRow(c, tr, mod, r[0] + 10f, y + 1f, listW - 24f, mod == picked);
		}
		s.endList(c);
		s.scrollBar(c, s.listScroll, r[0] + listW - 9f, top, view);
		s.endContent(c);
		dropZone(c, tr, r[0] + 6f, top, listW - 12f, view);

		float dx = r[0] + listW + 2f;
		float dw = r[2] - listW - 10f;
		s.beginContent(c, dx, r[1] + 8f, dw, r[3] - 16f);
		if (picked == null) {
			PaneUi.rrect(c, dx, r[1] + 8f, dw, r[3] - 16f, 10f, PaneUi.FIELD);
			s.centered(c, tr, "No mods to show", dx + dw / 2f, r[1] + r[3] / 2f, PaneUi.TEXT_DIM, 0.85f, false);
		} else {
			float in = PaneAnim.enabled() ? PaneAnim.easeOut((System.currentTimeMillis() - detailAt) / 260f) : 1f;
			float alpha = PaneUi.alpha;
			PaneUi.alpha = alpha * in;
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(0f, (1f - in) * 14f);
			modDetails(c, tr, picked, dx, r[1] + 8f, dw, r[3] - 16f);
			c.getMatrices().popMatrix();
			PaneUi.alpha = alpha;
		}
		s.endContent(c);
	}

	boolean showingInstalled() {
		return installedMods;
	}

	/** While a file hovers over the list, the list turns into a place to drop it. */
	private void dropZone(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		float k = s.uiScale();
		boolean over = !PaneDrop.open() && PaneDragHover.over(x * k, y * k, w * k, h * k);
		float p = PaneAnim.glide("pane.mods.drop", over ? 1f : 0f);
		if (p <= 0.01f) {
			return;
		}
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * p;
		PaneUi.rrect(c, x, y, w, h, 10f, 0xF8151821);
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.fade(PaneUi.accent(), 0.18f));
		PaneUi.rrectBorder(c, x, y, w, h, 10f, 1.5f, PaneUi.accent());
		PaneUi.vector(c, "download", x + w / 2f, y + h / 2f - 14f, 28f, PaneUi.TEXT);
		s.centered(c, tr, "Drop your mod here to add it", x + w / 2f, y + h / 2f + 10f, PaneUi.TEXT, 0.95f, true);
		PaneUi.alpha = alpha;
	}

	/** Primary icon button to the browser; a badge counts the updates. */
	private void downloadButton(DrawContext c, TextRenderer tr, float x, float y) {
		float hv = s.area("pane.mods.get", x, y, 20f, 20f,
			() -> PaneBrowserScreen.open(s, PaneStore.Kind.MOD, PaneJars.modsDir()), null);
		float g = s.grow("pane.mods.get", x, y, 20f, 20f);
		PaneUi.rrect(c, x - g, y - g, 20f + 2f * g, 20f + 2f * g, 6f + g,
			PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.16f * hv));
		PaneUi.iconScale = 1f + 0.2f * hv;
		PaneUi.vector(c, "download", x + 10f, y + 10f, 12f, 0xFFFFFFFF);
		PaneUi.iconScale = 1f;
		if (updates > 0) {
			PaneUi.disc(c, x + 19f, y + 1f, 5f, PaneUi.RED);
			s.centered(c, tr, updates > 9 ? "9+" : Integer.toString(updates), x + 19f, y + 1f - 3.9f * 0.6f,
				0xFFFFFFFF, 0.6f, true);
		}
	}

	private static long[] file(String id) {
		return FILES.computeIfAbsent(id, key -> {
			try {
				var jar = PaneRemover.jar(key);
				if (jar != null) {
					return new long[] {java.nio.file.Files.getLastModifiedTime(jar).toMillis(),
						java.nio.file.Files.size(jar)};
				}
			} catch (Exception ignored) {
			}
			return new long[2];
		});
	}

	/** A row whose icon fills its whole left end, with the icon's colour fading out towards the right. */
	private void modRow(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float w, boolean on) {
		float h = 28f;
		float hv = s.area("pane.mod." + mod.id(), x, y, w, h, () -> {
			if (!mod.id().equals(selectedMod)) {
				detailAt = System.currentTimeMillis();
			}
			selectedMod = mod.id();
		}, null);
		boolean gone = PaneRemover.queued(mod.id());
		boolean over = !s.inert && s.mx >= x && s.mx < x + w && s.my >= y && s.my < y + h;
		float reveal = PaneAnim.approach(("pane.mod.tools." + mod.id()).intern(), over ? 1f : 0f, 14f);
		boolean near = reveal > 0.01f;
		boolean gear = near && PaneMods.hasConfig(mod.id(), s);
		boolean trash = gone || near && PaneRemover.jar(mod.id()) != null;
		float trashIn = gone ? 1f : reveal;
		// room the buttons take from the text
		float tools = (gear ? 25f * reveal : 0f) + (trash ? 25f * trashIn : 0f) + (gear || trash ? 4f : 0f);
		int color = PaneMods.color(mod.id()) & 0xFFFFFF;
		PaneUi.pushHover(c, "mod." + mod.id(), s.hovering(x, y, w, h), x, y, w, h);
		PaneUi.rrect(c, x, y, w, h, 7f, PaneUi.fade(0x40FFFFFF, 0.3f + 0.35f * hv));
		float strength = on ? 0.62f : 0.32f + 0.14f * hv;
		fadeRight(c, x + h, y, (w - h) * (on ? 0.92f : 0.75f), h, color, strength);
		modTile(c, tr, mod, x, y, h, 7f, false);
		float room = w - h - 12f - tools;
		String feature = PaneDupes.feature(mod);
		String under = gone ? "Removed when you close the game"
			: feature != null ? "Pane has this  -  " + mod.version() : mod.version();
		PaneUi.text(c, tr, s.fit(tr, mod.name(), room, 0.9f), x + h + 7f, y + 5f, PaneUi.TEXT, 0.9f, on, false);
		PaneUi.text(c, tr, s.fit(tr, under, room, 0.7f), x + h + 7f, y + 18f,
			gone ? PaneUi.RED : feature != null ? PaneUi.YELLOW
				: PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on ? 0.6f : 0f), 0.7f, false, false);
		if (on) {
			PaneUi.rrectBorder(c, x, y, w, h, 7f, 1.2f * PaneUi.px, 0xFF000000 | color);
		}
		float bx = x + w - 27f;
		// 0 = bin, 1 = undo; the button turns from one into the other
		float undo = PaneAnim.glide("pane.mod.undo." + mod.id(), gone ? 1f : 0f);
		if (trash) {
			toolButton(c, "pane.mod.trash." + mod.id(), bx, y + 4f, trashIn, PaneRender.lerp(0xC09E3B36, 0xC03E7A4A, undo),
				() -> delete(mod), (d, cx, cy, hot) -> {
					float a = PaneUi.alpha;
					if (undo > 0.02f) {
						PaneUi.alpha = a * undo;
						d.getMatrices().pushMatrix();
						d.getMatrices().translate(cx, cy);
						d.getMatrices().rotate((1f - undo) * 2.6f - 0.6f * hot);
						d.getMatrices().scale(0.4f + 0.6f * undo, 0.4f + 0.6f * undo);
						PaneUi.vector(d, "undo", 0f, 0f, 11f, PaneUi.TEXT);
						d.getMatrices().popMatrix();
					}
					if (undo < 0.98f) {
						PaneUi.alpha = a * (1f - undo);
						d.getMatrices().pushMatrix();
						d.getMatrices().translate(cx, cy);
						d.getMatrices().rotate(-undo * 2.6f);
						d.getMatrices().scale(1f - 0.6f * undo, 1f - 0.6f * undo);
						d.getMatrices().translate(-cx, -cy);
						// the lid lifts and tilts under the mouse
						float lift = 1.8f * hot;
						PaneUi.line(d, cx - 5f, cy - 3.5f - lift, cx + 5f, cy - 3.5f - lift - 1.2f * hot, 1.3f, PaneUi.TEXT);
						PaneUi.line(d, cx - 1.5f, cy - 5.5f - lift, cx + 1.5f, cy - 5.5f - lift - 0.4f * hot, 1.3f,
							PaneUi.TEXT);
						PaneUi.rrectBorder(d, cx - 3.8f, cy - 2f, 7.6f, 8f, 1.6f, 1.2f * PaneUi.px, PaneUi.TEXT);
						PaneUi.line(d, cx - 1.3f, cy, cx - 1.3f, cy + 3.5f, 0.9f, PaneUi.TEXT);
						PaneUi.line(d, cx + 1.3f, cy, cx + 1.3f, cy + 3.5f, 0.9f, PaneUi.TEXT);
						d.getMatrices().popMatrix();
					}
					PaneUi.alpha = a;
				});
			bx -= 25f;
		}
		if (gear) {
			toolButton(c, "pane.mod.gear." + mod.id(), bx, y + 4f, reveal, PaneUi.fade(PaneUi.accent(), 0.85f),
				() -> openConfig(mod), (d, cx, cy, hot) -> {
					// the gear turns under the mouse
					d.getMatrices().pushMatrix();
					d.getMatrices().translate(cx, cy);
					d.getMatrices().rotate(1.1f * hot);
					PaneUi.iconGear(d, 0f, 0f, PaneUi.TEXT);
					d.getMatrices().popMatrix();
				});
		}
		PaneUi.popHover(c);
	}

	private interface ToolPainter {
		void paint(DrawContext c, float cx, float cy, float hot);
	}

	/** A button that slides in, grows with a bounce and squeezes on press, like the refresh button of Skins. */
	private void toolButton(DrawContext c, String id, float x, float y, float in, int fill, Runnable action,
			ToolPainter painter) {
		float hot = s.area(id, x, y, 20f, 20f, in > 0.6f ? action : null, null);
		float g = s.grow(id, x, y, 20f, 20f);
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * in;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - in) * 10f, 0f);
		PaneUi.rrect(c, x - g, y - g, 20f + 2f * g, 20f + 2f * g, 6f + g, 0xD0222633);
		PaneUi.rrect(c, x - g, y - g, 20f + 2f * g, 20f + 2f * g, 6f + g, PaneUi.fade(fill, hot));
		PaneUi.iconScale = 1f + 0.22f * hot;
		painter.paint(c, x + 10f, y + 10f, hot);
		PaneUi.iconScale = 1f;
		c.getMatrices().popMatrix();
		PaneUi.alpha = alpha;
	}

	private void delete(PaneMods.Info mod) {
		if (PaneRemover.queued(mod.id())) {
			PaneRemover.undo(mod.id());
			s.say(mod.name() + " stays");
			return;
		}
		String problem = PaneRemover.remove(mod.id());
		s.say(problem != null ? problem : mod.name() + " is removed when you close the game");
	}

	private void openConfig(PaneMods.Info mod) {
		if (PaneOpenFx.busy()) {
			return;
		}
		if (mod.id().equals("pane")) {
			PaneOpenFx.start(mod.name(), s.mx, s.my, s::openPaneSettings);
			return;
		}
		Screen screen = PaneMods.config(mod.id(), s);
		if (screen != null) {
			PaneOpenFx.start(mod.name(), s.mx, s.my, () -> MinecraftClient.getInstance().setScreen(screen));
		} else {
			s.say("Could not open these settings");
		}
	}

	/** A sideways gradient from the colour to nothing, drawn as thin strips. */
	private void fadeRight(DrawContext c, float x, float y, float w, float h, int rgb, float strength) {
		int steps = 32;
		for (int i = 0; i < steps; i++) {
			float left = x + w * i / steps;
			float rest = 1f - (i + 0.5f) / steps;
			PaneUi.rrect(c, left, y, x + w * (i + 1) / steps - left, h, 0f,
				((int) (255 * strength * rest) << 24) | rgb);
		}
	}

	private void modTile(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float size, float radius,
			boolean all) {
		PaneImages.Tex tile = PaneMods.tile(mod.id(),
			Math.max(8, Math.round(size * PaneUi.px)), Math.round(radius * PaneUi.px), all);
		if (tile != null) {
			tile.draw(c, x, y, size, size);
			return;
		}
		PaneUi.rrect(c, x, y, size, size, radius, PaneUi.fade(PaneUi.accent(), 0.55f));
		s.centered(c, tr, mod.name().isEmpty() ? "?" : mod.name().substring(0, 1), x + size / 2f, y + size / 2f - 4.5f,
			PaneUi.TEXT, 1f, true);
	}

	private void modDetails(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float w, float h) {
		int color = PaneMods.color(mod.id()) & 0xFFFFFF;
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.FIELD);
		// header: fades downwards, following the rounded top corners
		float head = 62f;
		PaneUi.topFade(c, x, y, w, head, 10f, 0xAA000000 | color);
		float icon = 40f;
		modTile(c, tr, mod, x + 9f, y + 10f, icon, 9f, true);
		float tx = x + 9f + icon + 9f;
		float tw = x + w - 8f - tx;
		PaneUi.text(c, tr, s.fit(tr, mod.name(), tw, 1.15f), tx, y + 17f, PaneUi.TEXT, 1.15f, true, false);
		PaneUi.text(c, tr, s.fit(tr, mod.authors().isEmpty() ? "Unknown author" : "by " + mod.authors(), tw, 0.75f), tx,
			y + 34f, PaneUi.TEXT, 0.75f, false, false);

		float cx = chip(c, tr, s.fit(tr, mod.version(), w * 0.5f, 0.7f), x + 9f, y + 60f);
		cx = chip(c, tr, mod.library() ? "Library" : "Mod", cx, y + 60f);
		if (PaneUi.width(tr, mod.id(), 0.7f, false) + 12f < x + w - 9f - cx) {
			chip(c, tr, mod.id(), cx, y + 60f);
		}

		float ty = y + 79f;
		String has = PaneDupes.feature(mod);
		if (has != null) {
			StringBuilder part = new StringBuilder();
			for (String word : ("Pane has this: " + has).split(" ")) {
				if (part.length() > 0 && PaneUi.width(tr, part + " " + word, 0.75f, false) > w - 18f) {
					PaneUi.text(c, tr, part.toString(), x + 9f, ty, PaneUi.YELLOW, 0.75f, false, false);
					ty += 10f;
					part.setLength(0);
				}
				part.append(part.length() > 0 ? " " : "").append(word);
			}
			PaneUi.text(c, tr, part.toString(), x + 9f, ty, PaneUi.YELLOW, 0.75f, false, false);
			ty += 13f;
		}
		List<PaneModExtras.Link> links = PaneModExtras.links(mod.id());
		PaneModExtras.Update newer = PaneModExtras.update(mod.id());
		int rows = linkRows(tr, links, w);
		float linkTop = y + h - 34f - rows * 15f;
		float max = linkTop - (newer != null ? 31f : 13f);
		String description = mod.description().isBlank() ? "No description." : mod.description();
		StringBuilder line = new StringBuilder();
		for (String word : description.split("\\s+")) {
			if (line.length() > 0 && PaneUi.width(tr, line + " " + word, 0.8f, false) > w - 18f) {
				if (ty + 11f > max) {
					line.append("...");
					break;
				}
				PaneUi.text(c, tr, line.toString(), x + 9f, ty, PaneUi.TEXT_DIM, 0.8f, false, false);
				ty += 11f;
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		if (ty <= max) {
			PaneUi.text(c, tr, s.fit(tr, line.toString(), w - 18f, 0.8f), x + 9f, ty, PaneUi.TEXT_DIM, 0.8f, false, false);
		}

		if (newer != null) {
			float uy = linkTop - 18f;
			float hv = s.area("pane.mods.newer", x + 8f, uy, w - 16f, 15f, () -> {
				if (newer.url() == null) {
					PaneBrowserScreen.open(s, PaneStore.Kind.MOD, PaneJars.modsDir());
				} else {
					Util.getOperatingSystem().open(URI.create(newer.url()));
				}
			}, null);
			PaneUi.rrect(c, x + 8f, uy, w - 16f, 15f, 7f, PaneUi.fade(0xFF3E9B4F, 0.75f + 0.25f * hv));
			s.centered(c, tr, s.fit(tr, newer.message(), w - 28f, 0.75f), x + w / 2f, uy + 7.5f - 3.9f * 0.75f,
				0xFFFFFFFF, 0.75f, true);
		}
		float lx = x + 9f;
		float ly = linkTop;
		for (int i = 0; i < links.size(); i++) {
			PaneModExtras.Link link = links.get(i);
			float need = PaneUi.width(tr, link.label(), 0.7f, false) + 10f;
			if (lx > x + 9f && lx + need > x + w - 9f) {
				lx = x + 9f;
				ly += 15f;
			}
			float hv = s.area("pane.mods.link." + i, lx, ly, need, 12f,
				() -> Util.getOperatingSystem().open(URI.create(link.url())), null);
			PaneUi.rrect(c, lx, ly, need, 12f, 6f, PaneUi.fade(PaneUi.accent(), 0.3f + 0.5f * hv));
			PaneUi.text(c, tr, link.label(), lx + 5f, ly + 3f, PaneUi.TEXT, 0.7f, false, false);
			lx += need + 4f;
		}
		String site = PaneMods.website(mod.id());
		float by = y + h - 30f;
		float bw = w - 16f - (site != null ? 28f : 0f);
		settingsButton(c, tr, mod, x + 8f, by, bw);
		if (site != null) {
			float g = s.grow("pane.mods.web.bg", x + w - 30f, by, 22f, 22f);
			PaneUi.rrect(c, x + w - 30f - g, by - g, 22f + 2f * g, 22f + 2f * g, 7f + g, PaneUi.FIELD);
			s.iconButton(c, "pane.mods.web", x + w - 30f, by, 22f, () -> Util.getOperatingSystem().open(URI.create(site)), null,
				(d, ix, iy, col) -> PaneUi.iconGlobe(d, ix, iy, 6f, col), PaneUi.TEXT);
		}
	}

	private static int linkRows(TextRenderer tr, List<PaneModExtras.Link> links, float w) {
		int rows = links.isEmpty() ? 0 : 1;
		float across = 0f;
		for (PaneModExtras.Link link : links) {
			float need = PaneUi.width(tr, link.label(), 0.7f, false) + 10f;
			if (across > 0f && across + need > w - 18f) {
				rows++;
				across = 0f;
			}
			across += need + 4f;
		}
		return rows;
	}

	private float chip(DrawContext c, TextRenderer tr, String label, float x, float y) {
		float w = PaneUi.width(tr, label, 0.7f, false) + 10f;
		PaneUi.rrect(c, x, y, w, 12f, 6f, 0x26FFFFFF);
		PaneUi.text(c, tr, label, x + 5f, y + 3f, PaneUi.TEXT, 0.7f, false, false);
		return x + w + 4f;
	}

	/** A gear and "Open settings" when there is something to open; otherwise a dead button that says why not. */
	private void settingsButton(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float w) {
		boolean has = PaneMods.hasConfig(mod.id(), s);
		String label = has ? "Open settings"
			: !PaneMods.modMenu() ? "Needs Mod Menu" : mod.library() ? "Library: no settings" : "No settings";
		float hv = has ? s.area("pane.mods.config", x, y, w, 22f, () -> openConfig(mod), null) : 0f;
		if (has) {
			float g = s.grow("pane.mods.config", x, y, w, 22f);
			PaneUi.rrect(c, x - g, y - g, w + 2f * g, 22f + 2f * g, 7f + g,
				PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.14f * hv));
		} else {
			PaneUi.rrect(c, x, y, w, 22f, 7f, 0x14FFFFFF);
			PaneUi.rrectBorder(c, x, y, w, 22f, 7f, 1f, 0x2AFFFFFF);
		}
		int col = has ? 0xFFFFFFFF : PaneUi.TEXT_DIM;
		label = s.fit(tr, label, w - 24f, 0.9f);
		float total = 17f + PaneUi.width(tr, label, 0.9f, has);
		float left = x + (w - total) / 2f;
		PaneUi.iconScale = 1f + 0.2f * hv;
		PaneUi.iconGear(c, left + 5f, y + 11f, col);
		PaneUi.iconScale = 1f;
		if (!has) {
			// struck through: there is no gear to turn here
			PaneUi.line(c, left - 1f, y + 17f, left + 11f, y + 5f, 1.4f, PaneUi.RED);
		}
		PaneUi.text(c, tr, label, left + 17f, y + 6.5f, col, 0.9f, has, false);
	}
}
