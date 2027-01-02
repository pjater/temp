package dev.pane;

import java.io.DataInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Runs as its own small program: waits for the game (and the mod cleaner) to close, then starts the game again.
 * What to start comes in over standard input, so the login token is never written to disk. Plain Java only.
 */
public final class PaneRelauncher {
	private PaneRelauncher() {
	}

	public static void main(String[] args) throws Exception {
		DataInputStream in = new DataInputStream(System.in);
		String classPath = in.readUTF();
		List<String> command = new ArrayList<>();
		for (int n = in.readInt(); n > 0; n--) {
			command.add(in.readUTF());
		}
		// args[0] is the log, the rest are the processes to wait for
		for (int i = 1; i < args.length; i++) {
			var running = ProcessHandle.of(Long.parseLong(args[i]));
			if (running.isPresent()) {
				// a game that never closes must not get a second one next to it: this throws and stops
				running.get().onExit().get(2, TimeUnit.MINUTES);
			}
		}
		ProcessBuilder game = new ProcessBuilder(command)
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.appendTo(new File(args[0])));
		// an environment variable, because Windows limits how long a command line can be
		game.environment().put("CLASSPATH", classPath);
		game.start();
	}
}
