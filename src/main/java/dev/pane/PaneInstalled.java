package dev.pane;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What you already have, known before a browser opens: the folders are read when the game starts, and which project
 * a file belongs to is kept on disk, so each file is only looked up once.
 */
final class PaneInstalled {
	static final class Memory {
		/** File key to project id; "" when the site does not know the file. */
		Map<String, String> modrinth = new ConcurrentHashMap<>();
		Map<String, String> curse = new ConcurrentHashMap<>();
	}

	private static final Gson GSON = new Gson();
	private static final Map<Path, PaneStore.Have> KNOWN = new ConcurrentHashMap<>();
	private static Memory memory;
	private static boolean warmed;

	private PaneInstalled() {
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane").resolve("installed.json");
	}

	static synchronized Memory memory() {
		if (memory == null) {
			memory = new Memory();
			try {
				if (Files.isRegularFile(path())) {
					Memory read = GSON.fromJson(Files.readString(path()), Memory.class);
					memory.modrinth.putAll(read.modrinth);
					memory.curse.putAll(read.curse);
				}
			} catch (Exception ignored) {
				// looked up again
			}
		}
		return memory;
	}

	static synchronized void save() {
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(memory()));
		} catch (Exception ignored) {
			// only costs a new lookup next time
		}
	}

	/** Changes when the file does. */
	static String key(Path file) {
		return file.toAbsolutePath().normalize() + "|" + file.toFile().length() + "|" + file.toFile().lastModified();
	}

	static PaneStore.Have known(Path folder) {
		return KNOWN.get(folder.toAbsolutePath().normalize());
	}

	static void remember(Path folder, PaneStore.Have have) {
		KNOWN.put(folder.toAbsolutePath().normalize(), have);
	}

	/** Once, in the background, as soon as the game runs. */
	static void warm(MinecraftClient mc) {
		if (warmed) {
			return;
		}
		warmed = true;
		Path packs = mc.getResourcePackDir();
		Path shaders = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
		Path mods = PaneJars.modsDir();
		CompletableFuture.runAsync(() -> {
			look(PaneStore.Kind.MOD, mods);
			look(PaneStore.Kind.RESOURCEPACK, packs);
			look(PaneStore.Kind.SHADER, shaders);
		});
	}

	private static void look(PaneStore.Kind kind, Path folder) {
		try {
			remember(folder, PaneStore.have(kind, folder, PaneStore.haveByName(kind, folder)));
		} catch (Exception ignored) {
			// the browser looks again
		}
	}
}
