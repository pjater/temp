package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

/**
 * Pane's interface sounds. Every kind of slider has its own voice: redesigned vanilla sliders, Pane's own
 * setting sliders (soft) and the volume bars (a little drop). Each is higher towards the right and knocks at
 * either end.
 */
public final class PaneSound {
	private record Voice(SoundEvent tick, SoundEvent end, float tickVolume, float endVolume, float low, float range) {
	}

	private static final Voice VANILLA = new Voice(event("slider_tick"), event("slider_end"), 0.4f, 0.55f, 0.8f, 0.6f);
	private static final Voice SOFT = new Voice(event("soft_tick"), event("soft_end"), 0.34f, 0.45f, 0.88f, 0.34f);
	private static final Voice DROP = new Voice(event("drop_tick"), event("drop_end"), 0.3f, 0.4f, 0.85f, 0.45f);
	/** Notches over the whole bar. */
	private static final int STEPS = 40;
	/** Shortest time between two ticks, so a fast swipe purrs instead of crackles. */
	private static final long GAP_MS = 28L;

	private static int lastStep = -1;
	private static long lastAt;

	private PaneSound() {
	}

	private static SoundEvent event(String name) {
		return SoundEvent.of(Identifier.of("pane", name));
	}

	/** A redesigned vanilla slider moved; value is 0..1. */
	public static void vanilla(double value) {
		play(VANILLA, value);
	}

	/** One of Pane's own sliders moved. */
	public static void slide(double value) {
		play(SOFT, value);
	}

	/** A volume or seek bar moved. */
	public static void media(double value) {
		play(DROP, value);
	}

	private static void play(Voice voice, double value) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.sliderSounds || cfg.sliderVolume <= 0.001f) {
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
			? PositionedSoundInstance.ui(voice.end(), step == 0 ? 0.85f : 1.15f, voice.endVolume() * cfg.sliderVolume)
			: PositionedSoundInstance.ui(voice.tick(), voice.low() + voice.range() * v,
				voice.tickVolume() * cfg.sliderVolume));
	}

	/** The click of a button, unless click sounds are off. */
	public static void click(float pitch) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.enabled && (!cfg.clickSounds || cfg.clickVolume <= 0.001f)) {
			return;
		}
		// 0.25 is the loudness of a vanilla click
		float volume = 0.25f * (cfg.enabled ? cfg.clickVolume : 1f);
		MinecraftClient.getInstance().getSoundManager()
			.play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume));
	}
}
