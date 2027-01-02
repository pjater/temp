package dev.pane;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModOrigin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Removing a mod: it is queued at once and leaves the mods folder when the game closes. */
final class PaneRemover {
	private static Set<String> queue;
	private static Process cleaner;

	private PaneRemover() {
	}

	private static Path list() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane-remove.txt");
	}

	private static Set<String> queue() {
		if (queue == null) {
			queue = new LinkedHashSet<>();
			try {
				if (Files.exists(list())) {
					for (String line : Files.readAllLines(list())) {
						if (Files.exists(Path.of(line))) {
							queue.add(line);
						}
					}
				}
			} catch (Exception ignored) {
			}
			// the last clean-up did not happen: try again
			if (!queue.isEmpty() || Files.exists(updates()) || Files.exists(deletes())) {
				startCleaner();
			}
		}
		return queue;
	}

	private static Path updates() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane-updates.txt");
	}

	private static Path deletes() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane-delete.txt");
	}

	/** For an old file that is still in use: it is deleted once the game has closed. */
	static synchronized void deleteOnClose(Path file) {
		try {
			Files.writeString(deletes(), file.toAbsolutePath() + "\n", java.nio.file.StandardOpenOption.CREATE,
				java.nio.file.StandardOpenOption.APPEND);
			queue();
			startCleaner();
		} catch (IOException ignored) {
		}
	}

	/** Puts the new jar in the place of the old one once the game has closed. */
	static synchronized boolean replaceOnClose(Path old, Path staged, Path target) {
		try {
			Files.writeString(updates(), old.toAbsolutePath() + "\t" + staged.toAbsolutePath() + "\t"
				+ target.toAbsolutePath() + "\n", java.nio.file.StandardOpenOption.CREATE,
				java.nio.file.StandardOpenOption.APPEND);
		} catch (IOException e) {
			return false;
		}
		queue();
		return startCleaner();
	}

	/** The jar of a mod in the mods folder, or null when it cannot be removed. */
	/** Where a mod was loaded from does not change while the game runs. */
	private static final java.util.Map<String, java.util.Optional<Path>> JARS =
		new java.util.concurrent.ConcurrentHashMap<>();

	static Path jar(String id) {
		return JARS.computeIfAbsent(id, key -> java.util.Optional.ofNullable(findJar(key))).orElse(null);
	}

	private static Path findJar(String id) {
		if (id.equals("pane")) {
			return null;
		}
		try {
			ModContainer mod = FabricLoader.getInstance().getModContainer(id).orElseThrow();
			if (mod.getContainingMod().isPresent() || mod.getOrigin().getKind() != ModOrigin.Kind.PATH) {
				return null;
			}
			Path jar = mod.getOrigin().getPaths().get(0).toAbsolutePath().normalize();
			Path mods = FabricLoader.getInstance().getGameDir().resolve("mods").toAbsolutePath().normalize();
			return jar.startsWith(mods) && jar.toString().endsWith(".jar") ? jar : null;
		} catch (Exception e) {
			return null;
		}
	}

	static boolean queued(String id) {
		Path jar = jar(id);
		return jar != null && queue().contains(jar.toString());
	}

	/** Null when it worked, otherwise why not. */
	static String remove(String id) {
		Path jar = jar(id);
		if (jar == null) {
			return "This mod cannot be removed from here";
		}
		for (ModContainer other : FabricLoader.getInstance().getAllMods()) {
			String otherId = other.getMetadata().getId();
			if (otherId.equals(id) || queued(otherId)) {
				continue;
			}
			for (ModDependency d : other.getMetadata().getDependencies()) {
				if (d.getKind() == ModDependency.Kind.DEPENDS && d.getModId().equals(id)) {
					return "Needed by " + other.getMetadata().getName();
				}
			}
		}
		queue().add(jar.toString());
		if (!write() || !startCleaner()) {
			queue().remove(jar.toString());
			write();
			return "Could not remove this mod";
		}
		return null;
	}

	static void undo(String id) {
		Path jar = jar(id);
		if (jar != null && queue().remove(jar.toString())) {
			write();
		}
	}

	private static boolean write() {
		try {
			Files.write(list(), new ArrayList<>(queue));
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	static java.util.Optional<Long> cleanerPid() {
		return java.util.Optional.ofNullable(cleaner).map(Process::pid);
	}

	private static boolean startCleaner() {
		if (cleaner != null) {
			return true;
		}
		try {
			boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
			Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
			Path own = FabricLoader.getInstance().getModContainer("pane").orElseThrow().getOrigin().getPaths().get(0);
			cleaner = new ProcessBuilder(java.toString(), "-cp", own.toString(), "dev.pane.PaneCleaner",
				Long.toString(ProcessHandle.current().pid()), list().toString())
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.DISCARD)
				.start();
		} catch (Exception e) {
			cleaner = null;
		}
		return cleaner != null;
	}
}
