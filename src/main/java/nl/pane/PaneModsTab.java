package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.Util;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;


/** The Mods tab of the main menu: our own client mods, and everything that is installed. */
final class PaneModsTab {
	private final PaneTitleScreen s;
	private boolean installedMods;
	private boolean showLibraries;
	private String selectedMod;
	private long detailAt;
	private String selectedClient = "layers";
	private final PaneScroll clientScroll = new PaneScroll();
	private float listRight;
	private float settingsHeight;
	/** The key row that waits for a key, or null. */
	private String binding;

	PaneModsTab(PaneTitleScreen screen) {
		this.s = screen;
	}

	void draw(DrawContext c, TextRenderer tr) {
		float[] r = s.panel(c, tr, "Mods");
		s.choice(c, tr, "pane.mods.tab", new String[] {"Client mods", "Installed"}, installedMods ? 1 : 0, r[0] + 10f,
			r[1] + 28f, 70f, i -> {
				if (installedMods != (i == 1)) {
					installedMods = i == 1;
					s.changeContent(i == 1 ? 1 : -1);
					s.listScroll.reset();
					binding = null;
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

	/** One of our own mods: a card on the left, its own settings on the right. */
	private record Client(String id, String name, BooleanSupplier on, Runnable flip, PaneHud.Mod hud) {
	}

	private static List<Client> clients() {
		PaneConfig cfg = PaneConfig.get();
		List<Client> list = new ArrayList<>();
		list.add(new Client("layers", "3D Skin Layers", () -> cfg.skinLayers, () -> cfg.skinLayers = !cfg.skinLayers,
			null));
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			list.add(new Client("hud." + m.name(), m.label, () -> PaneHud.state(m).on,
				() -> PaneHud.state(m).on = !PaneHud.state(m).on, m));
		}
		list.add(new Client("zoom", "Zoom", () -> cfg.zoom, () -> cfg.zoom = !cfg.zoom, null));
		list.add(new Client("fullbright", "Fullbright", () -> cfg.fullbright, () -> cfg.fullbright = !cfg.fullbright,
			null));
		// not a mod of its own, so there is nothing to switch
		list.add(new Client("editor", "HUD editor", null, null, null));
		return list;
	}

	private void select(String id) {
		if (!id.equals(selectedClient)) {
			selectedClient = id;
			binding = null;
			s.listScroll.reset();
		}
	}

	private void clientPanel(DrawContext c, TextRenderer tr, float[] r) {
		float top = r[1] + 54f;
		float view = r[1] + r[3] - 6f - top;
		float listW = Math.max(160f, r[2] * 0.42f);
		float x = r[0] + 10f;
		listRight = r[0] + listW;
		List<Client> list = clients();
		Client picked = list.stream().filter(m -> m.id().equals(selectedClient)).findFirst().orElse(list.get(0));

		s.beginContent(c, r[0] + 1f, top, listW - 2f, view);
		clientScroll.update(list.size() * 38f, view, s.dt);
		s.beginList(c, r[0] + 6f, top, listW - 12f, view);
		for (int i = 0; i < list.size(); i++) {
			float y = top + i * 38f + 1f - clientScroll.pos;
			if (y + 34f < top || y > top + view) {
				continue;
			}
			clientCard(c, tr, list.get(i), x, y, listW - 20f, list.get(i) == picked);
		}
		s.endList(c);
		s.scrollBar(c, clientScroll, r[0] + listW - 8f, top, view);
		s.endContent(c);

		// settings of the selected mod; its own clip, so the rounded top stays whole
		float sx = r[0] + listW + 2f;
		float sw = r[2] - listW - 10f;
		s.beginContent(c, sx, r[1] + 8f, sw, r[3] - 16f);
		PaneUi.rrect(c, sx, r[1] + 8f, sw, r[3] - 16f, 10f, PaneUi.FIELD);
		PaneUi.text(c, tr, s.fit(tr, picked.name(), sw - 20f, 1f), sx + 10f, r[1] + 17f, PaneUi.TEXT, 1f, true, false);
		float sview = r[3] - 48f;
		float y0 = r[1] + 34f;
		s.listScroll.update(settingsHeight, sview, s.dt);
		s.beginList(c, sx + 2f, y0, sw - 4f, sview);
		float start = y0 - s.listScroll.pos;
		settingsHeight = settings(c, tr, picked, sx, start, sw) - start;
		s.endList(c);
		s.scrollBar(c, s.listScroll, sx + sw - 5f, y0, sview);
		s.endContent(c);
	}

	private void clientCard(DrawContext c, TextRenderer tr, Client mod, float x, float y, float w, boolean picked) {
		float hv = s.area("pane.client." + mod.id(), x, y, w, 34f, () -> select(mod.id()), null);
		float g = PaneAnim.spring(("pane.client.grow." + mod.id()).intern(), hv * 1.6f);
		boolean on = mod.on() == null || mod.on().getAsBoolean();
		int accent = PaneUi.accent();
		PaneUi.rrect(c, x - g, y - g, w + 2f * g, 34f + 2f * g, 9f + g,
			PaneUi.fade(0x40FFFFFF, (picked ? 0.75f : 0.4f) + 0.45f * hv));
		PaneUi.rrect(c, x - g, y - g, w + 2f * g, 34f + 2f * g, 9f + g, PaneUi.fade(accent, 0.14f * hv));
		if (picked || hv > 0.02f) {
			PaneUi.rrectBorder(c, x - g, y - g, w + 2f * g, 34f + 2f * g, 9f + g, PaneUi.px,
				PaneUi.fade(accent, picked ? 0.9f : 0.7f * hv));
		}
		// icon tile: lights up and lifts under the mouse
		float lift = 1.2f * hv;
		PaneUi.rrect(c, x + 6f, y + 7f - lift, 20f, 20f, 6f,
			on ? PaneUi.fade(accent, 0.35f + 0.35f * hv) : PaneUi.fade(0x40FFFFFF, 0.5f + 0.5f * hv));
		int ink = on ? PaneUi.TEXT : PaneUi.TEXT_DIM;
		if (mod.hud() != null) {
			PaneHud.icon(c, mod.hud(), x + 16f, y + 17f - lift, ink);
		} else {
			s.centered(c, tr, mod.name().substring(0, 1), x + 16f, y + 12.5f - lift, ink, 1f, true);
		}
		float tx0 = x + 32f + 2f * hv;
		PaneUi.text(c, tr, s.fit(tr, mod.name(), w - 66f, 0.9f), tx0, y + 7f, PaneUi.TEXT, 0.9f, true, false);
		String state = mod.on() == null ? "Keys & editor" : mod.on().getAsBoolean() ? "On" : "Off";
		PaneUi.text(c, tr, state, tx0, y + 21f, PaneUi.TEXT_DIM, 0.72f, false, false);
		if (mod.on() != null) {
			float tx = x + w - 30f;
			float sv = s.area("pane.client." + mod.id() + ".on", tx - 4f, y + 6f, 30f, 22f, () -> {
				mod.flip().run();
				PaneConfig.save();
			}, null);
			// a halo that says: this part switches, the rest of the card opens the settings
			PaneUi.rrect(c, tx - 3f * sv, y + 11.5f - 3f * sv, 22f + 6f * sv, 11f + 6f * sv, 5.5f + 3f * sv,
				PaneUi.fade(mod.on().getAsBoolean() ? accent : 0xFFFFFFFF, 0.28f * sv));
			s.toggle(c, "pane.client." + mod.id() + ".knob", tx, y + 11.5f, mod.on().getAsBoolean());
		}
	}

	/** A key setting: click, then press a key. Delete means no key. */
	private float keyRow(DrawContext c, TextRenderer tr, String target, int key, float sx, float y, float sw) {
		boolean waiting = target.equals(binding);
		y = s.settingButton(c, tr, "pane.key." + target, "Key", waiting ? "Press a key..." : PaneKeys.name(key), sx, y,
			sw, () -> binding = target);
		return waiting ? note(c, tr, "Del clears, Esc keeps the old one.", sx, y, sw) : y;
	}

	/** The rows of the picked mod; returns where they end. */
	private float settings(DrawContext c, TextRenderer tr, Client mod, float sx, float y, float sw) {
		PaneConfig cfg = PaneConfig.get();
		if (mod.hud() != null) {
			return hudSettings(c, tr, mod.hud(), sx, y, sw);
		}
		switch (mod.id()) {
			case "layers" -> {
				y = s.settingSlider(c, tr, "pane.layers.depth", "Thickness", Math.round(cfg.layersDepth * 100) + "%", sx,
					y, sw, cfg.layersDepth - 1f, v -> cfg.layersDepth = 1f + Math.round(v * 10f) / 10f);
				y = s.settingSlider(c, tr, "pane.layers.range", "Distance", cfg.layersDistance + " blocks", sx, y, sw,
					(cfg.layersDistance - 8) / 56f, v -> cfg.layersDistance = 8 + Math.round(v * 56f));
				y = s.settingSwitch(c, tr, "pane.layers.hat", "Hat", sx, y, sw, cfg.layersHat,
					() -> cfg.layersHat = !cfg.layersHat);
				y = s.settingSwitch(c, tr, "pane.layers.jacket", "Jacket", sx, y, sw, cfg.layersJacket,
					() -> cfg.layersJacket = !cfg.layersJacket);
				y = s.settingSwitch(c, tr, "pane.layers.sleeves", "Sleeves", sx, y, sw, cfg.layersSleeves,
					() -> cfg.layersSleeves = !cfg.layersSleeves);
				y = s.settingSwitch(c, tr, "pane.layers.pants", "Pants", sx, y, sw, cfg.layersPants,
					() -> cfg.layersPants = !cfg.layersPants);
				return keyRow(c, tr, "layers", cfg.layersKey, sx, y, sw);
			}
			case "zoom" -> {
				y = note(c, tr, (cfg.zoomHold ? "Hold" : "Press") + " the key in game, scroll to zoom further.", sx, y, sw);
				y = keyRow(c, tr, "zoom", cfg.zoomKey, sx, y, sw);
				return s.settingButton(c, tr, "pane.zoom.mode", "Key mode", cfg.zoomHold ? "Hold" : "Toggle", sx, y, sw,
					() -> {
						cfg.zoomHold = !cfg.zoomHold;
						PaneConfig.save();
					});
			}
			case "fullbright" -> {
				y = note(c, tr, "Lights up caves and nights. Your own brightness comes back when it goes off.", sx, y, sw);
				y = keyRow(c, tr, "fullbright", cfg.fullbrightKey, sx, y, sw);
				return s.settingButton(c, tr, "pane.fullbright.mode", "Key mode",
					cfg.fullbrightHold ? "Hold" : "Toggle", sx, y, sw, () -> {
						cfg.fullbrightHold = !cfg.fullbrightHold;
						PaneConfig.save();
					});
			}
			default -> {
				y = note(c, tr, "Place and style your HUD. The key switches between playing and editing.", sx, y, sw);
				y = keyRow(c, tr, "editor", cfg.editorKey, sx, y, sw);
				return s.settingButton(c, tr, "pane.editor.open", "HUD editor", "Open", sx, y, sw,
					() -> PaneHudEditor.open(s));
			}
		}
	}

	private float hudSettings(DrawContext c, TextRenderer tr, PaneHud.Mod mod, float sx, float y, float sw) {
		PaneConfig.Hud hud = PaneHud.state(mod);
		String id = "pane.hud." + mod.name();
		float scale = PaneHud.scale(mod);
		y = s.settingSlider(c, tr, id + ".size", "Size", Math.round(scale * 100f) + "%", sx, y, sw, (scale - 0.5f) / 1.5f,
			v -> hud.scale = 0.5f + Math.round(v * 15f) / 10f);
		y = s.settingButton(c, tr, id + ".style", "Style", mod.styles[PaneHud.style(mod)], sx, y, sw, () -> {
			hud.style = (PaneHud.style(mod) + 1) % mod.styles.length;
			PaneConfig.save();
		});
		y = s.settingSwitch(c, tr, id + ".bg", "Background", sx, y, sw, hud.background,
			() -> hud.background = !hud.background);
		int color = Math.floorMod(hud.color, PaneHud.COLOR_NAMES.length);
		y = s.settingButton(c, tr, id + ".color", "Text colour", PaneHud.COLOR_NAMES[color], sx, y, sw, () -> {
			hud.color = (color + 1) % PaneHud.COLOR_NAMES.length;
			PaneConfig.save();
		});
		if (mod == PaneHud.Mod.COORDS) {
			y = s.settingSwitch(c, tr, id + ".facing", "Direction", sx, y, sw, hud.facing, () -> hud.facing = !hud.facing);
			y = s.settingSwitch(c, tr, id + ".biome", "Biome", sx, y, sw, hud.biome, () -> hud.biome = !hud.biome);
		}
		y = keyRow(c, tr, mod.name(), hud.key, sx, y, sw);
		y = s.settingButton(c, tr, id + ".mode", "Key mode", hud.hold ? "Hold" : "Toggle", sx, y, sw, () -> {
			hud.hold = !hud.hold;
			PaneConfig.save();
		});
		return s.settingButton(c, tr, id + ".move", "Position", "Edit HUD", sx, y, sw, () -> PaneHudEditor.open(s));
	}

	/** A few lines of explanation, wrapped to the card. */
	private float note(DrawContext c, TextRenderer tr, String text, float sx, float y, float sw) {
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() > 0 && PaneUi.width(tr, line + " " + word, 0.8f, false) > sw - 20f) {
				PaneUi.text(c, tr, line.toString(), sx + 10f, y + 2f, PaneUi.TEXT_DIM, 0.8f, false, false);
				y += 11f;
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		PaneUi.text(c, tr, line.toString(), sx + 10f, y + 2f, PaneUi.TEXT_DIM, 0.8f, false, false);
		return y + 17f;
	}

	/** The wheel over the list of our mods scrolls that list; elsewhere the screen decides. */
	boolean wheel(float x, double amount) {
		if (installedMods || x >= listRight) {
			return false;
		}
		clientScroll.wheel(amount);
		return true;
	}

	/** Takes the key press while one of the key rows is waiting for it. */
	boolean keyPressed(KeyInput input) {
		if (binding == null || installedMods) {
			return false;
		}
		PaneConfig cfg = PaneConfig.get();
		int key = input.key();
		switch (binding) {
			case "zoom" -> cfg.zoomKey = PaneKeys.picked(key, cfg.zoomKey);
			case "fullbright" -> cfg.fullbrightKey = PaneKeys.picked(key, cfg.fullbrightKey);
			case "layers" -> cfg.layersKey = PaneKeys.picked(key, cfg.layersKey);
			case "editor" -> cfg.editorKey = PaneKeys.picked(key, cfg.editorKey);
			default -> {
				PaneConfig.Hud hud = PaneHud.state(PaneHud.Mod.valueOf(binding));
				hud.key = PaneKeys.picked(key, hud.key);
			}
		}
		binding = null;
		PaneConfig.save();
		return true;
	}

	private void installedPanel(DrawContext c, TextRenderer tr, float[] r) {
		List<PaneMods.Info> mods = PaneMods.list().stream().filter(m -> showLibraries || !m.library()).toList();
		float listW = Math.max(242f, r[2] * 0.5f);
		float top = r[1] + 54f;
		float view = r[1] + r[3] - 6f - top;
		float bx = r[0] + 188f;
		float bv = s.area("pane.mods.libs", bx, r[1] + 30f, 52f, 16f, () -> {
			showLibraries = !showLibraries;
			s.listScroll.reset();
		}, null);
		PaneUi.rrect(c, bx, r[1] + 30f, 52f, 16f, 8f,
			showLibraries ? PaneUi.fade(PaneUi.accent(), 0.5f) : PaneUi.fade(0x30FFFFFF, 0.5f + 0.5f * bv));
		s.centered(c, tr, "Libraries", bx + 26f, r[1] + 34f, PaneUi.TEXT, 0.75f, false);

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
		float reveal = PaneAnim.approach(("pane.mod.tools." + mod.id()).intern(), over ? 1f : 0f, 16f);
		boolean gear = over && PaneMods.hasConfig(mod.id(), s);
		boolean trash = gone || over && PaneRemover.jar(mod.id()) != null;
		// room the buttons take from the text
		float tools = (gear ? 20f : 0f) + (trash ? 20f : 0f);
		int color = PaneMods.color(mod.id()) & 0xFFFFFF;
		PaneUi.rrect(c, x, y, w, h, 7f, PaneUi.fade(0x40FFFFFF, 0.3f + 0.35f * hv));
		float strength = on ? 0.62f : 0.32f + 0.14f * hv;
		fadeRight(c, x + h, y, (w - h) * (on ? 0.92f : 0.75f), h, color, strength);
		modTile(c, tr, mod, x, y, h, 7f, false);
		float nudge = 2f * hv;
		float room = w - h - 12f - tools;
		String feature = PaneDupes.feature(mod);
		String under = gone ? "Removed when you close the game"
			: feature != null ? mod.version() + "  -  Pane has this" : mod.version();
		PaneUi.text(c, tr, s.fit(tr, mod.name(), room, 0.9f), x + h + 7f + nudge, y + 5f, PaneUi.TEXT, 0.9f, on, false);
		PaneUi.text(c, tr, s.fit(tr, under, room, 0.7f), x + h + 7f + nudge, y + 18f,
			gone ? PaneUi.RED : feature != null ? PaneUi.YELLOW
				: PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on ? 0.6f : 0f), 0.7f, false, false);
		if (on) {
			PaneUi.rrectBorder(c, x, y, w, h, 7f, 1.2f * PaneUi.px, 0xFF000000 | color);
		}
		float bx = x + w - 23f;
		if (trash) {
			float hot = s.area("pane.mod.trash." + mod.id(), bx, y + 4f, 20f, 20f, () -> delete(mod), null);
			PaneUi.rrect(c, bx, y + 4f, 20f, 20f, 6f, PaneRender.lerp(0xD0222633, 0xF0B03A46, hot));
			float cx = bx + 10f;
			float cy = y + 14f;
			if (gone) {
				// an arrow back: undo
				PaneUi.line(c, cx - 4f, cy - 1f, cx + 4f, cy - 1f, 1.3f, PaneUi.TEXT);
				PaneUi.line(c, cx - 4f, cy - 1f, cx - 1f, cy - 4f, 1.3f, PaneUi.TEXT);
				PaneUi.line(c, cx - 4f, cy - 1f, cx - 1f, cy + 2f, 1.3f, PaneUi.TEXT);
				PaneUi.line(c, cx + 4f, cy - 1f, cx + 4f, cy + 4f, 1.3f, PaneUi.TEXT);
			} else {
				PaneUi.rrect(c, cx - 5f, cy - 4f, 10f, 1.4f, 0.7f, PaneUi.TEXT);
				PaneUi.rrect(c, cx - 1.8f, cy - 6f, 3.6f, 1.4f, 0.7f, PaneUi.TEXT);
				PaneUi.rrectBorder(c, cx - 3.6f, cy - 2f, 7.2f, 8f, 1.6f, 1.2f * PaneUi.px, PaneUi.TEXT);
			}
			bx -= 21f;
		}
		if (gear) {
			float hot = s.area("pane.mod.gear." + mod.id(), bx, y + 4f, 20f, 20f, () -> openConfig(mod), null);
			PaneUi.rrect(c, bx, y + 4f, 20f, 20f, 6f,
				PaneRender.lerp(0xD0222633, PaneUi.accent(), hot));
			PaneUi.iconScale = 0.9f + 0.15f * hot + 0.1f * reveal;
			PaneUi.iconGear(c, bx + 10f, y + 14f, PaneUi.TEXT);
			PaneUi.iconScale = 1f;
		}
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
		if (mod.id().equals("pane")) {
			s.openPaneSettings();
			return;
		}
		Screen screen = PaneMods.config(mod.id(), s);
		if (screen != null) {
			MinecraftClient.getInstance().setScreen(screen);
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

	/** The card of the picked mod: a header in the icon's colour, the facts, and the settings button. */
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
		float max = y + h - 46f;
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
