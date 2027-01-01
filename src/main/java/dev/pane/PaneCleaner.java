package dev.pane;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Runs as its own small program: Java keeps mod jars locked while Minecraft runs, so this waits for the game
 * to close and then moves the listed jars to mods/pane-removed. Plain Java only.
 */
public final class PaneCleaner {
	private PaneCleaner() {
	}

	public static void main(String[] args) throws Exception {
		ProcessHandle.of(Long.parseLong(args[0])).ifPresent(game -> game.onExit().join());
		Path list = Path.of(args[1]);
		if (Files.exists(list)) {
			for (String line : Files.readAllLines(list)) {
				bin(Path.of(line));
			}
			Files.deleteIfExists(list);
		}
		Path updates = list.resolveSibling("pane-updates.txt");
		if (Files.exists(updates)) {
			for (String line : Files.readAllLines(updates)) {
				String[] p = line.split("\t");
				if (p.length != 3) {
					continue;
				}
				Path old = Path.of(p[0]);
				Path staged = Path.of(p[1]);
				// the new jar only goes in when the old one is really gone: two of one mod stops the game
				if (Files.exists(old) && Files.exists(staged)) {
					replace(old, staged, Path.of(p[2]));
				} else {
					Files.deleteIfExists(staged);
				}
			}
			Files.deleteIfExists(updates);
		}
		Path deletes = list.resolveSibling("pane-delete.txt");
		if (Files.exists(deletes)) {
			for (String line : Files.readAllLines(deletes)) {
				try {
					Files.deleteIfExists(Path.of(line));
				} catch (Exception ignored) {
				}
			}
			Files.deleteIfExists(deletes);
		}
	}

	/** The old jar steps aside first (two of one mod stops the game) and is deleted once the new one is in. */
	private static void replace(Path old, Path staged, Path target) throws InterruptedException {
		Path aside = old.resolveSibling(old.getFileName() + ".old");
		for (int attempt = 0; attempt < 20; attempt++) {
			try {
				Files.move(old, aside, StandardCopyOption.REPLACE_EXISTING);
				break;
			} catch (Exception e) {
				Thread.sleep(500L);
			}
		}
		try {
			if (Files.exists(old)) {
				Files.deleteIfExists(staged);
				return;
			}
			Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
			Files.deleteIfExists(aside);
		} catch (Exception e) {
			try {
				Files.move(aside, old);
			} catch (Exception ignored) {
			}
		}
	}

	private static boolean bin(Path jar) throws InterruptedException {
		Path bin = jar.resolveSibling("pane-removed");
		for (int attempt = 0; attempt < 20 && Files.exists(jar); attempt++) {
			try {
				Files.createDirectories(bin);
				Files.move(jar, bin.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception e) {
				Thread.sleep(500L);
			}
		}
		return !Files.exists(jar);
	}
}
