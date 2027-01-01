package dev.pane;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Knows mods that do what Pane already does. They are matched on their mod id or name, never on the file,
 * so a newer version is still the same mod and you are asked about it only once.
 */
final class PaneDupes {
	private static final Map<String, String> KNOWN = new HashMap<>();

	static {
		put("Zoom", "zoomify", "okzoomer", "logicalzoom", "justzoom", "wizoom", "zoom");
		put("Fullbright", "fullbright", "gammautils", "fullbrightness", "boostedbrightness");
		put("3D Skin Layers", "skinlayers3d", "3dskinlayers");
		put("Keystrokes", "keystrokes", "keystrokeshud", "keystrokesmod");
		put("Armor HUD", "armorhud", "armourhud", "betterarmorhud");
		put("Effects HUD", "statuseffecttimer", "statuseffecthud", "statuseffectbars", "potioneffects", "effecttimer");
		put("FPS", "fpsdisplay", "fpshud", "showfps");
		put("Ping", "pingdisplay", "pinghud");
		put("CPS", "cpsdisplay", "cpsmod", "cpshud");
		put("Coordinates", "coordinatesdisplay", "coordinateshud", "coordshud");
		put("Arrows/totems", "totemcounter", "arrowcounter", "totemhud");
	}

	private PaneDupes() {
	}

	private static void put(String feature, String... names) {
		for (String n : names) {
			KNOWN.put(n, feature);
		}
	}

	private static String plain(String s) {
		return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	/** What Pane has that this mod does too, or null. */
	static String feature(PaneMods.Info mod) {
		if (mod.id().equals("pane")) {
			return null;
		}
		String found = KNOWN.get(plain(mod.id()));
		return found != null ? found : KNOWN.get(plain(mod.name()));
	}

	/** The next mod you have not been asked about, or null. */
	static PaneMods.Info ask() {
		for (PaneMods.Info mod : PaneMods.list()) {
			if (feature(mod) != null && !PaneConfig.get().dupesSeen.contains(mod.id())
					&& PaneRemover.jar(mod.id()) != null) {
				return mod;
			}
		}
		return null;
	}

	static void answered(String id) {
		PaneConfig.get().dupesSeen.add(id);
		PaneConfig.save();
	}
}
