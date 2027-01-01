package dev.pane;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.ServerList;

import java.util.List;
import java.util.Locale;

/** Pinned worlds and servers, the star on their cards, and the server search. */
public final class PaneFavorites {
	/** What is typed in the server search; lives as long as the server screen. */
	public static String serverQuery = "";

	private PaneFavorites() {
	}

	public static boolean server(String address) {
		return PaneConfig.get().favoriteServers.contains(address);
	}

	public static boolean world(String name) {
		return PaneConfig.get().favoriteWorlds.contains(name);
	}

	public static void toggleServer(String address) {
		flip(PaneConfig.get().favoriteServers, address);
	}

	public static void toggleWorld(String name) {
		flip(PaneConfig.get().favoriteWorlds, name);
	}

	private static void flip(List<String> list, String key) {
		if (!list.remove(key)) {
			list.add(key);
		}
		PaneConfig.save();
	}

	public static boolean matches(String name, String address) {
		String q = serverQuery.trim().toLowerCase(Locale.ROOT);
		return q.isEmpty() || name.toLowerCase(Locale.ROOT).contains(q)
			|| address.toLowerCase(Locale.ROOT).contains(q);
	}

	/**
	 * Moves pinned servers to the top of the saved list itself, keeping the order within both groups, so
	 * vanilla's move up and down buttons keep working.
	 */
	public static void pinServers(ServerList list) {
		int top = 0;
		boolean moved = false;
		for (int i = 0; i < list.size(); i++) {
			if (!server(list.get(i).address)) {
				continue;
			}
			for (int j = i; j > top; j--) {
				list.swapEntries(j, j - 1);
				moved = true;
			}
			top++;
		}
		if (moved) {
			list.saveFile();
		}
	}

	public static boolean overStar(double mouseX, double mouseY, int right, int bottom) {
		return mouseX >= right - 14 && mouseX < right && mouseY >= bottom - 12 && mouseY < bottom;
	}

	/** A star in the bottom right corner of a card: gold when pinned, only shown on hover otherwise. */
	public static void star(DrawContext c, int right, int bottom, boolean on, boolean cardHovered, int mouseX,
			int mouseY) {
		if (!on && !cardHovered) {
			return;
		}
		boolean hot = overStar(mouseX, mouseY, right, bottom);
		int color = on ? PaneUi.YELLOW : (hot ? 0xFFFFFFFF : 0x90FFFFFF);
		float cx = right - 7f;
		float cy = bottom - 6f;
		float r = hot ? 5.5f : 4.8f;
		float[] x = new float[10];
		float[] y = new float[10];
		for (int i = 0; i < 10; i++) {
			double a = -Math.PI / 2 + i * Math.PI / 5;
			float d = i % 2 == 0 ? r : r * 0.45f;
			x[i] = cx + (float) Math.cos(a) * d;
			y[i] = cy + (float) Math.sin(a) * d;
		}
		float oldPx = PaneUi.px;
		PaneUi.px = (float) net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor();
		for (int i = 0; i < 10; i++) {
			PaneUi.line(c, x[i], y[i], x[(i + 1) % 10], y[(i + 1) % 10], on ? 1.4f : 0.9f, color);
		}
		if (on) {
			PaneUi.disc(c, cx, cy, 2.3f, color);
		}
		PaneUi.px = oldPx;
	}
}
