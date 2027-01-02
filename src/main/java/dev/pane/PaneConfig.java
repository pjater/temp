package dev.pane;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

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
	/** The Loading Screen mod and its parts. */
	public boolean loading = true;
	public boolean loadingBackground = true;
	public boolean loadingLogo = true;
	public boolean loadingName = true;
	public boolean loadingText = true;
	public boolean loadingBar = true;
	public boolean loadingPercent = true;
	public boolean loadingIsland = true;
	public boolean glowAnimation = true;
	public boolean themedGuis = true;
	public boolean animations = true;
	public boolean particles = true;
	public boolean customTitle = true;
	public float musicVolume = 0.6f;
	/** The menu music player: play the same song again, and pick the next song at random. */
	public boolean musicRepeat;
	public boolean musicShuffle;
	/** True: the music card always controls Pane's own music, not the media playing on the PC. */
	public boolean menuMusicOnly = false;
	public int accent = 0;
	public int shotColumns = 4;
	public boolean previewSpin = false;
	/** True: the skin picked in Pane wins over the vanilla and Essential skin in your game. */
	public boolean paneSkin = true;
	public boolean skinLayers = true;
	/** Content browsers: 0 list, 1 grid, 2 gallery; and whether grid and gallery cards show the icon. */
	public int browserView = 0;
	public boolean browserIcons = true;
	public boolean layersHat = true;
	public boolean layersJacket = true;
	public boolean layersSleeves = true;
	public boolean layersPants = true;
	public float layersDepth = 1f;
	/** Blocks from the camera up to which players get 3D layers in game. */
	public int layersDistance = 24;

	/** Where a HUD mod stands: x and y are 0..1 of the room left on screen, so it survives resizing. */
	public static final class Hud {
		public boolean on;
		public float x;
		public float y;
		public float scale = 1f;
		public boolean background = true;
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
		/** Armor only: leave out empty slots, and stand upright in the Vanilla style. */
		public boolean hideEmpty = false;
		public boolean vertical = false;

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
	public boolean foodNumbers = true;
	/** Tooltips: 0 off, 1 while holding Shift, 2 always. */
	public int foodTooltip = 2;
	/** Saturation outline, an index into the HUD colours; 2 is yellow. */
	public int foodColor = 2;
	/** How visible the flashing icons get, 0 to 1. */
	public float foodFlash = 0.65f;
	public boolean smelt = true;
	public boolean smeltFlame = true;
	public boolean smeltArrow = true;
	public boolean smeltBrew = true;
	/** A line above the furnace or brewing stand, without hovering. */
	public boolean smeltLabel = false;
	/** True: fuel still in the slot is counted too. */
	public boolean smeltCountSlot = true;
	/** Extra lines: 0 while holding Shift, 1 always. */
	public int smeltDetails = 0;
	/** 0 clock, 1 seconds, 2 ticks. */
	public int smeltTime = 0;
	/** Lines on fuel items: 0 off, 1 while holding Shift, 2 always. */
	public int smeltTooltip = 1;
	/** Text colour, an index into the HUD colours; 2 is yellow. */
	public int smeltColor = 2;
	public boolean radar = true;
	public boolean radarHeads = true;
	public int radarSize = 8;
	/** The outer layer of the skin (hat). */
	public boolean radarHat = true;
	/** 0 off, 1 team colour, 2 chosen colour. */
	public int radarBorder = 1;
	public int radarThickness = 1;
	/** Indexes into the HUD colours. */
	public int radarColor = 0;
	/** 0 never, 1 always, 2 looking at, 3 player list. */
	public int radarNames = 2;
	public boolean radarCompass = false;
	public boolean radarCompassShadow = true;
	public int radarCompassColor = 0;
	/** Players (by UUID) that keep the game's dot. */
	public java.util.Set<String> radarHidden = new java.util.HashSet<>();
	public boolean peek = true;
	public boolean peekHotbar = true;
	public boolean peekInventory = true;
	/** Pixels of the slot's 16 that the map takes. */
	public int peekSize = 16;
	public boolean peekPaper = true;
	public boolean peekBorder = false;
	public int peekColor = 0;
	public boolean peekMarkers = false;
	public boolean peekNumber = false;
	/** Large picture: 0 off, 1 while holding Shift, 2 always. */
	public int peekPreview = 1;
	public int peekPreviewSize = 96;
	public boolean vitals = true;
	public boolean vitalsPlayers = true;
	public boolean vitalsHostile = true;
	public boolean vitalsPassive = true;
	public boolean vitalsStands = false;
	public boolean vitalsVehicles = false;
	/** Anything else, which has no health: shown by name. */
	public boolean vitalsOther = false;
	/** Entity type ids switched off. */
	public java.util.Set<String> vitalsHidden = new java.util.HashSet<>();
	/** 0 all, 1 hurt only, 2 the one you look at. */
	public int vitalsShow = 0;
	public int vitalsRange = 24;
	/** 0 bar, 1 numbers, 2 hearts. */
	public int vitalsStyle = 0;
	/** Text on the bar: 0 none, 1 health, 2 percent. */
	public int vitalsValue = 1;
	public int vitalsWidth = 40;
	public int vitalsHeight = 5;
	/** Blocks above the top of the entity. */
	public float vitalsLift = 0.8f;
	public boolean vitalsScale = true;
	/** With distance: 0 same size, 1 smaller, 2 shrinking exactly like the entity itself. */
	public int vitalsScaleMode = 1;
	/** Armor points above an entity: 0 badge, 1 vanilla icons, 2 text. */
	public int vitalsArmorStyle = 0;
	public boolean vitalsName = false;
	public boolean vitalsArmor = false;
	public boolean vitalsBackground = true;
	public boolean vitalsByHealth = true;
	/** Used when the colour does not follow the health. */
	public int vitalsColor = 4;
	public boolean box = true;
	/** 0 while holding Shift, 1 always. */
	public int boxWhen = 1;
	/** 0 the slots as they are, 1 equal items added together. */
	public int boxLayout = 0;
	public boolean boxHideList = true;
	/** Background in the colour of the shulker box. */
	public boolean boxTint = true;
	/** Item on the box in your inventory: 0 off, 1 most, 2 first. */
	public int boxIcon = 1;
	public boolean boxEnder = true;
	public boolean lowFire = true;
	public int lowFireDrop = 30;
	public boolean lowFireHide = false;
	/** No fire at all while you have Fire Resistance. */
	public boolean lowFireImmune = false;
	public boolean lowShield = true;
	public int lowShieldIdle = 20;
	public int lowShieldBlocking = 15;
	public boolean chatTime = true;
	/** 0 14:05, 1 14:05:09, 2 2:05 PM. */
	public int chatFormat = 0;
	public boolean chatBrackets = true;
	public int chatColor = 5;
	public boolean chatStack = true;
	public int chatHistory = 500;
	public boolean crosshair = false;
	public int crosshairShape = 0;
	public int crosshairSize = 4;
	public int crosshairGap = 2;
	public int crosshairThickness = 1;
	public boolean crosshairDot = false;
	public boolean crosshairOutline = true;
	public int crosshairColor = 0;
	public boolean crosshairAim = true;
	public int crosshairAimColor = 4;
	public boolean crosshairCooldown = true;
	public boolean chatAvatars = true;
	/** True: the face starts the line. False: it stands right before the name. */
	public boolean avatarAtStart = false;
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
	public boolean warnFromPotion = true;
	public boolean warnFromFood = true;
	public boolean warnFromTotem = true;
	public boolean warnFromOther = true;
	/** Projects (ids on both sites) whose updates you want from CurseForge instead of Modrinth. */
	public java.util.Set<String> updateFromCurse = new java.util.HashSet<>();
	public boolean warnSound = true;
	public boolean warnPill = true;
	public boolean warnMarker = true;
	/** A nearly broken item is first shown large in the middle, then flies to its place. */
	public boolean warnFly = true;
	/** The icon of an ending effect pops up and flies to the Effects HUD. */
	public boolean warnEffectFly = true;
	/** Red message: 0 solid, 1 glass, 2 pulse, 3 banner. */
	public int warnStyle = 0;
	/** Alarm: 0 alarm, 1 chime, 2 beep, 3 deep. */
	public int warnTone = 0;
	/** Totem pop particles: true also for other players, false only for your own. */
	public boolean totemOthers = true;
	/** Box Preview, ender chest text list: 0 above, 1 below, 2 left, 3 right, 4 off. */
	public int boxEnderList = 4;
	public boolean totemPop = true;
	public float totemSize = 1f;
	public boolean totemParticles = true;
	/** Box Preview: where the text list goes: 0 above the items, 1 below, 2 left, 3 right. */
	public int boxListPlace = 1;
	/** The shulker box screen itself in the colour of the box. */
	public boolean boxScreenTint = true;
	/** HUD editor: what dragging snaps to. */
	public boolean snapScreen = true;
	public boolean snapMods = true;
	public boolean snapVanilla = true;
	public int warnArmorPercent = 10;
	/** An effect warns this many seconds before it ends. */
	public int warnEffectSeconds = 10;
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
	public java.util.Set<String> dupesSeen = new java.util.HashSet<>();

	public java.util.List<String> favoriteWorlds = new java.util.ArrayList<>();
	/** Folder names in the order you put your worlds; ones that are not in it are new and come first. */
	public java.util.List<String> worldOrder = new java.util.ArrayList<>();
	public java.util.List<String> favoriteServers = new java.util.ArrayList<>();
	public java.util.List<String> favoriteSkins = new java.util.ArrayList<>();
	public java.util.List<String> favoriteCapes = new java.util.ArrayList<>();
	public String lastServerName = null;
	public String lastServerAddress = null;

	public static final int[] ACCENTS = {0x3B66FF, 0x8B5CF6, 0x5E9E48, 0xC2433B, 0xD99A32};
	public static final String[] ACCENT_NAMES = {"Blue", "Purple", "Green", "Red", "Orange"};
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
		if (instance.configVersion < 5) {
			// armor styles went from Bars, Numbers, Row, Vanilla to Vertical, Horizontal, Vanilla
			Hud armor = instance.hud.get("ARMOR");
			if (armor != null) {
				armor.style = armor.style == 2 ? 1 : armor.style == 3 ? 2 : 0;
				if (armor.style == 1) {
					armor.bar = false;
				}
			}
			instance.configVersion = 5;
			if (!instance.vitalsScale) {
				instance.vitalsScaleMode = 0;
			}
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
		fresh.worldOrder = old.worldOrder;
		fresh.favoriteServers = old.favoriteServers;
		fresh.favoriteSkins = old.favoriteSkins;
		fresh.favoriteCapes = old.favoriteCapes;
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
