package nl.pane;

import nl.pane.mixin.SimpleOptionAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.InputUtil;

import java.util.ArrayDeque;

/** The gameplay client mods (zoom, fullbright, toggle sprint), click counting and the last joined server. */
public final class PaneClient {
	public static final double FULLBRIGHT = 15.0;

	private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
	private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();
	private static boolean sprintForced;
	/** How much the scroll wheel has set the zoom to. */
	private static float zoomLevel = 4f;
	private static float zoomNow = 1f;
	private static long zoomAt = System.nanoTime();

	private PaneClient() {
	}

	public static void tick(MinecraftClient mc) {
		PaneConfig cfg = PaneConfig.get();
		if (mc.options == null) {
			return;
		}
		double gamma = mc.options.getGamma().getValue();
		if (cfg.enabled && cfg.fullbright) {
			if (gamma < FULLBRIGHT) {
				cfg.gammaBefore = Math.min(1.0, gamma);
				setGamma(mc, FULLBRIGHT);
				PaneConfig.save();
			}
		} else if (gamma > 1.0) {
			setGamma(mc, cfg.gammaBefore);
		}

		boolean sprint = cfg.enabled && cfg.toggleSprint;
		if (mc.player != null && mc.currentScreen == null) {
			if (sprint) {
				// works for both "hold" and "toggle" sprint: only press while it is not already down
				if (!mc.options.sprintKey.isPressed()) {
					mc.options.sprintKey.setPressed(true);
				}
				sprintForced = true;
			} else if (sprintForced) {
				sprintForced = false;
				if (mc.options.sprintKey.isPressed()) {
					mc.options.sprintKey.setPressed(mc.options.getSprintToggled().getValue());
				}
			}
		}

		rememberServer(mc, cfg);
	}

	/** Writes the value straight into the option; the normal setter refuses anything above 100%. */
	public static void setGamma(MinecraftClient mc, double value) {
		((SimpleOptionAccessor) (Object) mc.options.getGamma()).pane$setRaw(value);
	}

	private static void rememberServer(MinecraftClient mc, PaneConfig cfg) {
		ServerInfo server = mc.getCurrentServerEntry();
		if (mc.world == null || server == null || mc.isInSingleplayer() || server.isRealm()
				|| server.address.equals(cfg.lastServerAddress)) {
			return;
		}
		cfg.lastServerAddress = server.address;
		cfg.lastServerName = server.name;
		PaneConfig.save();
	}

	// ------------------------------------------------------------------ clicks
	public static void clicked(int button) {
		if (button == 0) {
			LEFT.add(System.currentTimeMillis());
		} else if (button == 1) {
			RIGHT.add(System.currentTimeMillis());
		}
	}

	static int cps(boolean left) {
		ArrayDeque<Long> q = left ? LEFT : RIGHT;
		long old = System.currentTimeMillis() - 1000L;
		while (!q.isEmpty() && q.peekFirst() < old) {
			q.pollFirst();
		}
		return q.size();
	}

	// ------------------------------------------------------------------ zoom
	public static boolean zooming() {
		MinecraftClient mc = MinecraftClient.getInstance();
		PaneConfig cfg = PaneConfig.get();
		boolean on = cfg.enabled && cfg.zoom && mc.currentScreen == null && mc.world != null
			&& InputUtil.isKeyPressed(mc.getWindow(), cfg.zoomKey);
		if (!on) {
			zoomLevel = 4f;
		}
		return on;
	}

	public static void zoomWheel(double amount) {
		zoomLevel = Math.max(1.5f, Math.min(30f, zoomLevel * (amount > 0 ? 1.2f : 1f / 1.2f)));
	}

	/** What the field of view is divided by; glides in and out. */
	public static float zoomFactor() {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - zoomAt) / 1_000_000_000f);
		zoomAt = now;
		float target = zooming() ? zoomLevel : 1f;
		zoomNow += (target - zoomNow) * (PaneAnim.enabled() ? Math.min(1f, dt * 14f) : 1f);
		return zoomNow;
	}

	/** Mouse speed while zoomed, so aiming stays steady. */
	public static double lookScale() {
		return 1.0 / Math.max(1f, zoomNow);
	}
}
