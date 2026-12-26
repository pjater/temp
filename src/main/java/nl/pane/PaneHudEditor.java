package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * The HUD editor. It draws nothing behind itself, so the game and the HUDs of other mods stay on screen.
 * Drag to move, scroll to resize, click for settings; the drawer on the left switches mods on and off.
 */
public class PaneHudEditor extends Screen {
	private static final float MARGIN = 4f;
	private static final float SNAP = 6f;
	private static final float DRAWER = 128f;

	private record Hit(float x, float y, float w, float h, Runnable action) {
		boolean has(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private record Button(String label, boolean on, Runnable action) {
	}

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private PaneHud.Mod held;
	private float grabX;
	private float grabY;
	private Float guideX;
	private Float guideY;
	/** The mod whose settings are open, or null. */
	private PaneHud.Mod picked;
	private boolean moved;
	private boolean drawer;
	private boolean binding;

	public PaneHudEditor(Screen parent) {
		super(Text.literal("HUD editor"));
		this.parent = parent;
	}

	/** In a world the editor opens on top of it; otherwise a temporary world is made first. */
	public static void open(Screen parent) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world != null) {
			mc.setScreen(new PaneHudEditor(parent));
		} else {
			PaneEditorWorld.start(parent);
		}
	}

	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		// nothing: no dimming and no blur, everything on your screen stays visible
	}

	private float left(PaneHud.Mod m) {
		return PaneHud.state(m).x * (this.width - PaneHud.width(m));
	}

	private float top(PaneHud.Mod m) {
		return PaneHud.state(m).y * (this.height - PaneHud.height(m));
	}

	private void chip(DrawContext c, String label, boolean on, float x, float y, float w, int mx, int my,
			Runnable action) {
		Hit hit = new Hit(x, y, w, 16f, action);
		float hv = PaneAnim.approach(("hude." + label + (int) x + "." + (int) y).intern(), hit.has(mx, my) ? 1f : 0f,
			18f);
		PaneUi.rrect(c, x - hv, y - hv, w + 2f * hv, 16f + 2f * hv, 6f,
			on ? PaneUi.fade(PaneUi.accent(), 0.65f + 0.3f * hv) : PaneRender.lerp(0xE0222633, 0xF03A4052, hv));
		float nw = PaneUi.width(this.textRenderer, label, 0.75f, false);
		PaneUi.text(c, this.textRenderer, label, x + (w - nw) / 2f, y + 4.5f, PaneUi.TEXT, 0.75f, false, false);
		hits.add(hit);
	}

	private List<Button> settings(PaneHud.Mod mod) {
		PaneConfig.Hud s = PaneHud.state(mod);
		List<Button> out = new ArrayList<>();
		out.add(new Button("Smaller", false, () -> s.scale = Math.max(0.5f, Math.round(s.scale * 10f - 1f) / 10f)));
		out.add(new Button(Math.round(PaneHud.scale(mod) * 100f) + "%", false, () -> s.scale = 1f));
		out.add(new Button("Bigger", false, () -> s.scale = Math.min(2f, Math.round(s.scale * 10f + 1f) / 10f)));
		out.add(new Button(mod.styles[PaneHud.style(mod)], false,
			() -> s.style = (PaneHud.style(mod) + 1) % mod.styles.length));
		out.add(new Button("Background", s.background, () -> s.background = !s.background));
		out.add(new Button(PaneHud.COLOR_NAMES[Math.floorMod(s.color, PaneHud.COLOR_NAMES.length)], false,
			() -> s.color = Math.floorMod(s.color + 1, PaneHud.COLOR_NAMES.length)));
		out.add(new Button(binding ? "Press a key..." : "Key: " + PaneKeys.name(s.key), binding, () -> binding = true));
		out.add(new Button(s.hold ? "Hold" : "Toggle", false, () -> s.hold = !s.hold));
		if (mod == PaneHud.Mod.COORDS) {
			out.add(new Button("Direction", s.facing, () -> s.facing = !s.facing));
			out.add(new Button("Biome", s.biome, () -> s.biome = !s.biome));
		}
		out.add(new Button("Turn off", false, () -> {
			s.on = false;
			picked = null;
		}));
		out.add(new Button("Close", true, () -> picked = null));
		return out;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		PaneUi.px = (float) this.client.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		hits.clear();
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			if (PaneHud.state(m).on) {
				float x = left(m);
				float y = top(m);
				PaneHud.draw(c, m, x, y);
				boolean hot = m == at(mouseX, mouseY);
				PaneUi.rrectBorder(c, x - 1f, y - 1f, PaneHud.width(m) + 2f, PaneHud.height(m) + 2f, 5f,
					PaneUi.px, m == held || m == picked ? PaneUi.accent() : hot ? 0xE0FFFFFF : 0x60FFFFFF);
			}
		}
		if (guideX != null) {
			PaneUi.rrect(c, guideX, 0, 1f, this.height, 0f, PaneUi.accent());
		}
		if (guideY != null) {
			PaneUi.rrect(c, 0, guideY, this.width, 1f, 0f, PaneUi.accent());
		}

		// ---- top: what you can do, and Done
		float open = PaneAnim.openProgress(0f, 320f);
		PaneUi.alpha = open;
		String hint = "Drag to move  -  scroll to resize  -  click for settings  -  right click to hide";
		float tw = PaneUi.width(this.textRenderer, hint, 0.75f, false);
		PaneUi.text(c, this.textRenderer, hint, (this.width - tw) / 2f, 24f - (1f - open) * 10f, PaneUi.TEXT, 0.75f,
			false, true);
		chip(c, "Done", true, this.width / 2f - 30f, 4f - (1f - open) * 20f, 60f, mouseX, mouseY, this::close);

		String cost = String.format(java.util.Locale.ROOT, "HUD draw time: %.2f ms per frame", PaneHud.cost);
		PaneUi.text(c, this.textRenderer, cost, this.width - 4f - PaneUi.width(this.textRenderer, cost, 0.65f, false),
			4f, PaneUi.TEXT_DIM, 0.65f, false, true);

		// ---- the settings of one mod
		if (picked != null) {
			List<Button> buttons = settings(picked);
			float cell = 76f;
			float pw = cell * 3f + 8f;
			float ph = 24f + ((buttons.size() + 2) / 3) * 20f + 4f;
			float px = (this.width - pw) / 2f;
			float py = Math.max(36f, (this.height - ph) / 2f);
			PaneUi.glass(c, px, py, pw, ph, 10f, 0xF0151821, 0x30FFFFFF);
			PaneHud.icon(c, picked, px + 13f, py + 12f, PaneUi.accent());
			PaneUi.text(c, this.textRenderer, picked.label, px + 24f, py + 8f, PaneUi.TEXT, 0.95f, true, false);
			hits.add(new Hit(px, py, pw, ph, () -> {
			}));
			for (int i = 0; i < buttons.size(); i++) {
				Button b = buttons.get(i);
				chip(c, b.label(), b.on(), px + 6f + (i % 3) * cell, py + 24f + (i / 3) * 20f, cell - 4f, mouseX,
					mouseY, b.action());
			}
		}

		drawer(c, mouseX, mouseY);
		PaneUi.alpha = 1f;
	}

	/** The fold-out list of every HUD mod on the left edge. */
	private void drawer(DrawContext c, int mouseX, int mouseY) {
		float p = PaneAnim.approach("hude.drawer".intern(), drawer ? 1f : 0f, 14f);
		PaneHud.Mod[] all = PaneHud.Mod.values();
		float h = all.length * 22f + 26f;
		float y = Math.max(4f, (this.height - h) / 2f);
		float x = -DRAWER - 4f + (DRAWER + 8f) * p;
		if (p > 0.01f) {
			PaneUi.glass(c, x, y, DRAWER, h, 10f, 0xF0151821, 0x30FFFFFF);
			PaneUi.text(c, this.textRenderer, "HUD mods", x + 9f, y + 8f, PaneUi.TEXT, 0.95f, true, false);
			hits.add(new Hit(x, y, DRAWER, h, () -> {
			}));
			for (int i = 0; i < all.length; i++) {
				PaneHud.Mod m = all[i];
				PaneConfig.Hud s = PaneHud.state(m);
				float ry = y + 22f + i * 22f;
				Hit hit = new Hit(x + 4f, ry, DRAWER - 8f, 20f, () -> {
					s.on = !s.on;
					if (!s.on && picked == m) {
						picked = null;
					}
				});
				float hv = PaneAnim.approach(("hude.row." + i).intern(), hit.has(mouseX, mouseY) ? 1f : 0f, 18f);
				PaneUi.rrect(c, x + 4f, ry, DRAWER - 8f, 20f, 6f, PaneUi.fade(0x30FFFFFF, 0.3f + 0.7f * hv));
				PaneHud.icon(c, m, x + 15f, ry + 10f, s.on ? PaneUi.accent() : PaneUi.TEXT_DIM);
				PaneUi.text(c, this.textRenderer, m.label, x + 27f + 2f * hv, ry + 6.5f,
					s.on ? PaneUi.TEXT : PaneUi.TEXT_DIM, 0.8f, false, false);
				float on = PaneAnim.approach(("hude.sw." + i).intern(), s.on ? 1f : 0f, 16f);
				PaneUi.rrect(c, x + DRAWER - 30f, ry + 5f, 20f, 10f, 5f,
					PaneRender.lerp(0xFF3A4052, PaneUi.accent(), on));
				PaneUi.disc(c, x + DRAWER - 25f + 10f * on, ry + 10f, 3.6f, 0xFFFFFFFF);
				hits.add(hit);
			}
		}
		// the tab that folds it out, riding on the edge of the drawer
		float tx = Math.max(0f, x + DRAWER);
		float ty = this.height / 2f - 20f;
		Hit tab = new Hit(tx, ty, 14f, 40f, () -> drawer = !drawer);
		PaneUi.rrect(c, tx, ty, 14f, 40f, 5f, tab.has(mouseX, mouseY) ? PaneUi.accent() : 0xF0222633);
		float dir = drawer ? -1f : 1f;
		PaneUi.line(c, tx + 7f - 2f * dir, ty + 16f, tx + 7f + 2f * dir, ty + 20f, 1.4f, PaneUi.TEXT);
		PaneUi.line(c, tx + 7f + 2f * dir, ty + 20f, tx + 7f - 2f * dir, ty + 24f, 1.4f, PaneUi.TEXT);
		hits.add(tab);
	}

	private PaneHud.Mod at(double x, double y) {
		PaneHud.Mod[] all = PaneHud.Mod.values();
		for (int i = all.length - 1; i >= 0; i--) {
			PaneHud.Mod m = all[i];
			if (PaneHud.state(m).on && x >= left(m) && x < left(m) + PaneHud.width(m) && y >= top(m)
					&& y < top(m) + PaneHud.height(m)) {
				return m;
			}
		}
		return null;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		// the panels lie on top of the mods
		for (int i = hits.size() - 1; i >= 0; i--) {
			if (hits.get(i).has(click.x(), click.y())) {
				if (click.button() == 0) {
					binding = false;
					PaneSound.click(1f);
					hits.get(i).action().run();
					PaneConfig.save();
				}
				return true;
			}
		}
		PaneHud.Mod m = at(click.x(), click.y());
		if (m == null) {
			picked = null;
			binding = false;
			return super.mouseClicked(click, doubled);
		}
		if (click.button() == 1) {
			PaneHud.state(m).on = false;
			picked = null;
			PaneConfig.save();
		} else {
			held = m;
			moved = false;
			grabX = (float) click.x() - left(m);
			grabY = (float) click.y() - top(m);
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		PaneHud.Mod m = at(x, y);
		if (m == null || vertical == 0) {
			return false;
		}
		PaneConfig.Hud s = PaneHud.state(m);
		s.scale = Math.max(0.5f, Math.min(2f, Math.round(s.scale * 10f + (float) Math.signum(vertical)) / 10f));
		PaneSound.slide((s.scale - 0.5f) / 1.5f);
		PaneConfig.save();
		return true;
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (held == null) {
			return super.mouseDragged(click, deltaX, deltaY);
		}
		float w = PaneHud.width(held);
		float h = PaneHud.height(held);
		float x = (float) click.x() - grabX;
		float y = (float) click.y() - grabY;
		// a shaky click is not a drag
		if (!moved && Math.abs(x - left(held)) < 2f && Math.abs(y - top(held)) < 2f) {
			return true;
		}
		moved = true;

		// lines to snap to: {where the mod would start, where the guide is drawn}
		List<float[]> xs = new ArrayList<>();
		List<float[]> ys = new ArrayList<>();
		xs.add(new float[] {MARGIN, MARGIN});
		xs.add(new float[] {this.width - MARGIN - w, this.width - MARGIN});
		xs.add(new float[] {(this.width - w) / 2f, this.width / 2f});
		xs.add(new float[] {0f, 0f});
		xs.add(new float[] {this.width - w, this.width - 1f});
		ys.add(new float[] {MARGIN, MARGIN});
		ys.add(new float[] {this.height - MARGIN - h, this.height - MARGIN});
		ys.add(new float[] {(this.height - h) / 2f, this.height / 2f});
		ys.add(new float[] {0f, 0f});
		ys.add(new float[] {this.height - h, this.height - 1f});
		for (PaneHud.Mod o : PaneHud.Mod.values()) {
			if (o != held && PaneHud.state(o).on) {
				xs.add(new float[] {left(o), left(o)});
				xs.add(new float[] {left(o) + PaneHud.width(o) - w, left(o) + PaneHud.width(o)});
				ys.add(new float[] {top(o), top(o)});
				ys.add(new float[] {top(o) + PaneHud.height(o) + 2f, top(o) + PaneHud.height(o) + 1f});
				ys.add(new float[] {top(o) - h - 2f, top(o) - 1f});
			}
		}
		guideX = null;
		guideY = null;
		float best = SNAP;
		float sx = x;
		for (float[] line : xs) {
			if (Math.abs(x - line[0]) < best) {
				best = Math.abs(x - line[0]);
				sx = line[0];
				guideX = line[1];
			}
		}
		best = SNAP;
		float sy = y;
		for (float[] line : ys) {
			if (Math.abs(y - line[0]) < best) {
				best = Math.abs(y - line[0]);
				sy = line[0];
				guideY = line[1];
			}
		}
		PaneConfig.Hud s = PaneHud.state(held);
		s.x = PaneAnim.clamp01(sx / Math.max(1f, this.width - w));
		s.y = PaneAnim.clamp01(sy / Math.max(1f, this.height - h));
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (held != null) {
			if (!moved) {
				picked = held;
			}
			held = null;
			guideX = null;
			guideY = null;
			PaneConfig.save();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (binding && picked != null) {
			PaneConfig.Hud s = PaneHud.state(picked);
			s.key = PaneKeys.picked(input.key(), s.key);
			binding = false;
			PaneConfig.save();
			return true;
		}
		// the editor key switches back to playing
		if (input.key() == PaneConfig.get().editorKey) {
			close();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		PaneConfig.save();
		if (PaneEditorWorld.active()) {
			PaneEditorWorld.leave();
			this.client.setScreen(null);
		} else {
			this.client.setScreen(parent);
		}
	}
}
