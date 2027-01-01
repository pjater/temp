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
				if (Files.exists(old) && Files.exists(staged) && bin(old)) {
					Files.move(staged, Path.of(p[2]), StandardCopyOption.REPLACE_EXISTING);
				} else {
					Files.deleteIfExists(staged);
				}
			}
			Files.deleteIfExists(updates);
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
