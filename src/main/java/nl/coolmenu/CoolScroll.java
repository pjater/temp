package nl.coolmenu;

import net.minecraft.client.gui.DrawContext;

/** Smooth pixel scrolling with a draggable bar. */
final class CoolScroll {
	float target;
	float pos;
	float max;
	float trackY;
	float trackH;
	float thumbH;

	void reset() {
		target = 0f;
		pos = 0f;
	}

	private float clamp(float v) {
		return Math.max(0f, Math.min(max, v));
	}

	void update(float content, float view, float dt) {
		max = Math.max(0f, content - view);
		target = clamp(target);
		pos = CoolAnim.enabled() ? clamp(pos + (target - pos) * (1f - (float) Math.exp(-dt * 18f))) : target;
		if (Math.abs(target - pos) < 0.05f) {
			pos = target;
		}
	}

	/** amount is the raw wheel value, so touchpads scroll in small steps too. */
	void wheel(double amount) {
		target = clamp(target - (float) amount * 30f);
	}

	void bar(DrawContext c, float x, float y, float h, boolean held) {
		trackY = y;
		trackH = h;
		if (max <= 0f) {
			return;
		}
		thumbH = Math.max(16f, h * h / (h + max));
		CoolUi.rrect(c, x, y, 3f, h, 1.5f, 0x1CFFFFFF);
		CoolUi.rrect(c, x, y + (h - thumbH) * (pos / max), 3f, thumbH, 1.5f, held ? CoolUi.accent() : 0x90FFFFFF);
	}

	/** Where inside the thumb a press at mouseY grabs it. */
	float grab(float mouseY) {
		float top = trackY + (trackH - thumbH) * (max <= 0f ? 0f : pos / max);
		return mouseY >= top && mouseY < top + thumbH ? mouseY - top : thumbH / 2f;
	}

	void drag(float mouseY, float grab) {
		if (trackH > thumbH) {
			target = clamp((mouseY - grab - trackY) / (trackH - thumbH) * max);
			pos = target;
		}
	}
}
