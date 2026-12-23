package nl.coolmenu;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

/** CoolMenu settings, stored in config/coolmenu.json */
public class CoolConfig {
	public boolean enabled = true;
	public boolean customFont = true;
	public boolean packProofButtons = false;
	public boolean buttonsInWorld = true;
	public boolean themeIconButtons = true;
	public boolean themeInputs = true;
	public int configVersion = 0;
	public boolean overlay = true;
	public boolean glowAnimation = true;
	public boolean themePauseMenu = true;
	public boolean themedGuis = true;
	public boolean animations = true;
	public boolean particles = true;
	public boolean customTitle = true;
	public float musicVolume = 0.6f;
	/** True: the music card always controls CoolMenu's own music, not the media playing on the PC. */
	public boolean menuMusicOnly = false;
	public int accent = 0;
	public int dim = 2;

	public static final int[] ACCENTS = {0x3B66FF, 0x8B5CF6, 0x22C55E, 0xEF4444, 0xF59E0B};
	public static final String[] ACCENT_NAMES = {"Blue", "Purple", "Green", "Red", "Orange"};
	public static final String[] DIM_NAMES = {"Off", "Light", "Normal", "Dark"};
	private static final int[] DIM_ALPHA = {0, 0x50, 0xA0, 0xD0};

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static CoolConfig instance;

	public static CoolConfig get() {
		if (instance == null) {
			load();
		}
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("coolmenu.json");
	}

	public static void load() {
		try {
			Path p = path();
			if (Files.exists(p)) {
				try (Reader r = Files.newBufferedReader(p)) {
					instance = GSON.fromJson(r, CoolConfig.class);
				}
			}
		} catch (Exception ignored) {
		}
		if (instance == null) {
			instance = new CoolConfig();
		}
		if (instance.configVersion < 2) {
			// v9+: code-drawn widgets are the default so the accent colour applies everywhere
			instance.packProofButtons = true;
			instance.configVersion = 2;
			save();
		}
		instance.accent = Math.floorMod(instance.accent, ACCENTS.length);
		instance.dim = Math.floorMod(instance.dim, DIM_ALPHA.length);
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

	public int dimAlpha() {
		return DIM_ALPHA[dim];
	}
}
