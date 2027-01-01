package dev.pane;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Short closing animation: two curtains slide shut over the last screen, then the game stops. */
public class PaneExitScreen extends Screen {
	public static boolean done;
	private final Screen last;
	private final long start = System.currentTimeMillis();

	public PaneExitScreen(Screen last) {
		super(Text.literal("Closing"));
		this.last = last;
	}

	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		if (last != null) {
			last.render(c, -1000, -1000, delta);
		}
		float t = PaneAnim.clamp01((System.currentTimeMillis() - start) / 450f);
		int h = (int) Math.ceil(this.height / 2f * PaneAnim.easeOut(t));
		int line = 0xFF000000 | PaneConfig.get().accentColor();
		c.fill(0, 0, this.width, h, 0xFF07090F);
		c.fill(0, this.height - h, this.width, this.height, 0xFF07090F);
		c.fill(0, h - 1, this.width, h, line);
		c.fill(0, this.height - h, this.width, this.height - h + 1, line);
		if (System.currentTimeMillis() - start > 550L) {
			stop();
		}
	}

	@Override
	public void tick() {
		if (System.currentTimeMillis() - start > 900L) {
			stop(); // also when nothing is rendered (minimised window)
		}
	}

	private void stop() {
		done = true;
		this.client.scheduleStop();
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}
}
