package nl.pane;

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
		if (!Files.exists(list)) {
			return;
		}
		for (String line : Files.readAllLines(list)) {
			Path jar = Path.of(line);
			Path bin = jar.resolveSibling("pane-removed");
			for (int attempt = 0; attempt < 20 && Files.exists(jar); attempt++) {
				try {
					Files.createDirectories(bin);
					Files.move(jar, bin.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
				} catch (Exception e) {
					Thread.sleep(500L);
				}
			}
		}
		Files.deleteIfExists(list);
	}
}
