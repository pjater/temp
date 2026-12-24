package nl.coolmenu;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Base of the screenshot viewer and editor: dark backdrop, scaled layout and simple buttons. */
abstract class CoolPanelScreen extends Screen {
	private record Hit(float x, float y, float w, float h, Runnable action) {
	}

	protected final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	protected float k = 1f;
	protected float vw;
	protected float vh;
	protected float mx;
	protected float my;

	CoolPanelScreen(Screen parent, String title) {
		super(Text.literal(title));
		this.parent = parent;
	}

	protected abstract void content(DrawContext c);

	/** Solid, so the world or menu behind never distracts from the picture. */
	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		c.fill(0, 0, this.width, this.height, 0xFF0C0E13);
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		k = Math.max(0.4f, Math.min(1f, Math.min(this.width / 520f, this.height / 280f)));
		vw = this.width / k;
		vh = this.height / k;
		mx = mouseX / k;
		my = mouseY / k;
		CoolUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		CoolUi.alpha = 1f;
		hits.clear();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		tip = null;
		content(c);
		tooltip(c);
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
	}

	protected boolean over(float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** A clickable rectangle; returns how far it is hovered (0..1). Later ones lie on top. */
	protected float area(String id, float x, float y, float w, float h, Runnable action) {
		hits.add(new Hit(x, y, w, h, action));
		return CoolAnim.approach(id.intern(), over(x, y, w, h) ? 1f : 0f, 16f);
	}

	protected void button(DrawContext c, String id, String label, float x, float y, float w, boolean on,
			Runnable action) {
		float hv = area(id, x, y, w, 18f, action);
		int fill = on ? CoolUi.fade(CoolUi.accent(), 0.75f + 0.25f * hv) : CoolUi.fade(0x40FFFFFF, 0.4f + 0.6f * hv);
		CoolUi.rrect(c, x - hv, y - hv, w + 2f * hv, 18f + 2f * hv, 6f + hv, fill);
		centered(c, label, x + w / 2f, y + 5f, CoolUi.TEXT, 0.85f);
	}

	// ------------------------------------------------------------------ icon buttons
	/** Icons as lines on a grid from -6 to 6: {x1, y1, x2, y2, ...} per stroke. */
	protected static final float[][] BACK = {{5, 0, -5, 0}, {-1, -4, -5, 0, -1, 4}};
	protected static final float[][] UNDO = {{-2, -5, -5, -2, -2, 1}, {-5, -2, 2, -2, 4, -1, 5, 1, 4, 4, 1, 5}};
	protected static final float[][] REDO = {{2, -5, 5, -2, 2, 1}, {5, -2, -2, -2, -4, -1, -5, 1, -4, 4, -1, 5}};
	protected static final float[][] ROTATE = {{4, -3, 2, -5, -2, -5, -5, -2, -5, 2, -2, 5, 2, 5, 5, 2},
		{5, -6, 5, -2, 1, -2}};
	protected static final float[][] MIRROR = {{0, -6, 0, -3}, {0, -1, 0, 1}, {0, 3, 0, 6}, {-2, -4, -6, 4, -2, 4, -2, -4},
		{2, -4, 6, 4, 2, 4, 2, -4}};
	protected static final float[][] SAVE = {{0, -6, 0, 2}, {-3, -1, 0, 2, 3, -1}, {-5, 2, -5, 5, 5, 5, 5, 2}};
	protected static final float[][] CHEVRON_DOWN = {{-3, -2, 0, 2, 3, -2}};
	protected static final float[][] CHEVRON_UP = {{-3, 2, 0, -2, 3, 2}};
	protected static final float[][] TRASH = {{-5, -3, 5, -3}, {-2, -3, -2, -5, 2, -5, 2, -3}, {-4, -3, -3, 6, 3, 6, 4, -3},
		{-1, 0, -1, 3}, {1, 0, 1, 3}};
	protected static final float[][] FOLDER = {{-6, 5, -6, -4, -2, -4, 0, -2, 6, -2, 6, 5, -6, 5}};
	protected static final float[][] OPEN = {{-1, -4, -5, -4, -5, 5, 4, 5, 4, 1}, {1, -5, 5, -5, 5, -1}, {5, -5, -1, 1}};
	protected static final float[][] PENCIL = {{-5, 5, -4, 2, 2, -4, 4, -2, -2, 4, -5, 5}, {1, -3, 3, -1}};
	protected static final float[][] MARKER = {{-3, 1, 2, -5, 5, -2, 0, 3, -3, 1}, {-3, 1, -5, 3, -2, 4, 0, 3},
		{-6, 6, 4, 6}};
	protected static final float[][] LINE = {{-5, 5, 5, -5}};
	protected static final float[][] ARROW = {{-5, 5, 5, -5}, {-1, -5, 5, -5, 5, 1}};
	protected static final float[][] SQUARE = {{-5, -4, 5, -4, 5, 4, -5, 4, -5, -4}};
	protected static final float[][] BLUR = {{-4, -4, -3, -4}, {0, -4, 1, -4}, {4, -4, 5, -4}, {-4, 0, -3, 0}, {0, 0, 1, 0},
		{4, 0, 5, 0}, {-4, 4, -3, 4}, {0, 4, 1, 4}, {4, 4, 5, 4}};
	protected static final float[][] TEXT = {{-5, -3, -5, -5, 5, -5, 5, -3}, {0, -5, 0, 5}, {-2, 5, 2, 5}};
	protected static final float[][] CROP = {{-3, -6, -3, 3, 6, 3}, {-6, -3, 3, -3, 3, 6}};

	private String tip;
	private float tipX;
	private float tipY;

	/** A button with a drawn icon; the name shows as a tooltip. */
	protected void iconButton(DrawContext c, String id, float[][] icon, String name, float x, float y, float w,
			boolean on, Runnable action) {
		float hv = area(id, x, y, w, 18f, action);
		int fill = on ? CoolUi.fade(CoolUi.accent(), 0.75f + 0.25f * hv) : CoolUi.fade(0x40FFFFFF, 0.4f + 0.6f * hv);
		CoolUi.rrect(c, x - hv, y - hv, w + 2f * hv, 18f + 2f * hv, 6f + hv, fill);
		float size = 0.9f + 0.1f * hv;
		for (float[] stroke : icon) {
			for (int i = 0; i + 3 < stroke.length; i += 2) {
				CoolUi.line(c, x + w / 2f + stroke[i] * size, y + 9f + stroke[i + 1] * size,
					x + w / 2f + stroke[i + 2] * size, y + 9f + stroke[i + 3] * size, 1.2f, CoolUi.TEXT);
			}
		}
		if (over(x, y, w, 18f)) {
			tip = name;
			tipX = x + w / 2f;
			tipY = y;
		}
	}

	private void tooltip(DrawContext c) {
		if (tip == null) {
			return;
		}
		float w = textWidth(tip, 0.8f) + 10f;
		float x = Math.max(2f, Math.min(vw - w - 2f, tipX - w / 2f));
		float y = tipY + 36f > vh ? tipY - 17f : tipY + 21f;
		float in = CoolAnim.appear(("tip:" + tip).hashCode(), 14f);
		y += (1f - in) * 4f;
		float alpha = CoolUi.alpha;
		CoolUi.alpha = in;
		CoolUi.rrect(c, x, y, w, 14f, 5f, 0xF0151821);
		centered(c, tip, x + w / 2f, y + 3.5f, CoolUi.TEXT, 0.8f);
		CoolUi.alpha = alpha;
	}

	protected float textWidth(String s, float scale) {
		return CoolUi.width(this.textRenderer, s, scale, false);
	}

	protected void text(DrawContext c, String s, float x, float y, int color, float scale) {
		CoolUi.text(c, this.textRenderer, s, x, y, color, scale, false, false);
	}

	protected void centered(DrawContext c, String s, float cx, float y, int color, float scale) {
		text(c, s, cx - textWidth(s, scale) / 2f, y, color, scale);
	}

	protected void clickSound() {
		this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	/** True when the click landed on a button. */
	protected boolean press(Click click) {
		mx = (float) click.x() / k;
		my = (float) click.y() / k;
		if (click.button() != 0) {
			return false;
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (over(h.x(), h.y(), h.w(), h.h())) {
				clickSound();
				h.action().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public void close() {
		this.client.setScreen(parent);
	}
}
