package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tijdgebaseerde animaties (onafhankelijk van de framerate): hover-tweens, de intro-transitie
 * die elk scherm krijgt, en easing-functies. Alles gaat uit met de "Animations"-schakelaar.
 */
public final class PaneAnim {
	private static final class State {
		float v;
		long t;
	}

	/** Drie kanalen per widget: 0 = hover, 1 = indrukken, 2 = vrije waarde (bv. slider). */
	@SuppressWarnings("unchecked")
	private static final Map<Object, State>[] OBJ = new Map[] {
		new WeakHashMap<Object, State>(), new WeakHashMap<Object, State>(), new WeakHashMap<Object, State>()
	};
	@SuppressWarnings("unchecked")
	private static final Map<Object, State>[] NAMES = new Map[] {
		new HashMap<Object, State>(), new HashMap<Object, State>(), new HashMap<Object, State>()
	};
	private static final Map<String, State> GLIDES = new HashMap<>();
	private static final Map<Long, State> KEYED = new HashMap<>();

	private static long openNanos = System.nanoTime();

	private PaneAnim() {
	}

	public static boolean enabled() {
		return PaneConfig.get().animations;
	}

	/** Wordt aangeroepen zodra er een ander scherm wordt geopend: de intro begint opnieuw. */
	public static void screenOpened() {
		openNanos = System.nanoTime();
		KEYED.clear();
	}

	/** While set, intros count as finished: used to draw a screen behind a transition. */
	static boolean settled;

	/** Shows the current screen at once, without its intro (coming back from the picture viewer). */
	static void skipIntro() {
		openNanos = System.nanoTime() - 10_000_000_000L;
	}

	public static float clamp01(float f) {
		return f < 0f ? 0f : Math.min(f, 1f);
	}

	public static float easeOut(float t) {
		float u = 1f - clamp01(t);
		return 1f - u * u * u;
	}

	/** Lichte overshoot, voor "pop"-effecten. */
	public static float easeOutBack(float t) {
		float x = clamp01(t) - 1f;
		return 1f + 2.2f * x * x * x + 1.2f * x * x;
	}

	public static float msSinceOpen() {
		return (System.nanoTime() - openNanos) / 1_000_000f;
	}

	/** 0..1 (eased) voor een onderdeel dat na delayMs begint en durationMs duurt. */
	public static float openProgress(float delayMs, float durationMs) {
		if (!enabled() || settled) {
			return 1f;
		}
		return easeOut((msSinceOpen() - delayMs) / durationMs);
	}

	/** Intro van een widget: van boven naar beneden gestaffeld (hoger op het scherm = eerder). */
	public static float widgetIntro(ClickableWidget w) {
		if (!enabled()) {
			return 1f;
		}
		int sh = Math.max(1, MinecraftClient.getInstance().getWindow().getScaledHeight());
		float rel = Math.max(0f, Math.min(1f, w.getY() / (float) sh));
		return openProgress(20f + 150f * rel, 240f);
	}

	public static long key(int x, int y, int salt) {
		return ((long) salt << 52) ^ ((long) (x & 0x3FFFFFF) << 26) ^ (y & 0x3FFFFFF);
	}

	private static float step(State s, float target, float speed, long now) {
		if (!enabled()) {
			s.v = target;
			s.t = now;
			return target;
		}
		float dt = Math.min(0.1f, (now - s.t) / 1_000_000_000f);
		s.t = now;
		s.v += (target - s.v) * (1f - (float) Math.exp(-dt * speed));
		if (Math.abs(target - s.v) < 0.004f) {
			s.v = target;
		}
		return s.v;
	}

	/** Glijdt zacht naar target; de eerste keer begint de waarde meteen op target. */
	public static float approach(Object key, int channel, float target, float speed) {
		// names are built on the fly: in a weak map they could be collected, and the animation would jump
		Map<Object, State> m = key instanceof String ? NAMES[channel] : OBJ[channel];
		long now = System.nanoTime();
		State s = m.get(key);
		if (s == null) {
			s = new State();
			s.v = target;
			s.t = now;
			m.put(key, s);
			return target;
		}
		return step(s, target, speed, now);
	}

	public static float approach(Object key, float target, float speed) {
		return approach(key, 0, target, speed);
	}

	/**
	 * Like approach, but one slow frame (a click that saves or recolours) can never make it jump to the end:
	 * each frame counts for at most 1/50 s.
	 */
	static float glide(String key, float target) {
		long now = System.nanoTime();
		State s = GLIDES.get(key);
		if (s == null || !enabled()) {
			s = new State();
			s.v = target;
			s.t = now;
			GLIDES.put(key, s);
			return target;
		}
		float dt = Math.min(0.02f, (now - s.t) / 1_000_000_000f);
		s.t = now;
		s.v += (target - s.v) * (1f - (float) Math.exp(-dt * 14f));
		if (Math.abs(target - s.v) < 0.004f) {
			s.v = target;
		}
		return s.v;
	}

	public static float approachKey(long key, float target, float speed) {
		long now = System.nanoTime();
		State s = KEYED.get(key);
		if (s == null) {
			s = new State();
			s.v = target;
			s.t = now;
			KEYED.put(key, s);
			return target;
		}
		return step(s, target, speed, now);
	}

	private static final class Spring {
		float v;
		float vel;
		long t;
	}

	private static final Map<Object, Spring> SPRINGS = new WeakHashMap<>();
	private static final Map<Object, Spring> NAMED = new HashMap<>();

	/** Damped spring towards target: barely overshoots, for a soft "alive" feel. */
	public static float spring(Object key, float target) {
		long now = System.nanoTime();
		Map<Object, Spring> map = key instanceof String ? NAMED : SPRINGS;
		Spring s = map.get(key);
		if (s == null || !enabled()) {
			s = new Spring();
			s.v = target;
			s.t = now;
			map.put(key, s);
			return target;
		}
		float left = Math.min(0.05f, (now - s.t) / 1_000_000_000f);
		s.t = now;
		while (left > 0f) {
			float step = Math.min(left, 0.004f);
			s.vel += ((target - s.v) * 420f - s.vel * 32f) * step;
			s.v += s.vel * step;
			left -= step;
		}
		if (Math.abs(target - s.v) < 0.002f && Math.abs(s.vel) < 0.03f) {
			s.v = target;
			s.vel = 0f;
		}
		return s.v;
	}

	/** Puts a named spring at a value without moving there. */
	static void springAt(String key, float value) {
		Spring s = new Spring();
		s.v = value;
		s.t = System.nanoTime();
		NAMED.put(key, s);
	}

	/** Groeit van 0 naar 1; begint opnieuw zodra het onderdeel even niet getekend is (bv. hover-tegel). */
	public static float appear(long key, float speed) {
		long now = System.nanoTime();
		State s = KEYED.get(key);
		if (s == null || now - s.t > 200_000_000L) {
			s = new State();
			s.v = enabled() ? 0f : 1f;
			s.t = now;
			KEYED.put(key, s);
			return s.v;
		}
		return step(s, 1f, speed, now);
	}
}
