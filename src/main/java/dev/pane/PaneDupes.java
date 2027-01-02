package dev.pane;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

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
		put("Capes (your own only)", "capes", "minecraftcapes", "advancedcapes", "customcapes", "capesmod",
			"ofcapes", "optifinecapes", "cosmetica");
		put("3D Skin Layers", "skinlayers");
		put("Zoom", "ok_zoomer", "zoomer");
		put("Fullbright", "gamma", "nightvision", "fullbrightnesstoggle");
		put("Totem Pop", "totemtweaks", "totemsmall", "smalltotems", "popanimation");
		put("Armor HUD", "armorstatushud", "durabilityhud", "detailedarmorbar");
		put("Warnings", "durabilityalert", "durabilitynotifier", "lowdurabilityalert", "toolbreakwarning");
		put("Chat Timestamps", "timestamps", "chattime");
		put("Skin wardrobe", "skinchanger", "customskinchanger", "fabrictailorgui");
		put("Screenshot gallery", "screenshotgallery", "fzzyscreenshots");
		put("Map Peek", "mappreview", "maptooltip");
		put("Box Preview", "containerpreview", "previewshulker");
		put("Coordinates", "coordinates", "xyzhud");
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

	/** Whole words of an id or name; as a part of a longer word they say nothing ("landscape", "escape"). */
	private static final String[][] WHOLE = {{"cape", "Capes (your own only)"}, {"capes", "Capes (your own only)"},
		{"zoomer", "Zoom"}, {"gamma", "Fullbright"},
		{"coords", "Coordinates"}, {"wardrobe", "Skin wardrobe"}};

	/** What a mod says it does, for names that give nothing away. Kept narrow: a wrong hit is worse than none. */
	private static final Object[][] SAYS = {
		says("Capes (your own only)", "(adds?|custom|use|wear|change|show)s? (your (own )?|custom )?capes?\\b"),
		says("Zoom", "\\b(adds?|a) (a )?(simple |smooth |configurable )?zoom (key|feature|mod)"),
		says("Fullbright", "\\bfull ?bright(ness)?\\b"),
		says("3D Skin Layers", "3d (model )?(of the )?(player )?skin ?layers?"),
		says("Keystrokes", "\\bkey ?strokes\\b"),
		says("Armor HUD", "armou?r (and [a-z]+ )?(hud|durability (hud|on (your |the )?screen))"),
		says("Effects HUD", "(potion|status) effects? (timers?|duration|hud)"),
		says("Box Preview", "(preview|tooltip)[a-z ]{0,30}shulker|shulker[a-z ]{0,30}(preview|tooltip)"),
		says("Food Info", "(food|hunger)[a-z /]{0,20}saturation|saturation[a-z ]{0,20}(tooltip|hud)"),
		says("Chat Avatars", "(player )?(heads?|faces?) (next to|in|before) (the )?chat"),
		says("Chat Timestamps", "time ?stamps? (to|in) (the |your )?chat|chat time ?stamps?"),
		says("Custom Crosshair", "(custom|customi[sz]e)[a-z ]{0,20}crosshair"),
		says("Health Bars", "health ?(bars?|indicators?) (above|over)"),
		says("Loading Screen", "(remove|replace|customi[sz]e)s? (the )?(resource )?(re)?loading screen"),
		says("Screenshot gallery", "(view|browse|manage)[a-z ]{0,20}screenshots"),
		says("Skin wardrobe", "(change|switch)[a-z ]{0,15}skins? (in[- ]?game|from the)")};

	/** Mods whose name points at a feature of Pane but that do something else. */
	private static final String[] NOT = {"waveycapes", "waveycape", "screenshottoclipboard", "gammacorrection"};

	private static Object[] says(String feature, String pattern) {
		return new Object[] {feature, Pattern.compile(pattern)};
	}

	private static boolean hasWord(String text, String word) {
		for (String part : text.split("(?<=[a-z])(?=[A-Z])|[^A-Za-z0-9]+")) {
			if (part.equalsIgnoreCase(word)) {
				return true;
			}
		}
		return false;
	}

	/** What Pane has that this mod does too, or null. */
	static String feature(PaneMods.Info mod) {
		// installed mods do not change while the game runs, and the list asks this every frame
		return FOUND.computeIfAbsent(mod.id(), id -> Optional.ofNullable(find(mod))).orElse(null);
	}

	private static final Map<String, Optional<String>> FOUND = new HashMap<>();

	private static String find(PaneMods.Info mod) {
		if (mod.id().equals("pane") || mod.library() && !mod.id().startsWith("essential")) {
			return null;
		}
		String id = plain(mod.id());
		String name = plain(mod.name());
		String found = KNOWN.containsKey(id) ? KNOWN.get(id) : KNOWN.get(name);
		if (found != null) {
			return found;
		}
		for (String other : NOT) {
			if (id.equals(other) || name.equals(other)) {
				return null;
			}
		}
		for (String[] word : WHOLE) {
			if (hasWord(mod.id(), word[0]) || hasWord(mod.name(), word[0])) {
				return word[1];
			}
		}
		for (String[] word : WORDS) {
			if (id.contains(word[0]) || name.contains(word[0])) {
				return word[1];
			}
		}
		String description = mod.description().toLowerCase(Locale.ROOT);
		for (Object[] said : SAYS) {
			if (((Pattern) said[1]).matcher(description).find()) {
				return (String) said[0];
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
