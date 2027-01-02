package dev.pane;

import dev.pane.mixin.WorldListAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.level.storage.LevelSummary;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Your own order of singleplayer worlds: drag a card, or use its arrows. Pinned worlds stay on top. */
public final class PaneWorldOrder {
	private static WorldListAccessor list;
	private static String dragged;
	private static boolean dragging;
	private static double startY;
	private static String target;
	private static boolean after;
	private static long targetAt;
	/** A change of order waits until the list is not being drawn or clicked. */
	private static Runnable pending;

	private PaneWorldOrder() {
	}

	public static List<LevelSummary> sort(List<LevelSummary> summaries) {
		List<String> order = PaneConfig.get().worldOrder;
		List<LevelSummary> sorted = new ArrayList<>(summaries);
		// pinned, then your order (a world that is not in it yet is -1 and so comes first), then newest first
		sorted.sort(Comparator.<LevelSummary, Boolean>comparing(s -> !PaneFavorites.world(s.getName()))
			.thenComparingInt(s -> order.indexOf(s.getName()))
			.thenComparing(Comparator.naturalOrder()));
		return sorted;
	}

	/** Moving only works on the whole list, not on search results. */
	private static boolean movable(WorldListAccessor worlds) {
		String search = worlds.pane$search();
		return worlds.pane$levels() != null && (search == null || search.isBlank());
	}

	/** Which arrow the mouse is on: -1 up, 1 down, 0 neither. */
	private static int arrow(int x, int y, int w, double mouseX, double mouseY) {
		if (mouseY < y + 1 || mouseY >= y + 12 || mouseX < x + w - 25 || mouseX >= x + w - 1) {
			return 0;
		}
		return mouseX < x + w - 13 ? -1 : 1;
	}

	/** A left click on a card; true when it was on an arrow. */
	public static boolean press(WorldListAccessor worlds, LevelSummary level, int x, int y, int w, double mouseX,
			double mouseY) {
		if (!movable(worlds)) {
			return false;
		}
		String name = level.getName();
		int way = arrow(x, y, w, mouseX, mouseY);
		if (way != 0) {
			pending = () -> step(worlds, name, way);
			return true;
		}
		// the icon on the left starts the world, so dragging begins next to it
		if (mouseX >= x + 34) {
			list = worlds;
			dragged = name;
			dragging = false;
			target = null;
			startY = mouseY;
		}
		return false;
	}

	/** Drawn over every card: the arrows, and while dragging the line where the world will land. */
	public static void card(DrawContext c, WorldListAccessor worlds, LevelSummary level, int x, int y, int w, int h,
			boolean hovered, int mouseX, int mouseY) {
		if (!movable(worlds)) {
			return;
		}
		PaneRender.glassUnits();
		String name = level.getName();
		if (dragging && dragged != null) {
			if (name.equals(dragged)) {
				PaneUi.rrect(c, x - 2, y - 2, w + 4, h + 4, 6f, PaneUi.fade(PaneUi.accent(), 0.25f));
			} else if (mouseX >= x && mouseX < x + w && mouseY >= y - 2 && mouseY < y + h + 2
					&& PaneFavorites.world(name) == PaneFavorites.world(dragged)) {
				target = name;
				after = mouseY >= y + h / 2;
				targetAt = System.currentTimeMillis();
				PaneUi.rrect(c, x, after ? y + h + 1 : y - 3, w, 2, 1f, PaneUi.accent());
			}
			return;
		}
		if (!hovered) {
			return;
		}
		int hot = arrow(x, y, w, mouseX, mouseY);
		for (int way = -1; way <= 1; way += 2) {
			float left = x + w + (way < 0 ? -25 : -13);
			PaneUi.rrect(c, left, y + 1, 11, 11, 3f, hot == way ? PaneUi.accent() : 0xC0151821);
			float cx = left + 5.5f;
			float cy = y + 6.5f;
			PaneUi.line(c, cx - 2.5f, cy - way * 1.2f, cx, cy + way * 1.4f, 1.1f, 0xFFFFFFFF);
			PaneUi.line(c, cx, cy + way * 1.4f, cx + 2.5f, cy - way * 1.2f, 1.1f, 0xFFFFFFFF);
		}
	}

	/** Once per frame, after the world screen has been drawn. */
	public static void frame(int mouseY) {
		if (dragged != null) {
			long window = MinecraftClient.getInstance().getWindow().getHandle();
			if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
				dragging |= Math.abs(mouseY - startY) > 6;
			} else {
				if (dragging && target != null && System.currentTimeMillis() - targetAt < 150L) {
					move(list, dragged, target, after);
				}
				dragged = null;
				dragging = false;
			}
		}
		if (pending != null) {
			Runnable change = pending;
			pending = null;
			change.run();
		}
	}

	private static List<String> names(WorldListAccessor worlds) {
		return new ArrayList<>(sort(worlds.pane$levels()).stream().map(LevelSummary::getName).toList());
	}

	private static void step(WorldListAccessor worlds, String name, int way) {
		List<String> names = names(worlds);
		int to = names.indexOf(name) + way;
		if (to >= 0 && to < names.size() && PaneFavorites.world(names.get(to)) == PaneFavorites.world(name)) {
			move(worlds, name, names.get(to), way > 0);
		}
	}

	private static void move(WorldListAccessor worlds, String name, String to, boolean below) {
		List<String> names = names(worlds);
		if (!names.remove(name) || !names.contains(to)) {
			return;
		}
		names.add(names.indexOf(to) + (below ? 1 : 0), name);
		PaneConfig.get().worldOrder = names;
		PaneConfig.save();
		worlds.pane$show(worlds.pane$search(), worlds.pane$levels());
	}
}
