package dev.pane;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/** Pane settings, stored in config/pane.json */
public class PaneConfig {
	public boolean enabled = true;
	public boolean customFont = true;
	/** True: Pane draws everything itself, so resource packs cannot change the UI (menus and in-game). */
	public boolean packProof = true;
	public boolean themeButtons = true;
	public boolean themeInputs = true;
	public boolean themeSliders = true;
	public boolean themeScrollbars = true;
	/** The dimmed boxes behind lists, menus and tooltips. */
	public boolean themeBoxes = true;
	public boolean sliderSounds = true;
	/** Loudness of the slider sounds, 0 to 1. */
	public float sliderVolume = 1f;
	public boolean clickSounds = true;
	/** Loudness of the click, 1 is as loud as vanilla. */
	public float clickVolume = 1f;
	public int configVersion = 0;
	public boolean overlay = true;
	public boolean glowAnimation = true;
	public boolean themedGuis = true;
	public boolean animations = true;
	public boolean particles = true;
	public boolean customTitle = true;
	public float musicVolume = 0.6f;
	/** True: the music card always controls Pane's own music, not the media playing on the PC. */
	public boolean menuMusicOnly = false;
	public int accent = 0;
	/** Screenshots per row, 3 to 6. */
	public int shotColumns = 4;
	/** True: the skin preview in the wardrobe turns by itself. */
	public boolean previewSpin = false;
	/** True: the skin picked in Pane wins over the vanilla and Essential skin in your game. */
	public boolean paneSkin = true;
	/** Client mod "3D Skin Layers". */
	public boolean skinLayers = true;
	/** Content browsers: 0 list, 1 grid, 2 gallery; and whether grid and gallery cards show the icon. */
	public int browserView = 0;
	public boolean browserIcons = true;
	public boolean layersHat = true;
	public boolean layersJacket = true;
	public boolean layersSleeves = true;
	public boolean layersPants = true;
	/** Thickness multiplier, 1 to 2. */
	public float layersDepth = 1f;
	/** Blocks from the camera up to which players get 3D layers in game. */
	public int layersDistance = 24;

	// ---- client mods
	/** Where a HUD mod stands: x and y are 0..1 of the room left on screen, so it survives resizing. */
	public static final class Hud {
		public boolean on;
		public float x;
		public float y;
		public float scale = 1f;
		public boolean background = true;
		/** Index into the HUD text colours. */
		public int color = 0;
		/** Coordinates only: extra lines. */
		public boolean facing = false;
		public boolean biome = false;
		/** Key that shows or hides the mod; 0 is none. */
		public int key = 0;
		/** True: only visible while the key is held. False: the key switches it. */
		public boolean hold = false;
		/** Index into the looks of this mod. */
		public int style = 0;
		/** Effects only: the time left, in the styles that show it. */
		public boolean timer = true;
		/** Armor and effects: the progress bar, in the styles that have one. */
		public boolean bar = true;
		/** Armor only: the numbers next to the items. */
		public boolean numbers = true;

		public Hud() {
		}

		public Hud(boolean on, float x, float y) {
			this.on = on;
			this.x = x;
			this.y = y;
		}
	}

	public java.util.Map<String, Hud> hud = new java.util.HashMap<>();
	/** Shifts of vanilla HUD parts, by PaneVanilla.Part name, as a part of the screen. */
	public java.util.Map<String, float[]> vanilla = new java.util.HashMap<>();
	// ---- Food Info (food info on the HUD)
	public boolean food = true;
	public boolean foodSaturation = true;
	/** What the food in your hand adds, flashing on the bar. */
	public boolean foodPreview = true;
	public boolean foodOffhand = true;
	public boolean foodExhaustion = true;
	public boolean foodHealth = true;
	public boolean foodShake = true;
	/** True: a resource pack made for AppleSkin draws the icons. */
	public boolean foodPackIcons = true;
	/** Exact numbers while F3 is open. */
	public boolean foodNumbers = true;
	/** Tooltips: 0 off, 1 while holding Shift, 2 always. */
	public int foodTooltip = 2;
	/** Saturation outline, an index into the HUD colours; 2 is yellow. */
	public int foodColor = 2;
	/** How visible the flashing icons get, 0 to 1. */
	public float foodFlash = 0.65f;
	// ---- Chat Avatars
	public boolean chatAvatars = true;
	/** True: the face starts the line. False: it stands right before the name. */
	public boolean avatarAtStart = false;
	/** The outer layer of the skin (hat). */
	public boolean avatarHat = true;
	public boolean avatarSpace = true;
	public boolean avatarShadow = true;
	public boolean avatarOwn = true;
	/** Also in messages of the server, where the player is found by name. */
	public boolean avatarServer = true;
	public boolean warnings = true;
	public boolean warnArmor = true;
	public boolean warnTotem = true;
	public boolean warnEffect = true;
	/** True: only effects from potions you used yourself get the effect warning. */
	public boolean warnPotionsOnly = false;
	/** Item ids of armor pieces that never get a warning or marker. */
	public java.util.Set<String> warnArmorOff = new java.util.HashSet<>();
	/** Effect ids that never get the "ending" warning. */
	public java.util.Set<String> warnEffectOff = new java.util.HashSet<>();
	/** Where an effect may come from to be warned about. */
	public boolean warnFromPotion = true;
	public boolean warnFromFood = true;
	public boolean warnFromTotem = true;
	public boolean warnFromOther = true;
	/** Projects (ids on both sites) whose updates you want from CurseForge instead of Modrinth. */
	public java.util.Set<String> updateFromCurse = new java.util.HashSet<>();
	public boolean warnSound = true;
	/** The red message at the top of the screen. */
	public boolean warnPill = true;
	/** The moving red arrow at a nearly broken piece of armor. */
	public boolean warnMarker = true;
	/** HUD editor: what dragging snaps to. */
	public boolean snapScreen = true;
	public boolean snapMods = true;
	public boolean snapVanilla = true;
	/** Armor warns when this much of its durability is left, in percent. */
	public int warnArmorPercent = 10;
	/** An effect warns this many seconds before it ends. */
	public int warnEffectSeconds = 10;
	/** True once the old keys below were carried over to Minecraft's controls. */
	public boolean keysMoved = false;
	public boolean zoom = true;
	/** GLFW key code of zoom (C). */
	public int zoomKey = 67;
	/** True: zoom while held. False: the key switches it. */
	public boolean zoomHold = true;
	/** GLFW key code that opens the HUD editor while playing (Right Shift). */
	public int editorKey = 344;
	/** Only read once, to carry the old quick menu key over to the editor. */
	public Integer quickKey;
	public boolean fullbright = false;
	public int fullbrightKey = 0;
	public boolean fullbrightHold = false;
	public int layersKey = 0;
	/** The brightness you had before Fullbright, put back when it goes off. */
	public double gammaBefore = 0.5;
	/** Ids of mods you already got the "Pane does this too" question for. */
	public java.util.Set<String> dupesSeen = new java.util.HashSet<>();

	// ---- worlds and servers
	public java.util.List<String> favoriteWorlds = new java.util.ArrayList<>();
	public java.util.List<String> favoriteServers = new java.util.ArrayList<>();
	public String lastServerName = null;
	public String lastServerAddress = null;

	public static final int[] ACCENTS = {0x3B66FF, 0x8B5CF6, 0x5E9E48, 0xC2433B, 0xD99A32};
	public static final String[] ACCENT_NAMES = {"Blue", "Purple", "Green", "Red", "Orange"};
	/** Strength of the veil behind menus. */
	public static final int DIM_ALPHA = 0xA0;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static PaneConfig instance;

	public static PaneConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane.json");
	}

	public static void load() {
		try {
			Path p = path();
			if (Files.exists(p)) {
				try (Reader r = Files.newBufferedReader(p)) {
					instance = GSON.fromJson(r, PaneConfig.class);
				}
			}
		} catch (Exception ignored) {
		}
		if (instance == null) {
			instance = new PaneConfig();
		}
		if (instance.configVersion < 3) {
			instance.configVersion = 3;
			save();
		}
		if (instance.configVersion < 4) {
			// sliders used to be part of "Buttons": keep them the way they looked
			instance.themeSliders = instance.themeButtons;
			instance.configVersion = 4;
			save();
		}
		if (instance.quickKey != null) {
			instance.editorKey = instance.quickKey;
			instance.quickKey = null;
			save();
		}
		if (instance.vanilla == null) {
			instance.vanilla = new java.util.HashMap<>();
		}
		// arrows and totems used to be one mod
		Hud both = instance.hud.remove("COUNT");
		if (both != null) {
			instance.hud.put("ARROWS", GSON.fromJson(GSON.toJson(both), Hud.class));
			Hud totems = GSON.fromJson(GSON.toJson(both), Hud.class);
			totems.x = PaneAnim.clamp01(totems.x + 0.08f);
			totems.key = 0;
			totems.style = 0;
			instance.hud.put("TOTEMS", totems);
			instance.hud.get("ARROWS").style = 0;
			save();
		}
		if (instance.warnPotionsOnly) {
			// the old "My potions" choice is now one switch per source
			instance.warnPotionsOnly = false;
			instance.warnFromFood = false;
			instance.warnFromTotem = false;
			instance.warnFromOther = false;
			save();
		}
		instance.accent = Math.floorMod(instance.accent, ACCENTS.length);
	}

	public static void save() {
		try {
			Files.writeString(path(), GSON.toJson(get()));
		} catch (IOException ignored) {
		}
	}

	/** Every setting back to the start. Favourites, the last server and what Pane remembers for you stay. */
	public static void resetAll() {
		PaneConfig old = get();
		PaneConfig fresh = new PaneConfig();
		fresh.configVersion = old.configVersion;
		fresh.keysMoved = old.keysMoved;
		fresh.favoriteWorlds = old.favoriteWorlds;
		fresh.favoriteServers = old.favoriteServers;
		fresh.lastServerName = old.lastServerName;
		fresh.lastServerAddress = old.lastServerAddress;
		fresh.dupesSeen = old.dupesSeen;
		fresh.gammaBefore = old.gammaBefore;
		instance = fresh;
		PaneBinds.resetAll();
		save();
	}

	public int accentColor() {
		return ACCENTS[accent];
	}
}
