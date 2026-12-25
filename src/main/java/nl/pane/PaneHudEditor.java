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

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		PaneUi.px = (float) this.client.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		String title = "Drag to move  -  right click to turn off";
		float tw = PaneUi.width(this.textRenderer, title, 0.85f, false);
		PaneUi.text(c, this.textRenderer, title, (this.width - tw) / 2f, this.height / 2f - 20f, PaneUi.TEXT, 0.85f,
			false, true);
		int n = PaneHud.Mod.values().length;
		for (int i = 0; i <= n; i++) {
			boolean done = i == n;
			String name = done ? "Done" : PaneHud.Mod.values()[i].label;
			boolean on = done || PaneHud.state(PaneHud.Mod.values()[i]).on;
			float x = chipX(i);
			float y = chipY(i);
			boolean hot = mouseX >= x && mouseX < x + chipW() && mouseY >= y && mouseY < y + 16f;
			PaneUi.rrect(c, x, y, chipW(), 16f, 6f,
				on ? PaneUi.fade(PaneUi.accent(), hot ? 0.9f : 0.65f) : (hot ? 0x50FFFFFF : 0x28FFFFFF));
			float nw = PaneUi.width(this.textRenderer, name, 0.75f, false);
			PaneUi.text(c, this.textRenderer, name, x + (chipW() - nw) / 2f, y + 4.5f, PaneUi.TEXT, 0.75f, false,
				false);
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
				PaneConfig.save();
			} else {
				held = m;
				grabX = (float) click.x() - left(m);
				grabY = (float) click.y() - top(m);
			}
			return true;
		}
		int n = PaneHud.Mod.values().length;
		for (int i = 0; i <= n; i++) {
			float x = chipX(i);
			float y = chipY(i);
			if (click.x() >= x && click.x() < x + chipW() && click.y() >= y && click.y() < y + 16f) {
				if (i == n) {
					close();
				} else {
					PaneConfig.Hud s = PaneHud.state(PaneHud.Mod.values()[i]);
					s.on = !s.on;
					PaneConfig.save();
				}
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
