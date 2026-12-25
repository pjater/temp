package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Util;
import java.net.URI;
import java.util.List;

/** The Mods tab of the main menu: our own client mods, and everything that is installed. */
final class PaneModsTab {
	private final PaneTitleScreen s;
	private boolean installedMods;
	private boolean showLibraries;
	private String selectedMod;
	private long detailAt;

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
				}
			});
		if (!installedMods) {
			clientPanel(c, tr, r);
		} else {
			installedPanel(c, tr, r);
		}
		PaneUi.alpha = 1f;
	}

	private void clientPanel(DrawContext c, TextRenderer tr, float[] r) {
		PaneConfig cfg = PaneConfig.get();
		float top = r[1] + 54f;
		float listW = Math.max(160f, r[2] * 0.42f);
		float x = r[0] + 10f;
		s.beginContent(c, r[0] + 1f, r[1] + 50f, listW - 2f, r[3] - 51f);
		float hv = s.area("pane.client.layers", x, top, listW - 16f, 38f, () -> { }, null);
		PaneUi.rrect(c, x, top, listW - 16f, 38f, 9f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.35f * hv));
		PaneUi.rrectBorder(c, x, top, listW - 16f, 38f, 9f, 1f, PaneUi.fade(PaneUi.accent(), 0.8f));
		PaneUi.text(c, tr, s.fit(tr, "3D Skin Layers", listW - 56f, 1f), x + 9f, top + 9f, PaneUi.TEXT, 1f, true, false);
		PaneUi.text(c, tr, cfg.skinLayers ? "On" : "Off", x + 9f, top + 23f, PaneUi.TEXT_DIM, 0.8f, false, false);
		float tx = x + listW - 46f;
		s.area("pane.client.layers.on", tx - 4f, top + 8f, 30f, 22f, () -> {
			cfg.skinLayers = !cfg.skinLayers;
			PaneConfig.save();
		}, null);
		s.toggle(c, "pane.client.layers.knob", tx, top + 13.5f, cfg.skinLayers);

		float qy = top + 44f;
		float qh = s.area("pane.client.quick", x, qy, listW - 16f, 38f,
			() -> MinecraftClient.getInstance().setScreen(new PaneQuickScreen(s)), null);
		PaneUi.rrect(c, x, qy, listW - 16f, 38f, 9f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.35f * qh));
		PaneUi.text(c, tr, s.fit(tr, "HUD & gameplay", listW - 34f, 1f), x + 9f, qy + 9f, PaneUi.TEXT, 1f, true, false);
		PaneUi.text(c, tr, s.fit(tr, "In game: quick menu key", listW - 34f, 0.8f), x + 9f, qy + 23f, PaneUi.TEXT_DIM, 0.8f,
			false, false);

		s.endContent(c);

		// settings of the selected mod; its own clip, so the rounded top stays whole
		float sx = r[0] + listW + 2f;
		float sw = r[2] - listW - 10f;
		s.beginContent(c, sx, r[1] + 8f, sw, r[3] - 16f);
		PaneUi.rrect(c, sx, r[1] + 8f, sw, r[3] - 16f, 10f, PaneUi.FIELD);
		PaneUi.text(c, tr, "Settings", sx + 10f, r[1] + 17f, PaneUi.TEXT, 1f, true, false);
		float view = r[3] - 48f;
		float y0 = r[1] + 34f;
		s.listScroll.update(6 * 20f, view, s.dt);
		s.beginList(c, sx + 2f, y0, sw - 4f, view);
		float y = y0 - s.listScroll.pos;
		y = s.settingSlider(c, tr, "pane.layers.depth", "Thickness", Math.round(cfg.layersDepth * 100) + "%", sx, y, sw,
			cfg.layersDepth - 1f, v -> cfg.layersDepth = 1f + Math.round(v * 10f) / 10f);
		y = s.settingSlider(c, tr, "pane.layers.range", "Distance", cfg.layersDistance + " blocks", sx, y, sw,
			(cfg.layersDistance - 8) / 56f, v -> cfg.layersDistance = 8 + Math.round(v * 56f));
		y = s.settingSwitch(c, tr, "pane.layers.hat", "Hat", sx, y, sw, cfg.layersHat, () -> cfg.layersHat = !cfg.layersHat);
		y = s.settingSwitch(c, tr, "pane.layers.jacket", "Jacket", sx, y, sw, cfg.layersJacket,
			() -> cfg.layersJacket = !cfg.layersJacket);
		y = s.settingSwitch(c, tr, "pane.layers.sleeves", "Sleeves", sx, y, sw, cfg.layersSleeves,
			() -> cfg.layersSleeves = !cfg.layersSleeves);
		s.settingSwitch(c, tr, "pane.layers.pants", "Pants", sx, y, sw, cfg.layersPants,
			() -> cfg.layersPants = !cfg.layersPants);
		s.endList(c);
		s.scrollBar(c, s.listScroll, sx + sw - 5f, y0, view);
		s.endContent(c);
	}

	private void installedPanel(DrawContext c, TextRenderer tr, float[] r) {
		List<PaneMods.Info> mods = PaneMods.list().stream().filter(m -> showLibraries || !m.library()).toList();
		float listW = Math.max(150f, r[2] * 0.5f);
		float top = r[1] + 54f;
		float view = r[1] + r[3] - 6f - top;
		float bx = r[0] + 166f;
		float bv = s.area("pane.mods.libs", bx, r[1] + 30f, 58f, 16f, () -> {
			showLibraries = !showLibraries;
			s.listScroll.reset();
		}, null);
		PaneUi.rrect(c, bx, r[1] + 30f, 58f, 16f, 8f,
			showLibraries ? PaneUi.fade(PaneUi.accent(), 0.5f) : PaneUi.fade(0x30FFFFFF, 0.5f + 0.5f * bv));
		s.centered(c, tr, "Libraries", bx + 29f, r[1] + 34f, PaneUi.TEXT, 0.75f, false);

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
		int color = PaneMods.color(mod.id()) & 0xFFFFFF;
		PaneUi.rrect(c, x, y, w, h, 7f, PaneUi.fade(0x40FFFFFF, 0.3f + 0.35f * hv));
		float strength = on ? 0.62f : 0.32f + 0.14f * hv;
		fadeRight(c, x + h, y, (w - h) * (on ? 0.92f : 0.75f), h, color, strength);
		modTile(c, tr, mod, x, y, h, 7f, false);
		float nudge = 2f * hv;
		PaneUi.text(c, tr, s.fit(tr, mod.name(), w - h - 12f, 0.9f), x + h + 7f + nudge, y + 5f, PaneUi.TEXT, 0.9f, on, false);
		PaneUi.text(c, tr, s.fit(tr, mod.version(), w - h - 12f, 0.7f), x + h + 7f + nudge, y + 18f,
			PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on ? 0.6f : 0f), 0.7f, false, false);
		if (on) {
			PaneUi.rrectBorder(c, x, y, w, h, 7f, 1.2f * PaneUi.px, 0xFF000000 | color);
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
		float hv = has ? s.area("pane.mods.config", x, y, w, 22f, () -> {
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
		}, null) : 0f;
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
