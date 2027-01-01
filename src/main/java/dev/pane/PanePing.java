package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.network.packet.c2s.query.QueryPingC2SPacket;
import net.minecraft.util.Util;

/**
 * Measures the ping itself: many servers and proxies report 0 in the player list. Every two seconds a ping packet
 * goes to the server and the answer is timed, the same way the F3 network chart does it.
 */
public final class PanePing {
	private static volatile int measured = -1;
	private static int wait;
	private static Object connection;

	private PanePing() {
	}

	static void tick(MinecraftClient mc) {
		var handler = mc.getNetworkHandler();
		if (handler != connection) {
			connection = handler;
			measured = -1;
			wait = 20;
		}
		if (handler == null || mc.player == null || !PaneHud.state(PaneHud.Mod.PING).on || --wait > 0) {
			return;
		}
		wait = 40;
		handler.sendPacket(new QueryPingC2SPacket(Util.getMeasuringTimeMs()));
	}

	public static void answered(long sentAt) {
		long ms = Util.getMeasuringTimeMs() - sentAt;
		if (ms >= 0 && ms < 60_000L) {
			measured = (int) ms;
		}
	}

	/** Milliseconds, or -1 while nothing is known. */
	static int get() {
		if (measured >= 0) {
			return measured;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null && mc.getNetworkHandler() != null) {
			PlayerListEntry me = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
			if (me != null && me.getLatency() > 0) {
				return me.getLatency();
			}
		}
		return -1;
	}

	static String text() {
		int ms = get();
		return ms < 0 ? "--" : ms == 0 ? "<1" : Integer.toString(ms);
	}
}
