package nl.coolmenu;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * CoolMenu's own video player. It looks the playing video up on YouTube (yt-dlp), decodes it (FFmpeg) and shows
 * it muted, in step with the position of the original player, which keeps playing the sound.
 */
final class CoolVideo {
	static final int W = 960, H = 540;
	private static final int FPS = 24;
	static final Identifier ID = Identifier.of("coolmenu", "media/video");
	static final String INSTALL = "winget install yt-dlp.yt-dlp";

	enum State { IDLE, SEARCHING, PLAYING, NO_TOOLS, NOT_FOUND }

	private volatile State state = State.IDLE;
	private volatile int run;
	private String key = "";
	private volatile Process process;
	private final int[] pending = new int[W * H];
	private volatile boolean fresh;
	private boolean hasPicture;
	private NativeImageBackedTexture texture;

	/** Music programs have no video to look for. */
	static boolean possible(CoolMedia.Now now) {
		if (now == null || now.length() <= 0f) {
			return false;
		}
		String app = now.app().toLowerCase(Locale.ROOT);
		for (String music : new String[] {"spotify", "music", "itunes", "vlc", "foobar", "aimp", "mediaplayer"}) {
			if (app.contains(music)) {
				return false;
			}
		}
		return true;
	}

	State state() {
		return state;
	}

	/** Call every frame while video is wanted; true when there is a picture to draw. Render thread only. */
	boolean update(CoolMedia.Now now) {
		String wanted = now.title() + "|" + now.artist() + "|" + Math.round(now.length());
		if (!wanted.equals(key)) {
			stop();
			key = wanted;
			int mine = run;
			state = State.SEARCHING;
			Thread t = new Thread(() -> work(mine, now), "CoolMenu video");
			t.setDaemon(true);
			t.start();
		}
		if (fresh) {
			if (texture == null) {
				texture = new NativeImageBackedTexture(ID::toString, new NativeImage(W, H, false));
				MinecraftClient.getInstance().getTextureManager().registerTexture(ID, texture);
			}
			NativeImage image = texture.getImage();
			synchronized (pending) {
				for (int y = 0; y < H; y++) {
					for (int x = 0; x < W; x++) {
						image.setColorArgb(x, y, pending[y * W + x]);
					}
				}
				fresh = false;
			}
			texture.upload();
			hasPicture = true;
		}
		return hasPicture;
	}

	/** Forgets the current video and ends the decoder. */
	void stop() {
		run++;
		key = "";
		fresh = false;
		hasPicture = false;
		state = State.IDLE;
		kill(process);
	}

	private static void kill(Process p) {
		if (p != null) {
			// the winget shortcuts start the real program as a child
			p.descendants().forEach(ProcessHandle::destroy);
			p.destroy();
		}
	}

	private void work(int mine, CoolMedia.Now first) {
		try {
			String ytdlp = tool("yt-dlp", "--version");
			String ffmpeg = tool("ffmpeg", "-version");
			if (ytdlp == null || ffmpeg == null) {
				fail(mine, State.NO_TOOLS);
				return;
			}
			String url = find(ytdlp, first);
			if (url == null) {
				fail(mine, State.NOT_FOUND);
				return;
			}
			int failures = 0;
			while (mine == run && failures < 3) {
				failures = play(mine, ffmpeg, url) ? 0 : failures + 1;
			}
			fail(mine, State.NOT_FOUND);
		} catch (Exception e) {
			System.err.println("[CoolMenu] Video failed: " + e);
			fail(mine, State.NOT_FOUND);
		}
	}

	private void fail(int mine, State why) {
		if (mine == run) {
			state = why;
		}
	}

	private static float position() {
		CoolMedia.Now now = CoolMedia.current();
		return now == null ? 0f : now.position();
	}

	/** Decodes from the current position until a jump in time; false when nothing came out at all. */
	private boolean play(int mine, String ffmpeg, String url) throws IOException, InterruptedException {
		// a little ahead, to cover the time the decoder needs to start
		float start = position() + 1f;
		Process p = new ProcessBuilder(ffmpeg, "-nostdin", "-loglevel", "error", "-ss",
			String.format(Locale.ROOT, "%.2f", start), "-i", url, "-an", "-sn", "-vf",
			"scale=" + W + ":" + H + ":force_original_aspect_ratio=decrease,pad=" + W + ":" + H + ":-1:-1,fps=" + FPS,
			"-f", "rawvideo", "-pix_fmt", "rgba", "pipe:1").redirectError(ProcessBuilder.Redirect.DISCARD).start();
		process = p;
		byte[] raw = new byte[W * H * 4];
		int n = 0;
		try (DataInputStream in = new DataInputStream(p.getInputStream())) {
			while (mine == run) {
				in.readFully(raw);
				float at = start + n++ / (float) FPS;
				// wait for the sound to get there; this also holds the picture while paused
				float now = position();
				while (mine == run && at > now) {
					if (at - now > 3f) {
						return true; // jumped back
					}
					Thread.sleep(5L);
					now = position();
				}
				if (now - at > 2f && n > FPS) {
					return true; // jumped forward
				}
				if (now - at > 0.15f) {
					continue; // behind: drop this picture to catch up
				}
				synchronized (pending) {
					for (int i = 0, j = 0; i < pending.length; i++, j += 4) {
						pending[i] = 0xFF000000 | ((raw[j] & 255) << 16) | ((raw[j + 1] & 255) << 8) | (raw[j + 2] & 255);
					}
					fresh = true;
				}
				state = State.PLAYING;
			}
		} catch (java.io.EOFException end) {
			Thread.sleep(500L);
		} finally {
			kill(p);
		}
		return n > 0;
	}

	/** Searches YouTube for the title and takes the result with the same length; returns its stream address. */
	private static String find(String ytdlp, CoolMedia.Now now) throws IOException, InterruptedException {
		String query = (now.title() + " " + now.artist()).replace('"', ' ');
		String best = null;
		float off = 3.5f;
		for (String line : output(ytdlp, "ytsearch8:" + query, "--flat-playlist", "--no-warnings", "--print",
				"%(id)s %(duration)s")) {
			String[] f = line.trim().split(" ");
			try {
				float d = Math.abs(Float.parseFloat(f[1]) - now.length());
				if (d < off) {
					off = d;
					best = f[0];
				}
			} catch (RuntimeException ignored) {
				// no duration: a live stream or not a video
			}
		}
		if (best == null) {
			return null;
		}
		for (String line : output(ytdlp, "-f", "bv*[height<=540][vcodec^=avc1]/bv*[height<=720]/b", "-g",
				"--no-warnings", "https://www.youtube.com/watch?v=" + best)) {
			if (line.startsWith("http")) {
				return line.trim();
			}
		}
		return null;
	}

	private static File links() {
		String local = System.getenv("LOCALAPPDATA");
		return local == null ? null : new File(local, "Microsoft/WinGet/Links");
	}

	private static ProcessBuilder builder(String... command) {
		ProcessBuilder b = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
		// a launcher that was open during the install does not know the new PATH yet (yt-dlp needs Deno)
		File links = links();
		if (links != null) {
			String name = b.environment().containsKey("Path") ? "Path" : "PATH";
			b.environment().merge(name, links.getAbsolutePath(), (old, add) -> add + File.pathSeparator + old);
		}
		return b;
	}

	private static List<String> output(String... command) throws IOException, InterruptedException {
		Path file = Files.createTempFile("coolmenu", ".txt");
		try {
			Process p = builder(command).redirectOutput(file.toFile()).start();
			if (!p.waitFor(40, TimeUnit.SECONDS)) {
				kill(p);
			}
			return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().toList();
		} finally {
			Files.deleteIfExists(file);
		}
	}

	/** Looks in config/coolmenu/tools, in winget's folder and on the PATH. */
	private static String tool(String name, String versionFlag) {
		File own = FabricLoader.getInstance().getConfigDir().resolve("coolmenu/tools/" + name + ".exe").toFile();
		if (own.isFile()) {
			return own.getAbsolutePath();
		}
		File links = links();
		if (links != null && new File(links, name + ".exe").exists()) {
			return new File(links, name + ".exe").getAbsolutePath();
		}
		try {
			Process p = new ProcessBuilder(name, versionFlag).redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(ProcessBuilder.Redirect.DISCARD).start();
			p.waitFor(10, TimeUnit.SECONDS);
			return name;
		} catch (Exception e) {
			return null;
		}
	}
}
