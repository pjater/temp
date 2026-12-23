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
		content(c);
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
		CoolUi.rrect(c, x, y, w, 18f, 6f, fill);
		centered(c, label, x + w / 2f, y + 5f, CoolUi.TEXT, 0.85f);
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
