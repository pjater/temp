package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * The sound of a sliding slider: a soft tick for every notch, higher towards the right, and a rounder knock
 * when the handle reaches either end.
 */
public final class PaneSound {
	private static final SoundEvent TICK = SoundEvent.of(Identifier.of("pane", "slider_tick"));
	private static final SoundEvent END = SoundEvent.of(Identifier.of("pane", "slider_end"));
	/** Notches over the whole bar. */
	private static final int STEPS = 40;
	/** Shortest time between two ticks, so a fast swipe purrs instead of crackles. */
	private static final long GAP_MS = 28L;

	private static int lastStep = -1;
	private static long lastAt;

	private PaneSound() {
	}

	/** Call whenever a slider moves; value is 0..1. */
	public static void slide(double value) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.sliderSounds) {
			return;
		}
		float v = (float) Math.max(0.0, Math.min(1.0, value));
		int step = Math.round(v * STEPS);
		long now = System.currentTimeMillis();
		boolean end = step == 0 || step == STEPS;
		// the ends are never skipped, however fast you get there
		if (step == lastStep || !end && now - lastAt < GAP_MS) {
			return;
		}
		lastStep = step;
		lastAt = now;
		MinecraftClient.getInstance().getSoundManager().play(end
			? PositionedSoundInstance.ui(END, step == 0 ? 0.85f : 1.15f, 0.55f)
			: PositionedSoundInstance.ui(TICK, 0.8f + 0.6f * v, 0.4f));
	}
}
