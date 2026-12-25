package nl.pane;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Drag the HUD mods where you want them; they snap to the edges, the middle and each other. */
public class PaneHudEditor extends Screen {
	private static final float MARGIN = 4f;
	private static final float SNAP = 6f;

	private final Screen parent;
	private PaneHud.Mod held;
	private float grabX;
	private float grabY;
	private Float guideX;
	private Float guideY;
	/** The mod whose settings are open; null shows the on/off buttons. */
	private PaneHud.Mod picked;
	private boolean moved;

	public PaneHudEditor(Screen parent) {
		super(Text.literal("HUD editor"));
		this.parent = parent;
	}

	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		c.fill(0, 0, this.width, this.height, this.client.world != null ? 0x60000000 : 0xF0101218);
	}

	private float left(PaneHud.Mod m) {
		return PaneHud.state(m).x * (this.width - PaneHud.width(m));
	}

	private float top(PaneHud.Mod m) {
		return PaneHud.state(m).y * (this.height - PaneHud.height(m));
	}

	private float chipX(int i) {
		float cell = Math.min(70f, (this.width - 12f) / 4f);
		return this.width / 2f - cell * 2f + (i % 4) * cell + 2f;
	}

	private float chipY(int i) {
		return this.height / 2f - 4f + (i / 4) * 20f;
	}

	private float chipW() {
		return Math.min(70f, (this.width - 12f) / 4f) - 4f;
	}

	private record Button(String label, boolean on, Runnable action) {
	}

	/** The buttons in the middle of the screen: all mods, or the settings of the clicked one. */
	private java.util.List<Button> buttons() {
		java.util.List<Button> out = new java.util.ArrayList<>();
		if (picked == null) {
			for (PaneHud.Mod m : PaneHud.Mod.values()) {
				PaneConfig.Hud s = PaneHud.state(m);
				out.add(new Button(m.label, s.on, () -> s.on = !s.on));
			}
			out.add(new Button("Done", true, this::close));
			return out;
		}
		PaneConfig.Hud s = PaneHud.state(picked);
		int percent = Math.round(PaneHud.scale(picked) * 100f);
		out.add(new Button("Smaller", false, () -> s.scale = Math.max(0.5f, Math.round(s.scale * 10f - 1f) / 10f)));
		out.add(new Button("Size " + percent + "%", false, () -> s.scale = 1f));
		out.add(new Button("Bigger", false, () -> s.scale = Math.min(2f, Math.round(s.scale * 10f + 1f) / 10f)));
		out.add(new Button("Background", s.background, () -> s.background = !s.background));
		out.add(new Button(PaneHud.COLOR_NAMES[Math.floorMod(s.color, PaneHud.COLOR_NAMES.length)], false,
			() -> s.color = Math.floorMod(s.color + 1, PaneHud.COLOR_NAMES.length)));
		if (picked == PaneHud.Mod.COORDS) {
			out.add(new Button("Direction", s.facing, () -> s.facing = !s.facing));
			out.add(new Button("Biome", s.biome, () -> s.biome = !s.biome));
		}
		out.add(new Button("Turn off", false, () -> {
			s.on = false;
			picked = null;
		}));
		out.add(new Button("Back", true, () -> picked = null));
		return out;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		PaneUi.px = (float) this.client.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		String title = picked == null ? "Drag to move  -  click for settings  -  right click to turn off"
			: picked.label + " settings";
		float tw = PaneUi.width(this.textRenderer, title, 0.85f, false);
		PaneUi.text(c, this.textRenderer, title, (this.width - tw) / 2f, this.height / 2f - 20f, PaneUi.TEXT, 0.85f,
			false, true);
		java.util.List<Button> buttons = buttons();
		for (int i = 0; i < buttons.size(); i++) {
			Button button = buttons.get(i);
			float x = chipX(i);
			float y = chipY(i);
			boolean hot = mouseX >= x && mouseX < x + chipW() && mouseY >= y && mouseY < y + 16f;
			PaneUi.rrect(c, x, y, chipW(), 16f, 6f,
				button.on() ? PaneUi.fade(PaneUi.accent(), hot ? 0.9f : 0.65f) : (hot ? 0x50FFFFFF : 0x28FFFFFF));
			float nw = PaneUi.width(this.textRenderer, button.label(), 0.75f, false);
			PaneUi.text(c, this.textRenderer, button.label(), x + (chipW() - nw) / 2f, y + 4.5f, PaneUi.TEXT, 0.75f,
				false, false);
		}
		if (this.client.world != null) {
			String cost = String.format(java.util.Locale.ROOT, "HUD draw time: %.2f ms per frame", PaneHud.cost);
			float cw = PaneUi.width(this.textRenderer, cost, 0.75f, false);
			PaneUi.text(c, this.textRenderer, cost, (this.width - cw) / 2f, chipY(buttons.size() - 1) + 22f,
				PaneUi.TEXT_DIM, 0.75f, false, true);
		}
		if (guideX != null) {
			PaneUi.rrect(c, guideX, 0, 1f, this.height, 0f, PaneUi.accent());
		}
		if (guideY != null) {
			PaneUi.rrect(c, 0, guideY, this.width, 1f, 0f, PaneUi.accent());
		}
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			if (PaneHud.state(m).on) {
				PaneHud.draw(c, m, left(m), top(m));
				PaneUi.rrectBorder(c, left(m) - 1f, top(m) - 1f, PaneHud.width(m) + 2f, PaneHud.height(m) + 2f, 5f,
					1f, m == held ? PaneUi.accent() : 0x80FFFFFF);
			}
		}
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
		java.util.List<Button> buttons = buttons();
		for (int i = 0; i < buttons.size(); i++) {
			float x = chipX(i);
			float y = chipY(i);
			if (click.x() >= x && click.x() < x + chipW() && click.y() >= y && click.y() < y + 16f) {
				buttons.get(i).action().run();
				PaneConfig.save();
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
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
		java.util.List<float[]> xs = new java.util.ArrayList<>();
		java.util.List<float[]> ys = new java.util.ArrayList<>();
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
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		PaneConfig.save();
		this.client.setScreen(parent);
	}
}
