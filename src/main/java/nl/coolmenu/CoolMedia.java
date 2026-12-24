package nl.coolmenu;

import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * What is playing (or paused) elsewhere on this PC, and the controls for it.
 * Windows: a small PowerShell helper that talks to the system media controls (the same source as the
 * volume flyout). Linux: the playerctl tool, if installed. Other systems: nothing, so the menu keeps its
 * own player.
 */
public final class CoolMedia {
	/** volume is 0..1, or -1 when unknown. */
	public record Now(boolean playing, float basePosition, long at, float length, float volume, String app,
			String title, String artist, String art) {
		public float position() {
			float p = basePosition + (playing ? (System.currentTimeMillis() - at) / 1000f : 0f);
			return length > 0f ? Math.min(length, p) : p;
		}
	}

	private static volatile Now current;
	private static volatile boolean reported;
	private static volatile OutputStream commands;
	private static long startedAt;
	private static boolean linux;
	private static volatile String frame = "";
	private static volatile int frameNumber;
	private static boolean videoWanted;

	/** Live pictures of the playing window are only available through the Windows helper. */
	public static boolean canShowVideo() {
		return !linux && commands != null;
	}

	/** Turns the live picture on or off; safe to call every frame. */
	public static void video(boolean on) {
		if (on != videoWanted && canShowVideo()) {
			videoWanted = on;
			frame = "";
			send("video " + (on ? "on" : "off"));
		}
	}

	/** File of the newest picture followed by "?number", or empty. */
	public static String frame() {
		return frame;
	}

	private CoolMedia() {
	}

	public static Now current() {
		return current;
	}

	/** True for the first moments, while it is not yet known whether something is playing. */
	public static boolean starting() {
		return startedAt != 0 && !reported && System.currentTimeMillis() - startedAt < 4000L;
	}

	public static void start() {
		if (startedAt != 0) {
			return;
		}
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		linux = os.contains("linux");
		if (!os.startsWith("windows") && !linux) {
			return;
		}
		startedAt = System.currentTimeMillis();
		Thread t = new Thread(linux ? CoolMedia::runLinux : CoolMedia::runWindows, "CoolMenu media");
		t.setDaemon(true);
		t.start();
	}

	public static void toggle() {
		Now n = current;
		if (n != null) {
			current = new Now(!n.playing(), n.position(), System.currentTimeMillis(), n.length(), n.volume(), n.app(),
				n.title(), n.artist(), n.art());
		}
		send("toggle", "play-pause");
	}

	/** Brings the program (and browser tab) that is playing to the front. Windows only. */
	public static void focus() {
		if (!linux) {
			send("focus");
		}
	}

	public static void next() {
		send("next", "next");
	}

	public static void previous() {
		send("prev", "previous");
	}

	public static void seek(float seconds) {
		Now n = current;
		if (n != null) {
			current = new Now(n.playing(), seconds, System.currentTimeMillis(), n.length(), n.volume(), n.app(),
				n.title(), n.artist(), n.art());
		}
		String s = String.format(Locale.ROOT, "%.2f", Math.max(0f, seconds));
		send("seek " + s, "position", s);
	}

	private static long lastVolume;

	public static void volume(float v) {
		Now n = current;
		if (n != null) {
			current = new Now(n.playing(), n.position(), System.currentTimeMillis(), n.length(), v, n.app(), n.title(),
				n.artist(), n.art());
		}
		// dragging the slider would otherwise start dozens of playerctl processes per second
		if (linux && System.currentTimeMillis() - lastVolume < 80L && v > 0.001f) {
			return;
		}
		lastVolume = System.currentTimeMillis();
		String s = String.format(Locale.ROOT, "%.3f", v);
		send("vol " + s, "volume", s);
	}

	private static void send(String windows, String... playerctl) {
		if (linux) {
			Thread t = new Thread(() -> playerctl(playerctl), "CoolMenu playerctl");
			t.setDaemon(true);
			t.start();
			return;
		}
		OutputStream out = commands;
		if (out == null) {
			return;
		}
		try {
			out.write((windows + "\n").getBytes(StandardCharsets.UTF_8));
			out.flush();
		} catch (IOException e) {
			commands = null;
		}
	}

	// ------------------------------------------------------------------ Windows
	private static void runWindows() {
		try {
			Path script = FabricLoader.getInstance().getConfigDir().resolve("coolmenu").resolve("media-bridge.ps1");
			Files.createDirectories(script.getParent());
			try (InputStream in = CoolMedia.class.getResourceAsStream("/assets/coolmenu/media/bridge.ps1")) {
				if (in == null) {
					return;
				}
				Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
			}
			Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy",
				"Bypass", "-File", script.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			commands = p.getOutputStream();
			// closing the input ends the helper, also when the game exits
			Runtime.getRuntime().addShutdownHook(new Thread(p::destroy));
			try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null) {
					parse(line);
				}
			}
		} catch (Throwable e) {
			System.err.println("[CoolMenu] Media controls unavailable: " + e);
		}
		commands = null;
		current = null;
		reported = true;
	}

	/** M, status, position, length, volume, app, title, artist (tab separated), or N for nothing. */
	private static void parse(String line) {
		String[] f = line.split("\t", -1);
		if (f[0].equals("V")) {
			frame = f.length > 1 && !f[1].isEmpty() ? f[1] + "?" + (++frameNumber) : "";
		} else if (f[0].equals("N")) {
			current = null;
			reported = true;
		} else if (f[0].equals("M") && f.length >= 8) {
			current = new Now(f[1].equalsIgnoreCase("Playing"), number(f[2]), System.currentTimeMillis(), number(f[3]),
				number(f[4]), f[5], f[6], f[7], f.length > 8 ? f[8] : "");
			reported = true;
		}
	}

	private static float number(String s) {
		try {
			return Float.parseFloat(s.trim().replace(',', '.'));
		} catch (NumberFormatException e) {
			return 0f;
		}
	}

	// ------------------------------------------------------------------ Linux
	private static String playerctl(String... args) {
		try {
			String[] cmd = new String[args.length + 1];
			cmd[0] = "playerctl";
			System.arraycopy(args, 0, cmd, 1, args.length);
			Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			if (!p.waitFor(2, TimeUnit.SECONDS)) {
				p.destroy();
				return "";
			}
			return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
		} catch (IOException e) {
			return null; // playerctl is not installed
		} catch (InterruptedException e) {
			return "";
		}
	}

	private static void runLinux() {
		String format = "{{status}}\t{{position}}\t{{mpris:length}}\t{{volume}}\t{{playerName}}\t{{title}}\t{{artist}}\t{{mpris:artUrl}}";
		while (true) {
			String out = playerctl("metadata", "--format", format);
			if (out == null) {
				reported = true;
				return;
			}
			String[] f = out.split("\t", -1);
			if (f.length >= 7 && (f[0].equals("Playing") || f[0].equals("Paused"))) {
				String volume = f[3].isEmpty() ? "-1" : f[3];
				current = new Now(f[0].equals("Playing"), number(f[1]) / 1_000_000f, System.currentTimeMillis(),
					number(f[2]) / 1_000_000f, number(volume), f[4], f[5], f[6], f.length > 7 ? f[7] : "");
			} else {
				current = null;
			}
			reported = true;
			try {
				Thread.sleep(1000L);
			} catch (InterruptedException e) {
				return;
			}
		}
	}
}
