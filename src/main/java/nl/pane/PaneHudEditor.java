package nl.pane;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * The HUD editor. It draws nothing behind itself, so the game stays on screen. Drag to move, scroll to resize,
 * click for settings; the drawer on the left lists the mods. Vanilla parts of the HUD can be dragged too.
 */
public class PaneHudEditor extends Screen {
	private static final float MARGIN = 4f;
	private static final float SNAP = 6f;
	private static final float DRAWER = 132f;
	private static final float PANEL = 210f;
	private static final Gson GSON = new Gson();

	private record Hit(float x, float y, float w, float h, Runnable action) {
		boolean has(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	/** Everything Undo can bring back. */
	private static final class Layout {
		Map<String, PaneConfig.Hud> hud;
		Map<String, float[]> vanilla;
	}

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private final PaneModPanel panel = new PaneModPanel();
	private final Deque<String> history = new ArrayDeque<>();
	private String saved;
	private long changedAt;
	private PaneHud.Mod held;
	private PaneVanilla.Part heldPart;
	private float grabX;
	private float grabY;
	private Float guideX;
	private Float guideY;
	/** The mod whose settings are open, or null. */
	private String picked;
	private boolean panelLeft;
	private boolean moved;
	private boolean drawer = true;
	private boolean down;
	private long frameAt;
	private float panelX;
	private float panelY;
	private float panelH;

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

	// ------------------------------------------------------------------ undo and reset
	private String snapshot() {
		Layout l = new Layout();
		l.hud = new java.util.TreeMap<>(PaneConfig.get().hud);
		l.vanilla = new java.util.TreeMap<>(PaneConfig.get().vanilla);
		l.vanilla.values().removeIf(o -> o[0] == 0f && o[1] == 0f);
		return GSON.toJson(l);
	}

	/** Remembers the state before a change, once the change is finished. */
	private void commit() {
		String now = snapshot();
		if (saved != null && !now.equals(saved)) {
			history.push(saved);
			if (history.size() > 60) {
				history.removeLast();
			}
		}
		saved = now;
	}

	private void undo() {
		commit();
		String back = history.poll();
		if (back == null) {
			return;
		}
		Layout l = GSON.fromJson(back, Layout.class);
		PaneConfig cfg = PaneConfig.get();
		cfg.hud = new java.util.HashMap<>(l.hud);
		cfg.vanilla = new java.util.HashMap<>(l.vanilla);
		saved = back;
		PaneConfig.save();
	}

	/** Every position and size back to the start; what is switched on and how it looks stays. */
	private void reset() {
		commit();
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			PaneConfig.Hud s = PaneHud.state(m);
			s.x = m.startX;
			s.y = m.startY;
			s.scale = 1f;
		}
		PaneConfig.get().vanilla.clear();
		commit();
		PaneConfig.save();
	}

	// ------------------------------------------------------------------ places
	private float left(PaneHud.Mod m) {
		return PaneHud.state(m).x * (this.width - PaneHud.width(m));
	}

	private float top(PaneHud.Mod m) {
		return PaneHud.state(m).y * (this.height - PaneHud.height(m));
	}

	/** {x, y, w, h} of a vanilla part where it stands now. */
	private float[] box(PaneVanilla.Part part) {
		float[] b = PaneVanilla.box(part, this.width, this.height);
		float[] o = PaneVanilla.offset(part);
		b[0] += o[0] * this.width;
		b[1] += o[1] * this.height;
		// health and food ride along with the hotbar
		if (part == PaneVanilla.Part.STATUS) {
			float[] bar = PaneVanilla.offset(PaneVanilla.Part.HOTBAR);
			b[0] += bar[0] * this.width;
			b[1] += bar[1] * this.height;
		}
		return b;
	}

	private PaneVanilla.Part partAt(double x, double y) {
		PaneVanilla.Part best = null;
		float area = Float.MAX_VALUE;
		for (PaneVanilla.Part p : PaneVanilla.Part.values()) {
			float[] b = box(p);
			if (x >= b[0] && x < b[0] + b[2] && y >= b[1] && y < b[1] + b[3] && b[2] * b[3] < area) {
				best = p;
				area = b[2] * b[3];
			}
		}
		return best;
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

	private void pick(String id) {
		if (id.equals(picked)) {
			return;
		}
		PaneHud.Mod m = PaneModPanel.hud(id);
		// the panel opens on the side away from the mod
		panelLeft = m != null && left(m) + PaneHud.width(m) / 2f > this.width / 2f;
		picked = id;
		panel.show(id);
	}

	// ------------------------------------------------------------------ drawing
	private float button(DrawContext c, String icon, String label, float x, float y, boolean enabled, boolean main,
			int mx, int my, Runnable action) {
		float w = PaneUi.width(this.textRenderer, label, 0.75f, false) + (icon == null ? 20f : 30f);
		Hit hit = new Hit(x, y, w, 18f, action);
		float hv = PaneAnim.approach(("hude.button." + label).intern(), enabled && hit.has(mx, my) ? 1f : 0f, 16f);
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, -1.5f * hv);
		PaneUi.rrect(c, x, y, w, 18f, 7f,
			main ? PaneUi.fade(PaneUi.accent(), 0.75f + 0.25f * hv) : PaneRender.lerp(0xE8222633, 0xF83A4052, hv));
		int col = enabled ? PaneUi.TEXT : PaneUi.TEXT_FAINT;
		float tx = x + 10f;
		if (icon != null) {
			PaneUi.iconScale = 1f + 0.18f * hv;
			PaneUi.vector(c, icon, x + 12f, y + 9f, 10f, col);
			PaneUi.iconScale = 1f;
			tx = x + 20f;
		}
		PaneUi.text(c, this.textRenderer, label, tx, y + 5.5f, col, 0.75f, false, false);
		c.getMatrices().popMatrix();
		if (enabled) {
			hits.add(hit);
		}
		return w + 4f;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		PaneUi.px = (float) this.client.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		hits.clear();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - frameAt) / 1_000_000_000f);
		frameAt = now;
		if (saved == null) {
			saved = snapshot();
		} else if (!down && System.currentTimeMillis() - changedAt > 400L) {
			commit();
		}

		boolean onPanel = picked != null && overPanel(mouseX, mouseY);
		PaneVanilla.Part hotPart = onPanel || at(mouseX, mouseY) != null ? null : partAt(mouseX, mouseY);
		for (PaneVanilla.Part p : PaneVanilla.Part.values()) {
			float[] b = box(p);
			boolean hot = p == heldPart || p == hotPart;
			float hv = PaneAnim.approach(("hude.part." + p.name()).intern(), hot ? 1f : 0f, 16f);
			PaneUi.rrect(c, b[0], b[1], b[2], b[3], 4f, PaneUi.fade(PaneUi.accent(), 0.2f * hv));
			PaneUi.rrectBorder(c, b[0], b[1], b[2], b[3], 4f, PaneUi.px,
				PaneRender.lerp(0x40FFFFFF, PaneUi.accent(), hv));
			if (hv > 0.02f) {
				float tw = PaneUi.width(this.textRenderer, p.label, 0.7f, false);
				PaneUi.text(c, this.textRenderer, p.label, b[0] + (b[2] - tw) / 2f, b[1] + b[3] / 2f - 3f,
					PaneUi.fade(PaneUi.TEXT, hv), 0.7f, false, true);
			}
		}
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			if (PaneHud.state(m).on) {
				float x = left(m);
				float y = top(m);
				PaneHud.draw(c, m, x, y);
				boolean hot = !onPanel && m == at(mouseX, mouseY);
				boolean sel = m == held || ("hud." + m.name()).equals(picked);
				PaneUi.rrectBorder(c, x - 1f, y - 1f, PaneHud.width(m) + 2f, PaneHud.height(m) + 2f, 5f,
					PaneUi.px, sel ? PaneUi.accent() : hot ? 0xE0FFFFFF : 0x60FFFFFF);
			}
		}
		if (guideX != null) {
			PaneUi.rrect(c, guideX, 0, 1f, this.height, 0f, PaneUi.accent());
		}
		if (guideY != null) {
			PaneUi.rrect(c, 0, guideY, this.width, 1f, 0f, PaneUi.accent());
		}

		// ---- toolbar
		float open = PaneAnim.openProgress(0f, 320f);
		PaneUi.alpha = open;
		float total = 0f;
		boolean testWorld = PaneEditorWorld.active();
		String[] labels = testWorld ? new String[] {"Undo", "Reset", "Leave", "Done"}
			: new String[] {"Undo", "Reset", "Done"};
		for (String label : labels) {
			total += PaneUi.width(this.textRenderer, label, 0.75f, false) + (label.equals("Done") ? 24f : 34f);
		}
		float bx = (this.width - total + 4f) / 2f;
		float by = 24f - (1f - open) * 16f;
		bx += button(c, "undo", "Undo", bx, by, !history.isEmpty() || !snapshot().equals(saved), false, mouseX, mouseY,
			this::undo);
		bx += button(c, "reset", "Reset", bx, by, true, false, mouseX, mouseY, this::reset);
		if (testWorld) {
			bx += button(c, null, "Leave", bx, by, true, false, mouseX, mouseY, this::leave);
		}
		button(c, null, "Done", bx, by, true, true, mouseX, mouseY, this::hide);
		String hint = "Drag to move  -  scroll to resize  -  click for settings  -  right click to hide or reset";
		float tw = PaneUi.width(this.textRenderer, hint, 0.7f, false);
		PaneUi.text(c, this.textRenderer, hint, (this.width - tw) / 2f, by + 23f, PaneUi.TEXT, 0.7f, false, true);
		String broken = PaneHealth.summary();
		if (!broken.isEmpty()) {
			String warning = "Not working in this Minecraft version: " + broken;
			float ww = PaneUi.width(this.textRenderer, warning, 0.7f, false);
			PaneUi.text(c, this.textRenderer, warning, (this.width - ww) / 2f, by + 33f, PaneUi.YELLOW, 0.7f, false,
				true);
		}

		drawer(c, mouseX, mouseY);
		PaneUi.alpha = 1f;

		// ---- the settings of one mod
		if (picked != null) {
			float p = PaneAnim.appear(("hude.panel." + picked).hashCode(), 16f);
			float w = Math.min(PANEL, this.width - 12f);
			panelH = Math.min(this.height - 12f, 320f);
			panelY = (this.height - panelH) / 2f;
			panelX = panelLeft ? (drawer ? DRAWER + 24f : 20f) : this.width - w - 6f;
			c.getMatrices().pushMatrix();
			c.getMatrices().translate((1f - p) * (panelLeft ? -18f : 18f), 0f);
			PaneUi.alpha = p;
			PaneUi.glass(c, panelX, panelY, w, panelH, 10f, 0xF4151821, 0x30FFFFFF);
			panel.render(c, this.textRenderer, panelX, panelY, w, panelH, mouseX, mouseY, down, dt,
				() -> picked = null);
			PaneUi.alpha = 1f;
			c.getMatrices().popMatrix();
		}
	}

	private boolean overPanel(double x, double y) {
		float w = Math.min(PANEL, this.width - 12f);
		return x >= panelX && x < panelX + w && y >= panelY && y < panelY + panelH;
	}

	/** The fold-out list of every HUD mod on the left edge. */
	private void drawer(DrawContext c, int mouseX, int mouseY) {
		float p = PaneAnim.approach("hude.drawer".intern(), drawer ? 1f : 0f, 14f);
		PaneHud.Mod[] all = PaneHud.Mod.values();
		int rows = all.length + 1;
		float step = Math.min(22f, (this.height - 34f) / rows);
		float h = rows * step + 28f;
		float y = Math.max(2f, (this.height - h) / 2f);
		float x = -DRAWER - 4f + (DRAWER + 8f) * p;
		if (p > 0.01f) {
			PaneUi.glass(c, x, y, DRAWER, h, 10f, 0xF0151821, 0x30FFFFFF);
			PaneUi.text(c, this.textRenderer, "HUD mods", x + 9f, y + 8f, PaneUi.TEXT, 0.95f, true, false);
			hits.add(new Hit(x, y, DRAWER, h, () -> {
			}));
			for (int i = 0; i < rows; i++) {
				String id = i < all.length ? "hud." + all[i].name() : "warnings";
				boolean on = Boolean.TRUE.equals(PaneModPanel.enabled(id));
				float ry = y + 23f + i * step;
				float rh = step - 2f;
				Hit hit = new Hit(x + 4f, ry, DRAWER - 8f, rh, () -> pick(id));
				float hv = PaneAnim.approach(("hude.row." + i).intern(), hit.has(mouseX, mouseY) ? 1f : 0f, 16f);
				PaneUi.rrect(c, x + 4f, ry, DRAWER - 8f, rh, 6f,
					id.equals(picked) ? PaneUi.fade(PaneUi.accent(), 0.45f) : PaneUi.fade(0x30FFFFFF, 0.3f + 0.2f * hv));
				PaneUi.hoverGlow(c, x + 4f, ry, DRAWER - 8f, rh, 6f, hv);
				PaneUi.vector(c, PaneModPanel.icon(id), x + 15f, ry + rh / 2f, 11f,
					on ? PaneUi.TEXT : PaneUi.TEXT_DIM);
				PaneUi.text(c, this.textRenderer, PaneModPanel.name(id), x + 26f, ry + rh / 2f - 3.5f,
					on ? PaneUi.TEXT : PaneUi.TEXT_DIM, 0.78f, false, false);
				PaneUi.toggle(c, "hude." + id, x + DRAWER - 32f, ry + rh / 2f - 6.5f, on);
				hits.add(hit);
				hits.add(new Hit(x + DRAWER - 34f, ry, 30f, rh, () -> PaneModPanel.flip(id)));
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

	/** Puts the editor away; you stay in the world. */
	private void hide() {
		commit();
		PaneConfig.save();
		this.client.setScreen(null);
	}

	/** Test world only: save it and go back to the menu. */
	private void leave() {
		PaneConfig.save();
		PaneEditorWorld.leave();
		this.client.setScreen(null);
	}

	// ------------------------------------------------------------------ input
	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		changedAt = System.currentTimeMillis();
		if (click.button() == 0) {
			down = true;
		}
		// the panel lies on top of everything
		if (picked != null && overPanel(click.x(), click.y())) {
			if (click.button() == 0 && panel.click((float) click.x(), (float) click.y())) {
				PaneSound.click(1f);
			}
			return true;
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			if (hits.get(i).has(click.x(), click.y())) {
				if (click.button() == 0) {
					PaneSound.click(1f);
					hits.get(i).action().run();
					PaneConfig.save();
				}
				return true;
			}
		}
		PaneHud.Mod m = at(click.x(), click.y());
		if (m != null) {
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
		PaneVanilla.Part part = partAt(click.x(), click.y());
		if (part != null) {
			if (click.button() == 1) {
				float[] o = PaneVanilla.offset(part);
				o[0] = 0f;
				o[1] = 0f;
				PaneConfig.save();
			} else {
				heldPart = part;
				grabX = (float) click.x() - box(part)[0];
				grabY = (float) click.y() - box(part)[1];
			}
			return true;
		}
		picked = null;
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (picked != null && overPanel(x, y)) {
			panel.wheel(vertical);
			return true;
		}
		PaneHud.Mod m = at(x, y);
		if (m == null || vertical == 0) {
			return false;
		}
		PaneConfig.Hud s = PaneHud.state(m);
		s.scale = Math.max(0.5f, Math.min(2f, Math.round(s.scale * 10f + (float) Math.signum(vertical)) / 10f));
		PaneSound.slide((s.scale - 0.5f) / 1.5f);
		changedAt = System.currentTimeMillis();
		PaneConfig.save();
		return true;
	}

	/** Lines that something of w by h can snap to on the mods: {where it would start, where the guide is drawn}. */
	private void modLines(List<float[]> xs, List<float[]> ys, float w, float h, PaneHud.Mod skip) {
		for (PaneHud.Mod o : PaneHud.Mod.values()) {
			if (o == skip || !PaneHud.state(o).on) {
				continue;
			}
			float l = left(o);
			float t = top(o);
			float r = l + PaneHud.width(o);
			float b = t + PaneHud.height(o);
			xs.add(new float[] {l, l});
			xs.add(new float[] {r - w, r});
			xs.add(new float[] {(l + r - w) / 2f, (l + r) / 2f});
			ys.add(new float[] {t, t});
			ys.add(new float[] {b - h, b});
			ys.add(new float[] {b + 2f, b + 1f});
			ys.add(new float[] {t - h - 2f, t - 1f});
		}
	}

	/** The nearest line within reach, or the value itself without a guide. */
	private static float[] snap(float value, List<float[]> lines) {
		float best = SNAP;
		float[] found = {value, Float.NaN};
		for (float[] line : lines) {
			if (Math.abs(value - line[0]) < best) {
				best = Math.abs(value - line[0]);
				found = line;
			}
		}
		return found;
	}

	private void dragPart(float mouseX, float mouseY) {
		float[] o = PaneVanilla.offset(heldPart);
		float[] b = box(heldPart);
		// where the part stands without its own shift
		float baseX = b[0] - o[0] * this.width;
		float baseY = b[1] - o[1] * this.height;
		float x = Math.max(0f, Math.min(this.width - b[2], mouseX - grabX));
		float y = Math.max(0f, Math.min(this.height - b[3], mouseY - grabY));
		// snaps to its normal place, to the middle and to the edges of your HUD mods
		List<float[]> xs = new ArrayList<>();
		List<float[]> ys = new ArrayList<>();
		xs.add(new float[] {baseX, Float.NaN});
		ys.add(new float[] {baseY, Float.NaN});
		xs.add(new float[] {(this.width - b[2]) / 2f, this.width / 2f});
		modLines(xs, ys, b[2], b[3], null);
		float[] sx = snap(x, xs);
		float[] sy = snap(y, ys);
		x = sx[0];
		y = sy[0];
		guideX = Float.isNaN(sx[1]) ? null : sx[1];
		guideY = Float.isNaN(sy[1]) ? null : sy[1];
		o[0] = (x - baseX) / this.width;
		o[1] = (y - baseY) / this.height;
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (heldPart != null) {
			dragPart((float) click.x(), (float) click.y());
			return true;
		}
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
		modLines(xs, ys, w, h, held);
		float[] snapX = snap(x, xs);
		float[] snapY = snap(y, ys);
		float sx = snapX[0];
		float sy = snapY[0];
		guideX = Float.isNaN(snapX[1]) ? null : snapX[1];
		guideY = Float.isNaN(snapY[1]) ? null : snapY[1];
		PaneConfig.Hud s = PaneHud.state(held);
		s.x = PaneAnim.clamp01(sx / Math.max(1f, this.width - w));
		s.y = PaneAnim.clamp01(sy / Math.max(1f, this.height - h));
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		down = false;
		changedAt = 0L;
		if (held != null || heldPart != null) {
			if (held != null && !moved) {
				pick("hud." + held.name());
			}
			held = null;
			heldPart = null;
			guideX = null;
			guideY = null;
			PaneConfig.save();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (picked != null && panel.keyPressed(input)) {
			return true;
		}
		if (input.hasCtrl() && input.key() == GLFW.GLFW_KEY_Z) {
			undo();
			return true;
		}
		// the editor key switches back to playing
		if (PaneBinds.matches("editor", input)) {
			hide();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	/** Escape: never leaves a world. In the test world it only hides the editor. */
	@Override
	public void close() {
		PaneConfig.save();
		this.client.setScreen(PaneEditorWorld.active() ? null : parent);
	}
}
