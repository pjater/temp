package dev.pane;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

/**
 * Notices something being dragged in from outside the game. The window library only reports the drop itself, so on
 * Windows the mouse is watched: a button that was pressed outside the game and is now held above it is a drag.
 * Other systems do not allow this; there the drop works, without the hover message.
 */
final class PaneDragHover {
	private static boolean held;
	private static boolean outside;
	private static boolean broken;
	private static long seenAt;

	private PaneDragHover() {
	}

	/** x, y, w and h in GUI units. */
	static boolean over(float x, float y, float w, float h) {
		if (broken || Util.getOperatingSystem() != Util.OperatingSystem.WINDOWS) {
			return false;
		}
		try {
			MinecraftClient mc = MinecraftClient.getInstance();
			long window = mc.getWindow().getHandle();
			// 0x01 is the left button; 23 asks whether the buttons are swapped, then 0x02 is the one that drags
			int swapped = Function.getFunction("user32", "GetSystemMetrics").invokeInt(new Object[] {23});
			int state = Function.getFunction("user32", "GetAsyncKeyState")
				.invokeInt(new Object[] {swapped != 0 ? 0x02 : 0x01});
			boolean down = (state & 0x8000) != 0;
			Memory point = new Memory(8);
			Function.getFunction("user32", "GetCursorPos").invokeInt(new Object[] {point});
			int[] wx = new int[1];
			int[] wy = new int[1];
			int[] ww = new int[1];
			int[] wh = new int[1];
			GLFW.glfwGetWindowPos(window, wx, wy);
			GLFW.glfwGetWindowSize(window, ww, wh);
			float px = point.getInt(0) - wx[0];
			float py = point.getInt(4) - wy[0];
			boolean inside = px >= 0 && py >= 0 && px < ww[0] && py < wh[0];
			long now = System.currentTimeMillis();
			if (now - seenAt > 500L) {
				// just opened: a button that is already down is not judged
				held = down;
				outside = false;
			}
			seenAt = now;
			if (down && !held) {
				outside = !inside || GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == 0;
			}
			held = down;
			if (!down || !outside || !inside) {
				return false;
			}
			float gx = px * mc.getWindow().getScaledWidth() / ww[0];
			float gy = py * mc.getWindow().getScaledHeight() / wh[0];
			return gx >= x && gx < x + w && gy >= y && gy < y + h;
		} catch (Throwable t) {
			broken = true;
			return false;
		}
	}
}
