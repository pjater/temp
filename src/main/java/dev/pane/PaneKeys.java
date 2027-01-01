package dev.pane;

import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;

/** What the Pane keys do while you are playing. */
public final class PaneKeys {
	private PaneKeys() {
	}

	/** A key went down during play. Returns true when nothing else should see it. */
	public static boolean press(KeyInput input) {
		if (!PaneConfig.get().enabled) {
			return false;
		}
		if (PaneBinds.matches("editor", input)) {
			PaneHudEditor.open(null);
			return true; // otherwise the editor gets the same press and closes again
		}
		act(InputUtil.fromKeyCode(input).getTranslationKey());
		return false;
	}

	/** The same for a mouse button, for keys bound to one in Controls. */
	public static void pressMouse(int button) {
		if (!PaneConfig.get().enabled) {
			return;
		}
		String pressed = InputUtil.Type.MOUSE.createFromCode(button).getTranslationKey();
		if (is("editor", pressed)) {
			PaneHudEditor.open(null);
			return;
		}
		act(pressed);
	}

	private static boolean is(String id, String pressed) {
		return !PaneBinds.get(id).isUnbound() && PaneBinds.get(id).getBoundKeyTranslationKey().equals(pressed);
	}

	private static void act(String pressed) {
		PaneConfig cfg = PaneConfig.get();
		boolean changed = false;
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			PaneConfig.Hud s = PaneHud.state(m);
			if (!s.hold && is("hud." + m.name(), pressed)) {
				s.on = !s.on;
				changed = true;
			}
		}
		if (cfg.zoom && !cfg.zoomHold && is("zoom", pressed)) {
			PaneClient.toggleZoom();
		}
		if (!cfg.fullbrightHold && is("fullbright", pressed)) {
			cfg.fullbright = !cfg.fullbright;
			changed = true;
		}
		if (is("layers", pressed)) {
			cfg.skinLayers = !cfg.skinLayers;
			changed = true;
		}
		if (changed) {
			PaneConfig.save();
		}
	}
}
