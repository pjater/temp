package dev.pane;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The settings of one client mod: a header with its switch, then grouped rows. The Mods tab and the HUD editor
 * both use this, so the two look and behave the same.
 */
final class PaneModPanel {
	private static final float ROW = 24f;

	private enum Kind {
		SECTION, SLIDER, SWITCH, CHOICE, COLORS, KEY, BUTTON, NOTE
	}

	private static final class Row {
		Kind kind;
		String icon;
		String label;
		String value;
		boolean on;
		float frac;
		int active;
		String[] options;
		Consumer<Float> slide;
		IntConsumer pick;
		Runnable run;
		/** Notes only: the colour, 0 for the normal dim text. */
		int tone;
	}

	private record Hit(float x, float y, float w, float h, Runnable action) {
		boolean has(float px, float py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private final List<Hit> hits = new ArrayList<>();
	private final PaneScroll scroll = new PaneScroll();
	private String id = "";
	private boolean armorList;
	private boolean effectList;
	private boolean playerList;
	private boolean entityList;
	private boolean binding;
	/** The slider being dragged, by its label. */
	private String held;
	private float heldX;
	private float heldW = 1f;
	private Consumer<Float> heldSet;
	private long shownAt;
	private float mx;
	private float my;
	private float total;

	String id() {
		return id;
	}

	void show(String mod) {
		if (!mod.equals(id)) {
			id = mod;
			binding = false;
			held = null;
			scroll.reset();
			shownAt = System.currentTimeMillis();
		}
	}

	static PaneHud.Mod hud(String id) {
		return id.startsWith("hud.") ? PaneHud.Mod.valueOf(id.substring(4)) : null;
	}

	static String name(String id) {
		PaneHud.Mod m = hud(id);
		if (m != null) {
			return m.label;
		}
		return switch (id) {
			case "layers" -> "3D Skin Layers";
			case "zoom" -> "Zoom";
			case "fullbright" -> "Fullbright";
			case "warnings" -> "Warnings";
			case "food" -> "Food Info";
			case "smelt" -> "Smelt Meter";
			case "radar" -> "Head Radar";
			case "peek" -> "Map Peek";
			case "vitals" -> "Health Bars";
			case "box" -> "Box Preview";
			case "lowfire" -> "Low Fire";
			case "lowshield" -> "Low Shield";
			case "chattime" -> "Chat Timestamps";
			case "crosshair" -> "Custom Crosshair";
			case "avatars" -> "Chat Avatars";
			case "gui" -> "Custom GUIs";
			case "loading" -> "Loading Screen";
			default -> id;
		};
	}

	static String icon(String id) {
		PaneHud.Mod m = hud(id);
		if ("gui".equals(id)) {
			return "m_box";
		}
		if ("loading".equals(id)) {
			return "m_layers";
		}
		return "m_" + (m != null ? m.name().toLowerCase() : id);
	}

	/** Null for things that cannot be switched off. */
	static Boolean enabled(String id) {
		PaneConfig cfg = PaneConfig.get();
		PaneHud.Mod m = hud(id);
		if (m != null) {
			return PaneHud.state(m).on;
		}
		return switch (id) {
			case "layers" -> cfg.skinLayers;
			case "zoom" -> cfg.zoom;
			case "fullbright" -> cfg.fullbright;
			case "warnings" -> cfg.warnings;
			case "food" -> cfg.food;
			case "smelt" -> cfg.smelt;
			case "radar" -> cfg.radar;
			case "peek" -> cfg.peek;
			case "vitals" -> cfg.vitals;
			case "box" -> cfg.box;
			case "lowfire" -> cfg.lowFire;
			case "lowshield" -> cfg.lowShield;
			case "chattime" -> cfg.chatTime;
			case "crosshair" -> cfg.crosshair;
			case "avatars" -> cfg.chatAvatars;
			case "gui" -> cfg.themedGuis;
			case "loading" -> cfg.loading;
			default -> null;
		};
	}

	static void flip(String id) {
		PaneConfig cfg = PaneConfig.get();
		PaneHud.Mod m = hud(id);
		if (m != null) {
			PaneHud.state(m).on = !PaneHud.state(m).on;
		} else {
			switch (id) {
				case "layers" -> cfg.skinLayers = !cfg.skinLayers;
				case "zoom" -> cfg.zoom = !cfg.zoom;
				case "fullbright" -> cfg.fullbright = !cfg.fullbright;
				case "warnings" -> cfg.warnings = !cfg.warnings;
				case "food" -> cfg.food = !cfg.food;
				case "smelt" -> cfg.smelt = !cfg.smelt;
				case "radar" -> cfg.radar = !cfg.radar;
				case "peek" -> cfg.peek = !cfg.peek;
				case "vitals" -> cfg.vitals = !cfg.vitals;
				case "box" -> cfg.box = !cfg.box;
				case "lowfire" -> cfg.lowFire = !cfg.lowFire;
				case "lowshield" -> cfg.lowShield = !cfg.lowShield;
				case "chattime" -> cfg.chatTime = !cfg.chatTime;
				case "crosshair" -> cfg.crosshair = !cfg.crosshair;
				case "avatars" -> cfg.chatAvatars = !cfg.chatAvatars;
				case "gui" -> cfg.themedGuis = !cfg.themedGuis;
				case "loading" -> cfg.loading = !cfg.loading;
				default -> {
				}
			}
		}
		PaneConfig.save();
	}

	private static Row row(List<Row> out, Kind kind, String icon, String label) {
		Row r = new Row();
		r.kind = kind;
		r.icon = icon;
		r.label = label;
		out.add(r);
		return r;
	}

	private static void section(List<Row> out, String label) {
		row(out, Kind.SECTION, null, label);
	}

	private static void slider(List<Row> out, String icon, String label, String value, float frac, Consumer<Float> set) {
		Row r = row(out, Kind.SLIDER, icon, label);
		r.value = value;
		r.frac = PaneAnim.clamp01(frac);
		r.slide = set;
	}

	private static void toggle(List<Row> out, String icon, String label, boolean on, Runnable run) {
		Row r = row(out, Kind.SWITCH, icon, label);
		r.on = on;
		r.run = run;
	}

	private static void choice(List<Row> out, String icon, String label, int active, IntConsumer pick,
			String... options) {
		Row r = row(out, Kind.CHOICE, icon, label);
		r.active = active;
		r.pick = pick;
		r.options = options;
	}

	private void key(List<Row> out) {
		row(out, Kind.KEY, "key", "Key").value = binding ? "Press a key..." : PaneBinds.keyName(id);
		List<String> clashes = PaneBinds.clashes(id);
		if (!clashes.isEmpty()) {
			row(out, Kind.NOTE, null, "Also used by: " + String.join(", ", clashes)).tone = PaneUi.YELLOW;
		}
	}

	private List<Row> rows() {
		PaneConfig cfg = PaneConfig.get();
		List<Row> out = new ArrayList<>();
		PaneHud.Mod mod = hud(id);
		if (mod != null) {
			PaneConfig.Hud hud = PaneHud.state(mod);
			float scale = PaneHud.scale(mod);
			section(out, "Look");
			slider(out, "size", "Size", Math.round(scale * 100f) + "%", (scale - 0.5f) / 1.5f,
				v -> hud.scale = 0.5f + Math.round(v * 15f) / 10f);
			choice(out, "style", "Style", PaneHud.style(mod), i -> hud.style = i, mod.styles);
			toggle(out, "background", "Background", hud.background, () -> hud.background = !hud.background);
			Row colors = row(out, Kind.COLORS, "color", "Text colour");
			colors.active = Math.floorMod(hud.color, PaneHud.COLOR_NAMES.length);
			colors.pick = i -> hud.color = i;
			int style = PaneHud.style(mod);
			if (mod == PaneHud.Mod.ARMOR) {
				section(out, "Content");
				toggle(out, "m_armor", "Progress bars", hud.bar, () -> hud.bar = !hud.bar);
				toggle(out, "m_armor", "Numbers", hud.numbers, () -> hud.numbers = !hud.numbers);
				toggle(out, "m_armor", "Hide empty slots", hud.hideEmpty, () -> hud.hideEmpty = !hud.hideEmpty);
				if (PaneHud.vanilla(mod)) {
					toggle(out, "m_armor", "Upright", hud.vertical, () -> hud.vertical = !hud.vertical);
				}
			}
			if (mod == PaneHud.Mod.EFFECTS) {
				section(out, "Content");
				toggle(out, "m_effects", "Timer", hud.timer, () -> hud.timer = !hud.timer);
				// the Text style has no bar
				if (style != 2) {
					toggle(out, "m_effects", "Time bar", hud.bar, () -> hud.bar = !hud.bar);
				}
			}
			if (mod == PaneHud.Mod.COORDS) {
				section(out, "Content");
				toggle(out, "compass", "Direction", hud.facing, () -> hud.facing = !hud.facing);
				toggle(out, "biome", "Biome", hud.biome, () -> hud.biome = !hud.biome);
			}
			if (mod == PaneHud.Mod.TOTEMS) {
				totemPop(out, cfg);
			}
			section(out, "Controls");
			key(out);
			choice(out, "mode", "Key mode", hud.hold ? 1 : 0, i -> hud.hold = i == 1, "Toggle", "Hold");
			return out;
		}
		switch (id) {
			case "food" -> food(out, cfg);
			case "smelt" -> smelt(out, cfg);
			case "radar" -> radar(out, cfg);
			case "peek" -> peek(out, cfg);
			case "vitals" -> vitals(out, cfg);
			case "box" -> box(out, cfg);
			case "lowfire" -> lowFire(out, cfg);
			case "lowshield" -> lowShield(out, cfg);
			case "chattime" -> chatTime(out, cfg);
			case "crosshair" -> crosshair(out, cfg);
			case "avatars" -> avatars(out, cfg);
			case "gui" -> row(out, Kind.NOTE, null,
				"Pane's own look for inventories, chests and other game screens.");
			case "loading" -> {
				row(out, Kind.NOTE, null, "Replaces the game's loading screens. Off shows the vanilla ones.");
				if (FabricLoader.getInstance().isModLoaded("rrls")) {
					row(out, Kind.NOTE, null, "Remove Reloading Screen is installed and wins for reloading. "
						+ "Delete that mod to use this one there.");
				}
				section(out, "Show");
				toggle(out, "m_layers", "Background", cfg.loadingBackground,
					() -> cfg.loadingBackground = !cfg.loadingBackground);
				toggle(out, "m_layers", "Logo", cfg.loadingLogo, () -> cfg.loadingLogo = !cfg.loadingLogo);
				toggle(out, "m_layers", "Name", cfg.loadingName, () -> cfg.loadingName = !cfg.loadingName);
				toggle(out, "m_layers", "Text", cfg.loadingText, () -> cfg.loadingText = !cfg.loadingText);
				toggle(out, "m_layers", "Loading bar", cfg.loadingBar, () -> cfg.loadingBar = !cfg.loadingBar);
				toggle(out, "m_layers", "Percentage", cfg.loadingPercent,
					() -> cfg.loadingPercent = !cfg.loadingPercent);
				toggle(out, "m_layers", "Block island", cfg.loadingIsland,
					() -> cfg.loadingIsland = !cfg.loadingIsland);
			}
			case "layers" -> {
				section(out, "Look");
				slider(out, "size", "Thickness", Math.round(cfg.layersDepth * 100) + "%", cfg.layersDepth - 1f,
					v -> cfg.layersDepth = 1f + Math.round(v * 10f) / 10f);
				slider(out, "distance", "Distance", cfg.layersDistance + " blocks", (cfg.layersDistance - 8) / 56f,
					v -> cfg.layersDistance = 8 + Math.round(v * 56f));
				section(out, "Parts");
				toggle(out, "m_layers", "Hat", cfg.layersHat, () -> cfg.layersHat = !cfg.layersHat);
				toggle(out, "m_layers", "Jacket", cfg.layersJacket, () -> cfg.layersJacket = !cfg.layersJacket);
				toggle(out, "m_layers", "Sleeves", cfg.layersSleeves, () -> cfg.layersSleeves = !cfg.layersSleeves);
				toggle(out, "m_layers", "Pants", cfg.layersPants, () -> cfg.layersPants = !cfg.layersPants);
				section(out, "Controls");
				key(out);
			}
			case "zoom" -> {
				row(out, Kind.NOTE, null, "Scroll while zooming to go further.");
				section(out, "Controls");
				key(out);
				choice(out, "mode", "Key mode", cfg.zoomHold ? 1 : 0, i -> cfg.zoomHold = i == 1, "Toggle", "Hold");
			}
			case "fullbright" -> {
				row(out, Kind.NOTE, null, "Lights up caves and nights.");
				section(out, "Controls");
				key(out);
				choice(out, "mode", "Key mode", cfg.fullbrightHold ? 1 : 0, i -> cfg.fullbrightHold = i == 1,
					"Toggle", "Hold");
			}
			case "warnings" -> {
				section(out, "Warn me when");
				toggle(out, "m_armor", "Gear is almost broken", cfg.warnArmor, () -> cfg.warnArmor = !cfg.warnArmor);
				Row custom = row(out, Kind.BUTTON, "m_armor",
					armorList ? "Hide armor items" : "Customize armor items");
				custom.run = () -> armorList = !armorList;
				if (armorList) {
					armorItems(out, cfg);
				}
				toggle(out, "m_totems", "Totems run out", cfg.warnTotem, () -> cfg.warnTotem = !cfg.warnTotem);
				toggle(out, "m_effects", "An effect is ending", cfg.warnEffect,
					() -> cfg.warnEffect = !cfg.warnEffect);
				Row effects = row(out, Kind.BUTTON, "m_effects",
					effectList ? "Hide effects" : "Customize effects");
				effects.run = () -> effectList = !effectList;
				if (effectList) {
					for (StatusEffect effect : Registries.STATUS_EFFECT) {
						String key = Registries.STATUS_EFFECT.getId(effect).toString();
						toggle(out, "m_effects", effect.getName().getString(), !cfg.warnEffectOff.contains(key), () -> {
							if (!cfg.warnEffectOff.remove(key)) {
								cfg.warnEffectOff.add(key);
							}
						});
					}
				}
				section(out, "Effects that came from");
				toggle(out, "m_effects", "Your potions", cfg.warnFromPotion,
					() -> cfg.warnFromPotion = !cfg.warnFromPotion);
				toggle(out, "m_effects", "Golden apples, food", cfg.warnFromFood,
					() -> cfg.warnFromFood = !cfg.warnFromFood);
				toggle(out, "m_totems", "Totem", cfg.warnFromTotem, () -> cfg.warnFromTotem = !cfg.warnFromTotem);
				toggle(out, "m_effects", "Other (commands, mobs)", cfg.warnFromOther,
					() -> cfg.warnFromOther = !cfg.warnFromOther);
				section(out, "Limits");
				slider(out, "m_armor", "Armor left", cfg.warnArmorPercent + "%", (cfg.warnArmorPercent - 5) / 45f,
					v -> cfg.warnArmorPercent = 5 + Math.round(v * 9f) * 5);
				slider(out, "m_effects", "Effect time", cfg.warnEffectSeconds + "s", (cfg.warnEffectSeconds - 5) / 55f,
					v -> cfg.warnEffectSeconds = 5 + Math.round(v * 11f) * 5);
				section(out, "How");
				toggle(out, "m_warnings", "Red message", cfg.warnPill, () -> cfg.warnPill = !cfg.warnPill);
				toggle(out, "m_armor", "Marker at armor", cfg.warnMarker, () -> cfg.warnMarker = !cfg.warnMarker);
				toggle(out, "m_armor", "Fly-in animation", cfg.warnFly, () -> cfg.warnFly = !cfg.warnFly);
				toggle(out, "m_effects", "Effect fly-in", cfg.warnEffectFly,
					() -> cfg.warnEffectFly = !cfg.warnEffectFly);
				toggle(out, "sound", "Alarm sound", cfg.warnSound, () -> cfg.warnSound = !cfg.warnSound);
				choice(out, "style", "Message", cfg.warnStyle, i -> cfg.warnStyle = i, PaneWarnings.STYLES);
				choice(out, "sound", "Sound", cfg.warnTone, i -> {
					cfg.warnTone = i;
					PaneWarnings.preview();
				}, PaneWarnings.TONES);
				Row test = row(out, Kind.BUTTON, "m_warnings", "Show an example");
				test.run = PaneWarnings::example;
			}
			default -> {
			}
		}
		return out;
	}

	/** What happens on screen when a totem is used; only while the Totems mod is on. */
	private static void totemPop(List<Row> out, PaneConfig cfg) {
		section(out, "Totem pop");
		toggle(out, "m_totems", "Item animation", cfg.totemPop, () -> cfg.totemPop = !cfg.totemPop);
		if (cfg.totemPop) {
			slider(out, "size", "Animation size", Math.round(cfg.totemSize * 100f) + "%", (cfg.totemSize - 0.2f) / 0.8f,
				v -> cfg.totemSize = 0.2f + Math.round(v * 16f) / 20f);
		}
		toggle(out, "m_totems", "Particles", cfg.totemParticles, () -> cfg.totemParticles = !cfg.totemParticles);
		choice(out, "m_totems", "Hide for", cfg.totemOthers ? 1 : 0, i -> cfg.totemOthers = i == 1, "Me", "Everyone");
		row(out, Kind.NOTE, null, "\"Hide for\" is about the particles: the item animation only shows for yourself.");
	}

	private static void avatars(List<Row> out, PaneConfig cfg) {
		if (PaneAvatars.otherMod()) {
			row(out, Kind.NOTE, null, "Chat Heads is installed, so Chat Avatars stays out of its way. Remove Chat "
				+ "Heads to use this.").tone = PaneUi.YELLOW;
		}
		row(out, Kind.NOTE, null, "Changes show on new messages.");
		section(out, "Look");
		choice(out, "m_avatars", "Place", cfg.avatarAtStart ? 1 : 0, i -> cfg.avatarAtStart = i == 1, "Name", "Start");
		toggle(out, "m_avatars", "Hat layer", cfg.avatarHat, () -> cfg.avatarHat = !cfg.avatarHat);
		toggle(out, "m_avatars", "Space after face", cfg.avatarSpace, () -> cfg.avatarSpace = !cfg.avatarSpace);
		toggle(out, "background", "Shadow", cfg.avatarShadow, () -> cfg.avatarShadow = !cfg.avatarShadow);
		section(out, "Which messages");
		toggle(out, "m_avatars", "Your own", cfg.avatarOwn, () -> cfg.avatarOwn = !cfg.avatarOwn);
		toggle(out, "m_avatars", "Server messages", cfg.avatarServer, () -> cfg.avatarServer = !cfg.avatarServer);
	}

	private void radar(List<Row> out, PaneConfig cfg) {
		row(out, Kind.NOTE, null, "Shows on the locator bar, so the server has to have that bar on.");
		section(out, "Heads");
		toggle(out, "m_radar", "Show heads", cfg.radarHeads, () -> cfg.radarHeads = !cfg.radarHeads);
		slider(out, "size", "Head size", cfg.radarSize + " px", (cfg.radarSize - 5) / 11f,
			v -> cfg.radarSize = 5 + Math.round(v * 11f));
		toggle(out, "m_radar", "Hat layer", cfg.radarHat, () -> cfg.radarHat = !cfg.radarHat);
		choice(out, "m_radar", "Names", cfg.radarNames, i -> cfg.radarNames = i, "Never", "Always", "Look", "Tab");
		section(out, "Border");
		choice(out, "style", "Border", cfg.radarBorder, i -> cfg.radarBorder = i, "Off", "Team", "Colour");
		slider(out, "size", "Thickness", cfg.radarThickness + " px", (cfg.radarThickness - 1) / 2f,
			v -> cfg.radarThickness = 1 + Math.round(v * 2f));
		Row edge = row(out, Kind.COLORS, "color", "Border colour");
		edge.active = Math.floorMod(cfg.radarColor, PaneHud.COLOR_NAMES.length);
		edge.pick = i -> cfg.radarColor = i;
		section(out, "Compass");
		toggle(out, "compass", "Compass letters", cfg.radarCompass, () -> cfg.radarCompass = !cfg.radarCompass);
		toggle(out, "background", "Letter shadow", cfg.radarCompassShadow,
			() -> cfg.radarCompassShadow = !cfg.radarCompassShadow);
		Row letters = row(out, Kind.COLORS, "color", "Letter colour");
		letters.active = Math.floorMod(cfg.radarCompassColor, PaneHud.COLOR_NAMES.length);
		letters.pick = i -> cfg.radarCompassColor = i;
		section(out, "Players");
		Row list = row(out, Kind.BUTTON, "m_radar", playerList ? "Hide players" : "Choose players");
		list.run = () -> playerList = !playerList;
		if (playerList) {
			radarPlayers(out, cfg);
		}
	}

	private static void radarPlayers(List<Row> out, PaneConfig cfg) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.getNetworkHandler() == null || client.player == null) {
			row(out, Kind.NOTE, null, "Join a server to see its players here.");
			return;
		}
		for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
			String key = entry.getProfile().id().toString();
			if (!entry.getProfile().id().equals(client.player.getUuid())) {
				toggle(out, "m_radar", entry.getProfile().name(), !cfg.radarHidden.contains(key), () -> {
					if (!cfg.radarHidden.remove(key)) {
						cfg.radarHidden.add(key);
					}
				});
			}
		}
	}

	private void vitals(List<Row> out, PaneConfig cfg) {
		row(out, Kind.NOTE, null, "Only for what you can see: never through walls.");
		section(out, "Who");
		toggle(out, "m_vitals", "Players", cfg.vitalsPlayers, () -> cfg.vitalsPlayers = !cfg.vitalsPlayers);
		toggle(out, "m_vitals", "Hostile mobs", cfg.vitalsHostile, () -> cfg.vitalsHostile = !cfg.vitalsHostile);
		toggle(out, "m_vitals", "Other mobs", cfg.vitalsPassive, () -> cfg.vitalsPassive = !cfg.vitalsPassive);
		toggle(out, "m_vitals", "Armor stands", cfg.vitalsStands, () -> cfg.vitalsStands = !cfg.vitalsStands);
		toggle(out, "m_vitals", "Boats and minecarts", cfg.vitalsVehicles,
			() -> cfg.vitalsVehicles = !cfg.vitalsVehicles);
		toggle(out, "m_vitals", "Other entities (name)", cfg.vitalsOther, () -> cfg.vitalsOther = !cfg.vitalsOther);
		Row kinds = row(out, Kind.BUTTON, "m_vitals", entityList ? "Hide kinds" : "Choose kinds nearby");
		kinds.run = () -> entityList = !entityList;
		if (entityList) {
			PaneVitals.nearby().forEach((key, name) -> toggle(out, "m_vitals", name,
				!cfg.vitalsHidden.contains(key), () -> {
					if (!cfg.vitalsHidden.remove(key)) {
						cfg.vitalsHidden.add(key);
					}
				}));
		}
		section(out, "When");
		choice(out, "mode", "Show", cfg.vitalsShow, i -> cfg.vitalsShow = i, "All", "Hurt", "Looking");
		slider(out, "distance", "Distance", cfg.vitalsRange + " blocks", (cfg.vitalsRange - 8) / 56f,
			v -> cfg.vitalsRange = 8 + Math.round(v * 14f) * 4);
		section(out, "Look");
		choice(out, "style", "Style", cfg.vitalsStyle, i -> cfg.vitalsStyle = i, "Bar", "Number", "Hearts",
			"Vanilla");
		choice(out, "m_vitals", "Text on bar", cfg.vitalsValue, i -> cfg.vitalsValue = i, "Off", "Health", "%");
		slider(out, "size", "Bar width", cfg.vitalsWidth + " px", (cfg.vitalsWidth - 20) / 60f,
			v -> cfg.vitalsWidth = 20 + Math.round(v * 12f) * 5);
		slider(out, "size", "Bar height", cfg.vitalsHeight + " px", (cfg.vitalsHeight - 2) / 6f,
			v -> cfg.vitalsHeight = 2 + Math.round(v * 6f));
		slider(out, "distance", "Height above", Math.round(cfg.vitalsLift * 10f) / 10f + " blocks",
			cfg.vitalsLift / 1.5f, v -> cfg.vitalsLift = Math.round(v * 15f) / 10f);
		choice(out, "distance", "When far", cfg.vitalsScaleMode, i -> cfg.vitalsScaleMode = i, "Same", "Smaller",
			"True size");
		toggle(out, "background", "Background", cfg.vitalsBackground,
			() -> cfg.vitalsBackground = !cfg.vitalsBackground);
		toggle(out, "m_vitals", "Name", cfg.vitalsName, () -> cfg.vitalsName = !cfg.vitalsName);
		toggle(out, "m_armor", "Armor points", cfg.vitalsArmor, () -> cfg.vitalsArmor = !cfg.vitalsArmor);
		if (cfg.vitalsArmor) {
			choice(out, "style", "Armor look", cfg.vitalsArmorStyle, i -> cfg.vitalsArmorStyle = i, "Badge",
				"Vanilla", "Text");
		}
		toggle(out, "color", "Colour follows health", cfg.vitalsByHealth,
			() -> cfg.vitalsByHealth = !cfg.vitalsByHealth);
		if (!cfg.vitalsByHealth) {
			Row colors = row(out, Kind.COLORS, "color", "Colour");
			colors.active = Math.floorMod(cfg.vitalsColor, PaneHud.COLOR_NAMES.length);
			colors.pick = i -> cfg.vitalsColor = i;
		}
	}

	private static void lowFire(List<Row> out, PaneConfig cfg) {
		section(out, "Fire on your screen");
		slider(out, "size", "Lower by", cfg.lowFireDrop + "%", cfg.lowFireDrop / 60f,
			v -> cfg.lowFireDrop = Math.round(v * 12f) * 5);
		toggle(out, "m_lowfire", "Hide completely", cfg.lowFireHide, () -> cfg.lowFireHide = !cfg.lowFireHide);
		toggle(out, "m_lowfire", "Hide with Fire Resistance", cfg.lowFireImmune,
			() -> cfg.lowFireImmune = !cfg.lowFireImmune);
	}

	private static void lowShield(List<Row> out, PaneConfig cfg) {
		section(out, "Shield in your view");
		slider(out, "size", "Lower when held", cfg.lowShieldIdle + "%", cfg.lowShieldIdle / 60f,
			v -> cfg.lowShieldIdle = Math.round(v * 12f) * 5);
		slider(out, "size", "Lower when blocking", cfg.lowShieldBlocking + "%", cfg.lowShieldBlocking / 60f,
			v -> cfg.lowShieldBlocking = Math.round(v * 12f) * 5);
	}

	private static void chatTime(List<Row> out, PaneConfig cfg) {
		row(out, Kind.NOTE, null, "Changes show on new messages.");
		section(out, "Time");
		choice(out, "mode", "Format", cfg.chatFormat, i -> cfg.chatFormat = i, "14:05", "14:05:09", "2:05 PM");
		toggle(out, "m_chattime", "Brackets", cfg.chatBrackets, () -> cfg.chatBrackets = !cfg.chatBrackets);
		Row colors = row(out, Kind.COLORS, "color", "Time colour");
		colors.active = Math.floorMod(cfg.chatColor, PaneHud.COLOR_NAMES.length);
		colors.pick = i -> cfg.chatColor = i;
		section(out, "Messages");
		toggle(out, "m_chattime", "Stack repeats", cfg.chatStack, () -> cfg.chatStack = !cfg.chatStack);
		slider(out, "size", "History", cfg.chatHistory + " lines", (cfg.chatHistory - 100) / 900f,
			v -> cfg.chatHistory = 100 + Math.round(v * 9f) * 100);
	}

	private static void crosshair(List<Row> out, PaneConfig cfg) {
		section(out, "Shape");
		choice(out, "style", "Shape", cfg.crosshairShape, i -> cfg.crosshairShape = i, "+", "T", "Circle", "Box",
			"Dot");
		slider(out, "size", "Length", cfg.crosshairSize + " px", (cfg.crosshairSize - 1) / 11f,
			v -> cfg.crosshairSize = 1 + Math.round(v * 11f));
		slider(out, "distance", "Gap", cfg.crosshairGap + " px", cfg.crosshairGap / 8f,
			v -> cfg.crosshairGap = Math.round(v * 8f));
		slider(out, "size", "Thickness", cfg.crosshairThickness + " px", (cfg.crosshairThickness - 1) / 3f,
			v -> cfg.crosshairThickness = 1 + Math.round(v * 3f));
		toggle(out, "m_crosshair", "Centre dot", cfg.crosshairDot, () -> cfg.crosshairDot = !cfg.crosshairDot);
		section(out, "Look");
		toggle(out, "background", "Outline", cfg.crosshairOutline,
			() -> cfg.crosshairOutline = !cfg.crosshairOutline);
		Row colors = row(out, Kind.COLORS, "color", "Colour");
		colors.active = Math.floorMod(cfg.crosshairColor, PaneHud.COLOR_NAMES.length);
		colors.pick = i -> cfg.crosshairColor = i;
		toggle(out, "m_crosshair", "Change on a target", cfg.crosshairAim,
			() -> cfg.crosshairAim = !cfg.crosshairAim);
		Row aim = row(out, Kind.COLORS, "color", "Target colour");
		aim.active = Math.floorMod(cfg.crosshairAimColor, PaneHud.COLOR_NAMES.length);
		aim.pick = i -> cfg.crosshairAimColor = i;
		toggle(out, "m_crosshair", "Attack cooldown bar", cfg.crosshairCooldown,
			() -> cfg.crosshairCooldown = !cfg.crosshairCooldown);
	}

	private static void box(List<Row> out, PaneConfig cfg) {
		row(out, Kind.NOTE, null, "Point at a shulker box to see its items. Hold Ctrl to keep it open and point inside.");
		section(out, "Preview");
		choice(out, "mode", "Show", cfg.boxWhen, i -> cfg.boxWhen = i, "Shift", "Always");
		choice(out, "style", "Layout", cfg.boxLayout, i -> cfg.boxLayout = i, "Slots", "Totals");
		toggle(out, "background", "Box colour", cfg.boxTint, () -> cfg.boxTint = !cfg.boxTint);
		choice(out, "m_box", "Text list", cfg.boxHideList ? 4 : cfg.boxListPlace, i -> {
			cfg.boxHideList = i == 4;
			if (i < 4) {
				cfg.boxListPlace = i;
			}
		}, "Above", "Below", "Left", "Right", "Off");
		toggle(out, "m_box", "Ender chest too", cfg.boxEnder, () -> cfg.boxEnder = !cfg.boxEnder);
		if (cfg.boxEnder) {
			choice(out, "m_box", "Ender text list", cfg.boxEnderList, i -> cfg.boxEnderList = i, "Above", "Below",
				"Left", "Right", "Off");
		}
		section(out, "In your inventory");
		toggle(out, "background", "Colour when opened", cfg.boxScreenTint,
			() -> cfg.boxScreenTint = !cfg.boxScreenTint);
		choice(out, "m_box", "Item on box", cfg.boxIcon, i -> cfg.boxIcon = i, "Off", "Most", "First");
	}

	private static void peek(List<Row> out, PaneConfig cfg) {
		row(out, Kind.NOTE, null, "A map shows once the game has received it, for example while you carry it.");
		section(out, "Show on");
		toggle(out, "m_peek", "Hotbar", cfg.peekHotbar, () -> cfg.peekHotbar = !cfg.peekHotbar);
		toggle(out, "m_peek", "Inventory and chests", cfg.peekInventory,
			() -> cfg.peekInventory = !cfg.peekInventory);
		section(out, "Look");
		slider(out, "size", "Map size", cfg.peekSize + " px", (cfg.peekSize - 10) / 6f,
			v -> cfg.peekSize = 10 + Math.round(v * 3f) * 2);
		toggle(out, "background", "Paper background", cfg.peekPaper, () -> cfg.peekPaper = !cfg.peekPaper);
		toggle(out, "m_peek", "Markers", cfg.peekMarkers, () -> cfg.peekMarkers = !cfg.peekMarkers);
		toggle(out, "m_peek", "Map number", cfg.peekNumber, () -> cfg.peekNumber = !cfg.peekNumber);
		toggle(out, "style", "Border", cfg.peekBorder, () -> cfg.peekBorder = !cfg.peekBorder);
		Row colors = row(out, Kind.COLORS, "color", "Border colour");
		colors.active = Math.floorMod(cfg.peekColor, PaneHud.COLOR_NAMES.length);
		colors.pick = i -> cfg.peekColor = i;
		section(out, "Large preview");
		choice(out, "m_peek", "When pointing", cfg.peekPreview, i -> cfg.peekPreview = i, "Off", "Shift", "Always");
		slider(out, "size", "Preview size", cfg.peekPreviewSize + " px", (cfg.peekPreviewSize - 64) / 96f,
			v -> cfg.peekPreviewSize = 64 + Math.round(v * 6f) * 16);
	}

	private static void smelt(List<Row> out, PaneConfig cfg) {
		row(out, Kind.NOTE, null, "Hover the flame or arrow of a furnace, or the fuel bar of a brewing stand.");
		section(out, "Show on");
		toggle(out, "m_smelt", "Furnace flame", cfg.smeltFlame, () -> cfg.smeltFlame = !cfg.smeltFlame);
		toggle(out, "m_smelt", "Furnace arrow", cfg.smeltArrow, () -> cfg.smeltArrow = !cfg.smeltArrow);
		toggle(out, "m_smelt", "Brewing stand", cfg.smeltBrew, () -> cfg.smeltBrew = !cfg.smeltBrew);
		toggle(out, "m_smelt", "Line above the screen", cfg.smeltLabel, () -> cfg.smeltLabel = !cfg.smeltLabel);
		choice(out, "m_smelt", "Fuel item tooltip", cfg.smeltTooltip, i -> cfg.smeltTooltip = i, "Off", "Shift",
			"Always");
		section(out, "Content");
		toggle(out, "m_smelt", "Count fuel in the slot", cfg.smeltCountSlot,
			() -> cfg.smeltCountSlot = !cfg.smeltCountSlot);
		choice(out, "mode", "Extra details", cfg.smeltDetails, i -> cfg.smeltDetails = i, "Shift", "Always");
		choice(out, "m_smelt", "Time as", cfg.smeltTime, i -> cfg.smeltTime = i, "Clock", "Seconds", "Ticks");
		section(out, "Look");
		Row colors = row(out, Kind.COLORS, "color", "Text colour");
		colors.active = Math.floorMod(cfg.smeltColor, PaneHud.COLOR_NAMES.length);
		colors.pick = i -> cfg.smeltColor = i;
	}

	private static void food(List<Row> out, PaneConfig cfg) {
		if (PaneFood.appleSkin()) {
			row(out, Kind.NOTE, null, "AppleSkin is installed, so Food Info stays out of its way. Remove AppleSkin "
				+ "to use this.").tone = PaneUi.YELLOW;
		}
		row(out, Kind.NOTE, null, "Hold food to see what it gives. On servers the exhaustion is unknown.");
		section(out, "Hunger bar");
		toggle(out, "m_food", "Saturation", cfg.foodSaturation, () -> cfg.foodSaturation = !cfg.foodSaturation);
		toggle(out, "m_food", "Preview held food", cfg.foodPreview, () -> cfg.foodPreview = !cfg.foodPreview);
		toggle(out, "m_food", "Also off hand", cfg.foodOffhand, () -> cfg.foodOffhand = !cfg.foodOffhand);
		toggle(out, "m_food", "Exhaustion bar", cfg.foodExhaustion, () -> cfg.foodExhaustion = !cfg.foodExhaustion);
		section(out, "Health and tooltips");
		toggle(out, "m_food", "Health preview", cfg.foodHealth, () -> cfg.foodHealth = !cfg.foodHealth);
		choice(out, "m_food", "Tooltip", cfg.foodTooltip, i -> cfg.foodTooltip = i, "Off", "Shift", "Always");
		toggle(out, "m_food", "Numbers in F3", cfg.foodNumbers, () -> cfg.foodNumbers = !cfg.foodNumbers);
		section(out, "Look");
		Row colors = row(out, Kind.COLORS, "color", "Outline");
		colors.active = Math.floorMod(cfg.foodColor, PaneHud.COLOR_NAMES.length);
		colors.pick = i -> cfg.foodColor = i;
		slider(out, "m_food", "Flashing", Math.round(cfg.foodFlash * 100f) + "%", cfg.foodFlash,
			v -> cfg.foodFlash = Math.round(v * 20f) / 20f);
		toggle(out, "m_food", "Shake with the game", cfg.foodShake, () -> cfg.foodShake = !cfg.foodShake);
		toggle(out, "style", "Pack's own food icons", cfg.foodPackIcons,
			() -> cfg.foodPackIcons = !cfg.foodPackIcons);
	}

	private static final String[][] ARMOR_KINDS = {{"leather", "Leather"}, {"copper", "Copper"},
		{"chainmail", "Chainmail"}, {"iron", "Iron"}, {"golden", "Golden"}, {"diamond", "Diamond"},
		{"netherite", "Netherite"}};
	private static final String[][] ARMOR_PARTS = {{"helmet", "Helmet"}, {"chestplate", "Chestplate"},
		{"leggings", "Leggings"}, {"boots", "Boots"}};

	private static void armorItems(List<Row> out, PaneConfig cfg) {
		for (String[] kind : ARMOR_KINDS) {
			section(out, kind[1]);
			for (String[] part : ARMOR_PARTS) {
				armorItem(out, cfg, "minecraft:" + kind[0] + "_" + part[0], kind[1] + " " + part[1]);
			}
		}
		section(out, "Other");
		armorItem(out, cfg, "minecraft:turtle_helmet", "Turtle Helmet");
		armorItem(out, cfg, "minecraft:elytra", "Elytra");
	}

	private static void armorItem(List<Row> out, PaneConfig cfg, String item, String label) {
		toggle(out, "m_armor", label, !cfg.warnArmorOff.contains(item), () -> {
			if (!cfg.warnArmorOff.remove(item)) {
				cfg.warnArmorOff.add(item);
			}
		});
	}

	/** mouseX and mouseY below 0 mean the panel is covered; down is the left button. */
	void render(DrawContext c, TextRenderer tr, float x, float y, float w, float h, float mouseX, float mouseY,
			boolean down, float dt, Runnable close) {
		mx = mouseX;
		my = mouseY;
		hits.clear();
		if (held != null) {
			if (down) {
				float v = PaneAnim.clamp01((mx - heldX) / heldW);
				heldSet.accept(v);
				PaneSound.slide(v);
			} else {
				held = null;
				PaneConfig.save();
			}
		}
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.FIELD);

		int accent = PaneUi.accent();
		Boolean on = enabled(id);
		PaneUi.rrect(c, x + 8f, y + 8f, 20f, 20f, 6f, PaneUi.fade(accent, on == null || on ? 0.45f : 0.16f));
		PaneUi.vector(c, icon(id), x + 18f, y + 18f, 14f, PaneUi.TEXT);
		PaneUi.text(c, tr, name(id), x + 34f, y + 13f, PaneUi.TEXT, 1f, true, false);
		float right = x + w - 8f;
		if (close != null) {
			Hit hit = new Hit(right - 16f, y + 10f, 16f, 16f, close);
			float hv = PaneAnim.approach("panel.close".intern(), hit.has(mx, my) ? 1f : 0f, 16f);
			PaneUi.rrect(c, right - 16f, y + 10f, 16f, 16f, 6f, PaneUi.fade(0x30FFFFFF, hv));
			int col = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, hv);
			PaneUi.line(c, right - 11f, y + 15f, right - 5f, y + 21f, 1.2f, col);
			PaneUi.line(c, right - 5f, y + 15f, right - 11f, y + 21f, 1.2f, col);
			hits.add(hit);
			right -= 20f;
		}
		if (on != null) {
			PaneUi.toggle(c, "panel.on." + id, right - 24f, y + 11.5f, on);
			hits.add(new Hit(right - 28f, y + 8f, 32f, 20f, () -> flip(id)));
		}

		float top = y + 34f;
		float view = h - 38f;
		scroll.update(total, view, dt);
		c.enableScissor((int) Math.floor(x), (int) Math.floor(top), (int) Math.ceil(x + w),
			(int) Math.ceil(top + view));
		List<Row> rows = rows();
		float ry = top - scroll.pos;
		float start = ry;
		float in = PaneAnim.enabled() ? PaneAnim.easeOut(PaneAnim.clamp01((System.currentTimeMillis() - shownAt) / 240f))
			: 1f;
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * in;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - in) * 10f, 0f);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			if (r.kind == Kind.SECTION) {
				PaneUi.text(c, tr, r.label, x + 10f, ry + 5f, PaneUi.TEXT_DIM, 0.72f, true, false);
				ry += 15f;
			} else if (r.kind == Kind.NOTE) {
				ry = note(c, tr, r.label, x, ry, w, r.tone == 0 ? PaneUi.TEXT_DIM : r.tone);
			} else {
				draw(c, tr, r, i, x + 6f, ry, w - 12f, top, view);
				ry += ROW;
			}
		}
		c.getMatrices().popMatrix();
		PaneUi.alpha = alpha;
		c.disableScissor();
		total = ry - start + 4f;
		scroll.bar(c, x + w - 4f, top, view, false);
	}

	private void draw(DrawContext c, TextRenderer tr, Row r, int i, float x, float y, float w, float top, float view) {
		boolean inside = my >= top && my < top + view;
		Hit whole = new Hit(x, y, w, ROW - 2f, null);
		float hv = PaneAnim.approach(("panel.row." + id + "." + i).intern(), inside && whole.has(mx, my) ? 1f : 0f, 14f);
		int accent = PaneUi.accent();
		// only rows that used to slide their arrow get the hover growth
		if (r.kind == Kind.BUTTON) {
			PaneUi.pushHover(c, "panel.button." + id + "." + i, inside && whole.has(mx, my), x, y, w, ROW - 2f);
		}
		PaneUi.rrect(c, x, y, w, ROW - 2f, 7f, PaneUi.fade(0x28FFFFFF, 0.45f + 0.55f * hv));
		PaneUi.rrect(c, x + 3f, y + 3f, 16f, 16f, 5f, PaneUi.fade(accent, 0.18f + 0.3f * hv));
		PaneUi.vector(c, r.icon, x + 11f, y + 11f, 11f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, 0.5f + 0.5f * hv));
		PaneUi.text(c, tr, r.label, x + 24f, y + 7.5f, PaneUi.TEXT, 0.8f, false, false);
		float labelW = 28f + PaneUi.width(tr, r.label, 0.8f, false);
		float right = x + w - 6f;
		switch (r.kind) {
			case SWITCH -> {
				PaneUi.toggle(c, "panel.sw." + id + "." + r.label, right - 24f, y + 4.5f, r.on);
				hit(x, y, w, ROW - 2f, top, view, saved(r.run));
			}
			case SLIDER -> {
				float vw = 40f;
				float bx = x + Math.max(labelW + 4f, w * 0.4f);
				float bw = Math.max(20f, right - vw - bx);
				float grab = r.label.equals(held) ? 1f : hv;
				float th = 3f + 1.2f * grab;
				PaneUi.rrect(c, bx, y + 11f - th / 2f, bw, th, th / 2f, 0x30FFFFFF);
				PaneUi.rrect(c, bx, y + 11f - th / 2f, Math.max(th, bw * r.frac), th, th / 2f, accent);
				PaneUi.disc(c, bx + bw * r.frac, y + 11f, 3.4f + 1.4f * grab, 0xFFFFFFFF);
				PaneUi.text(c, tr, r.value, right - PaneUi.width(tr, r.value, 0.72f, false), y + 8f, PaneUi.TEXT_DIM,
					0.72f, false, false);
				hit(bx - 5f, y, bw + 10f, ROW - 2f, top, view, () -> {
					held = r.label;
					heldX = bx;
					heldW = bw;
					heldSet = r.slide;
					r.slide.accept(PaneAnim.clamp01((mx - bx) / bw));
				});
			}
			case CHOICE -> {
				float cw = Math.min(46f, (w - labelW - 8f) / r.options.length);
				float left = right - cw * r.options.length;
				PaneUi.rrect(c, left - 1f, y + 3f, cw * r.options.length + 2f, 16f, 6f, 0x30000000);
				float pos = PaneAnim.approach(("panel.pick." + id + "." + i).intern(), r.active, 16f);
				PaneUi.rrect(c, left + pos * cw, y + 4f, cw, 14f, 5f, PaneUi.fade(accent, 0.75f));
				for (int o = 0; o < r.options.length; o++) {
					int index = o;
					float tw = PaneUi.width(tr, r.options[o], 0.68f, false);
					PaneUi.text(c, tr, r.options[o], left + o * cw + (cw - tw) / 2f, y + 8f,
						o == r.active ? PaneUi.TEXT : PaneUi.TEXT_DIM, 0.68f, false, false);
					hit(left + o * cw, y, cw, ROW - 2f, top, view, saved(() -> r.pick.accept(index)));
				}
			}
			case COLORS -> {
				int n = PaneHud.COLOR_NAMES.length;
				float step = Math.min(13f, (w - labelW - 6f) / n);
				float left = right - step * n;
				for (int o = 0; o < n; o++) {
					int index = o;
					float cx = left + o * step + step / 2f;
					Hit dot = new Hit(cx - step / 2f, y, step, ROW - 2f, null);
					float h = PaneAnim.glide("panel.color." + r.label + "." + o, dot.has(mx, my) ? 1f : 0f);
					float ring = PaneAnim.glide("panel.color.ring." + id + "." + r.label + "." + o, o == r.active ? 1f : 0f);
					if (ring > 0.01f) {
						PaneUi.circleRing(c, cx, y + 11f, 4.4f + 1.4f * ring, 1f, PaneUi.fade(0xFFFFFFFF, ring));
					}
					PaneUi.disc(c, cx, y + 11f, 3.6f + 1.2f * h, o == 1 ? accent : PaneHud.COLORS[o]);
					hit(cx - step / 2f, y, step, ROW - 2f, top, view, saved(() -> r.pick.accept(index)));
				}
			}
			case KEY -> {
				float kw = Math.max(34f, PaneUi.width(tr, r.value, 0.72f, false) + 12f);
				// flat, like the Toggle/Hold control; it breathes while it waits for a key
				float wait = binding ? 0.62f + 0.2f * (float) Math.sin(System.currentTimeMillis() / 160.0) : 0f;
				PaneUi.rrect(c, right - kw - 1f, y + 3f, kw + 2f, 16f, 6f, 0x30000000);
				PaneUi.rrect(c, right - kw, y + 4f, kw, 14f, 5f,
					binding ? PaneUi.fade(accent, wait) : PaneUi.fade(accent, 0.28f + 0.22f * hv));
				PaneUi.text(c, tr, r.value, right - kw / 2f - PaneUi.width(tr, r.value, 0.72f, false) / 2f, y + 7.5f,
					PaneUi.TEXT, 0.72f, false, false);
				hit(x, y, w, ROW - 2f, top, view, () -> binding = true);
			}
			case BUTTON -> {
				float ax = right - 8f;
				PaneUi.line(c, ax - 3f, y + 7f, ax + 1f, y + 11f, 1.3f, PaneUi.TEXT);
				PaneUi.line(c, ax + 1f, y + 11f, ax - 3f, y + 15f, 1.3f, PaneUi.TEXT);
				hit(x, y, w, ROW - 2f, top, view, r.run);
				PaneUi.popHover(c);
			}
			default -> {
			}
		}
	}

	private static Runnable saved(Runnable run) {
		return () -> {
			run.run();
			PaneConfig.save();
		};
	}

	/** Only the part inside the list can be clicked. */
	private void hit(float x, float y, float w, float h, float top, float view, Runnable action) {
		float a = Math.max(y, top);
		float b = Math.min(y + h, top + view);
		if (b > a) {
			hits.add(new Hit(x, a, w, b - a, action));
		}
	}

	private float note(DrawContext c, TextRenderer tr, String text, float x, float y, float w, int color) {
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() > 0 && PaneUi.width(tr, line + " " + word, 0.78f, false) > w - 20f) {
				PaneUi.text(c, tr, line.toString(), x + 10f, y + 3f, color, 0.78f, false, false);
				y += 11f;
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		PaneUi.text(c, tr, line.toString(), x + 10f, y + 3f, color, 0.78f, false, false);
		return y + 16f;
	}

	boolean click(float x, float y) {
		mx = x;
		my = y;
		binding = false;
		for (int i = hits.size() - 1; i >= 0; i--) {
			if (hits.get(i).has(x, y)) {
				hits.get(i).action().run();
				return true;
			}
		}
		return false;
	}

	void wheel(double amount) {
		scroll.wheel(amount);
	}

	boolean keyPressed(KeyInput input) {
		if (!binding) {
			return false;
		}
		PaneBinds.bind(id, input.key());
		binding = false;
		PaneConfig.save();
		return true;
	}
}
