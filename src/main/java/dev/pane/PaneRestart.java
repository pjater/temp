package dev.pane;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.io.DataOutputStream;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** One click: the game saves and closes as usual, and PaneRelauncher starts it again with the same settings. */
public final class PaneRestart {
	private static boolean started;

	private PaneRestart() {
	}

	public static void restart() {
		if (started) {
			return;
		}
		try {
			FabricLoader fabric = FabricLoader.getInstance();
			boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
			String java = ProcessHandle.current().info().command().orElse(
				Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java").toString());

			List<String> command = new ArrayList<>();
			command.add(java);
			for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
				// a debugger port is still taken by the game that is closing
				if (!arg.startsWith("-agentlib:jdwp") && !arg.startsWith("-Xrunjdwp")) {
					command.add(arg);
				}
			}
			// Fabric's own start class: some launchers start the game through a helper that cannot run twice
			command.add("net.fabricmc.loader.impl.launch.knot.KnotClient");
			command.addAll(List.of(fabric.getLaunchArguments(false)));

			Path own = fabric.getModContainer("pane").orElseThrow().getOrigin().getPaths().get(0);
			Path logs = fabric.getGameDir().resolve("logs");
			Files.createDirectories(logs);
			File log = logs.resolve("pane-restart.log").toFile();

			List<String> helper = new ArrayList<>(List.of(java, "-cp", own.toString(), "dev.pane.PaneRelauncher",
				log.getAbsolutePath(), Long.toString(ProcessHandle.current().pid())));
			// removed and updated mods are moved after the game closes: the new game starts after that
			PaneRemover.cleanerPid().ifPresent(pid -> helper.add(Long.toString(pid)));
			Process process = new ProcessBuilder(helper)
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.appendTo(log))
				.start();
			try (DataOutputStream out = new DataOutputStream(process.getOutputStream())) {
				out.writeUTF(System.getProperty("java.class.path"));
				out.writeInt(command.size());
				for (String part : command) {
					out.writeUTF(part);
				}
			}
			started = true;
		} catch (Exception e) {
			PaneToast.error("Could not restart", String.valueOf(e.getMessage()));
			return;
		}
		MinecraftClient.getInstance().scheduleStop();
	}
}
