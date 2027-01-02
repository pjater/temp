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
		put("Food Info", "appleskin");
		put("Smelt Meter", "fuelinfo");
		put("Head Radar", "locatorheads");
		put("Box Preview", "shulkerboxtooltip");
		put("Low Fire", "lowfire");
		put("Low Shield", "lowshield", "lowershield", "lowershields");
		put("Chat Timestamps", "chattimestamps", "chatpatches");
		put("Custom Crosshair", "customcrosshair", "customcrosshairmod", "crosshairmod",
			"crosshairaddons", "crosshairoverhaul", "dynamiccrosshair", "crosshairindicator");
		put("Health Bars", "healthindicators", "neat", "torohealth");
		put("Map Peek", "mapinslot", "mapinslots", "mapsinslots");
		put("Chat Avatars", "chatheads", "chat_heads");
		put("Zoom", "zoomify", "okzoomer", "logicalzoom", "justzoom", "wizoom", "zoom");
		put("Fullbright", "fullbright", "gammautils", "fullbrightness", "boostedbrightness");
		put("3D Skin Layers", "skinlayers3d", "3dskinlayers");
		put("Keystrokes", "keystrokes", "keystrokeshud", "keystrokesmod");
		put("Armor HUD", "armorhud", "armourhud", "betterarmorhud", "ukusarmorhud");
		put("Effects HUD", "statuseffecttimer", "statuseffecthud", "statuseffectbars", "potioneffects", "effecttimer");
		put("FPS", "fpsdisplay", "fpshud", "showfps");
		put("Ping", "pingdisplay", "pinghud");
		put("CPS", "cpsdisplay", "cpsmod", "cpshud");
		put("Coordinates", "coordinatesdisplay", "coordinateshud", "coordshud");
		put("Arrows/totems", "totemcounter", "arrowcounter", "totemhud");
		put("Installing in game", "easyinstall", "resourcify", "moddownloader", "modmanager", "modbrowser",
			"packdownloader");
		put("Account switching", "ias", "inGameAccountSwitcher", "accountswitcher", "authme", "reauth");
		put("Screenshot gallery", "screenshotviewer", "screenshotmanager", "betterscreenshots");
		put("Skin wardrobe", "skinshuffle", "wardrobe", "skinswapper");
		put("Custom main menu", "fancymenu", "custommainmenu");
		put("Pack manager", "resourcepackorganizer");
		put("Loading Screen", "rrls", "removereloadingscreen");
		// mods that bundle many things
		put("HUD mods", "minihud", "kronhud", "evergreenhud");
		put("HUD mods, Zoom, Fullbright", "axolotlclient");
		put("Skin wardrobe, Screenshot gallery, Installing in game, Zoom", "essential", "essentials",
			"essentialcontainer", "essentialloader", "essentialmod");
	}

	private PaneDupes() {
	}

	private static void put(String features, String... names) {
		for (String n : names) {
			KNOWN.put(plain(n), features);
		}
	}

	private static String plain(String s) {
		return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	/** Words in an id or name that give a feature away, for mods that are not in the list. */
	private static final String[][] WORDS = {{"zoom", "Zoom"}, {"fullbright", "Fullbright"},
		{"keystroke", "Keystrokes"}, {"armorhud", "Armor HUD"}, {"armourhud", "Armor HUD"},
		{"skinlayers", "3D Skin Layers"}, {"accountswitch", "Account switching"},
		{"resourcify", "Installing in game"}, {"easyinstall", "Installing in game"},
		{"crosshair", "Custom Crosshair"}, {"healthbar", "Health Bars"}, {"healthindicator", "Health Bars"},
		{"damageindicator", "Health Bars"}, {"appleskin", "Food Info"}, {"shulkerboxtooltip", "Box Preview"},
		{"shulkertooltip", "Box Preview"}, {"chatheads", "Chat Avatars"}, {"chattimestamp", "Chat Timestamps"},
		{"lowfire", "Low Fire"}, {"lowshield", "Low Shield"}, {"totemtweak", "Totem Pop"},
		{"smalltotem", "Totem Pop"}, {"armorstatus", "Armor HUD"}, {"durabilityviewer", "Armor HUD"},
		{"statuseffect", "Effects HUD"}, {"potiontimer", "Effects HUD"}, {"screenshot", "Screenshot gallery"},
		{"pinghud", "Ping"}, {"fpsdisplay", "FPS"}, {"coordinates", "Coordinates"}};

	/** What Pane has that this mod does too, or null. */
	static String feature(PaneMods.Info mod) {
		if (mod.id().equals("pane") || mod.library() && !mod.id().startsWith("essential")) {
			return null;
		}
		String id = plain(mod.id());
		String name = plain(mod.name());
		String found = KNOWN.containsKey(id) ? KNOWN.get(id) : KNOWN.get(name);
		if (found != null) {
			return found;
		}
		for (String[] word : WORDS) {
			if (id.contains(word[0]) || name.contains(word[0])) {
				return word[1];
			}
		}
		return null;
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
