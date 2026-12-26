package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/** The keys of the client mods. A key code of 0 means "no key". */
public final class PaneKeys {
	private PaneKeys() {
	}

	static boolean down(int key) {
		MinecraftClient mc = MinecraftClient.getInstance();
		return key > 0 && mc.currentScreen == null && InputUtil.isKeyPressed(mc.getWindow(), key);
	}

	static String name(int key) {
		return key <= 0 ? "None" : InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
	}

	/** What a pressed key becomes while a key row waits: Escape keeps the old one, Delete clears it. */
	static int picked(int pressed, int old) {
		if (pressed == GLFW.GLFW_KEY_ESCAPE || pressed <= 0) {
			return old;
		}
		return pressed == GLFW.GLFW_KEY_DELETE || pressed == GLFW.GLFW_KEY_BACKSPACE ? 0 : pressed;
	}

	/** A key went down during play. Returns true when nothing else should see it. */
	public static boolean press(int key) {
		PaneConfig cfg = PaneConfig.get();
		if (key <= 0 || !cfg.enabled) {
			return false;
		}
		if (key == cfg.editorKey) {
			PaneHudEditor.open(null);
			return true;
		}
		boolean changed = false;
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			PaneConfig.Hud s = PaneHud.state(m);
			if (s.key == key && !s.hold) {
				s.on = !s.on;
				changed = true;
			}
		}
		if (cfg.zoom && !cfg.zoomHold && key == cfg.zoomKey) {
			PaneClient.toggleZoom();
		}
		if (key == cfg.fullbrightKey && !cfg.fullbrightHold) {
			cfg.fullbright = !cfg.fullbright;
			changed = true;
		}
		if (key == cfg.layersKey) {
			cfg.skinLayers = !cfg.skinLayers;
			changed = true;
		}
		if (changed) {
			PaneConfig.save();
		}
		return false;
	}
}
