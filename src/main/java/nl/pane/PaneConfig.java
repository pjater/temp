package nl.pane;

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
	public boolean layersHat = true;
	public boolean layersJacket = true;
	public boolean layersSleeves = true;
	public boolean layersPants = true;
	/** Thickness multiplier, 1 to 2. */
	public float layersDepth = 1f;
	/** Blocks from the camera up to which players get 3D layers in game. */
	public int layersDistance = 24;

	public static final int[] ACCENTS = {0x3B66FF, 0x8B5CF6, 0x22C55E, 0xEF4444, 0xF59E0B};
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
		instance.accent = Math.floorMod(instance.accent, ACCENTS.length);
	}

	public static void save() {
		try {
			Files.writeString(path(), GSON.toJson(get()));
		} catch (IOException ignored) {
		}
	}

	public int accentColor() {
		return ACCENTS[accent];
	}
}
