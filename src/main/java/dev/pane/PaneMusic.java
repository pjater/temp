package dev.pane;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * The menu music player: the mp3 / ogg / wav files in config/pane/music. The first time, Minecraft's background
 * music is copied there; with an empty folder the game's menu music plays. All methods are called on the client thread; only decoding runs in the background.
 */
public final class PaneMusic {
	private record Track(String title, String artist, Path file, Identifier asset) {
	}

	private record Pcm(AudioFormat format, byte[] data) {
	}

	private static final List<Track> TRACKS = new ArrayList<>();
	private static final java.util.Map<String, String> COVERS = new java.util.HashMap<>();
	private static Clip clip;
	private static int index;
	private static int generation;
	private static boolean started;
	private static boolean wantPlay;
	private static boolean loading;
	private static boolean muted;
	private static int failures;
	private static boolean filling;

	private PaneMusic() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane").resolve("music");
	}

	/** Starts the first song the first time the menu opens; later calls only pick up new files. */
	public static void init() {
		fill();
		scan();
		if (!started && !TRACKS.isEmpty()) {
			started = true;
			wantPlay = true;
			load(0);
		}
	}

	/**
	 * Copies the game's background music into the music folder, once. Songs you delete afterwards stay away: the
	 * marker file says it has been done.
	 */
	private static void fill() {
		Path marker = folder().resolve(".minecraft-music");
		if (filling || Files.exists(marker)) {
			return;
		}
		filling = true;
		MinecraftClient mc = MinecraftClient.getInstance();
		var found = mc.getResourceManager().findResources("sounds/music",
			id -> id.getNamespace().equals("minecraft") && id.getPath().endsWith(".ogg")
				&& (id.getPath().startsWith("sounds/music/menu/") || id.getPath().startsWith("sounds/music/game/")));
		Thread t = new Thread(() -> {
			boolean complete = !found.isEmpty();
			try {
				Files.createDirectories(folder());
				for (var entry : found.entrySet()) {
					String path = entry.getKey().getPath();
					String inner = path.substring("sounds/".length(), path.length() - ".ogg".length());
					// the game's own "Artist - Title", as its music toast shows it
					String key = inner.replace('/', '.');
					String name = net.minecraft.client.resource.language.I18n.hasTranslation(key)
						? net.minecraft.client.resource.language.I18n.translate(key)
						: "Minecraft - " + inner.substring(inner.lastIndexOf('/') + 1).replace('_', ' ');
					name = name.replaceAll("[^\\p{L}\\p{N} ._'()-]", "").trim();
					Path target = folder().resolve(name + ".ogg");
					if (Files.exists(target)) {
						continue;
					}
					Path part = folder().resolve(name + ".part");
					try (InputStream in = entry.getValue().getInputStream()) {
						Files.copy(in, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
						Files.move(part, target);
					} catch (IOException e) {
						complete = false;
						Files.deleteIfExists(part);
					}
				}
				if (complete) {
					Files.createFile(marker);
				}
			} catch (IOException e) {
				System.err.println("[Pane] Could not copy the game's music: " + e);
			}
			mc.execute(PaneMusic::scan);
		}, "Pane music copy");
		t.setDaemon(true);
		t.start();
	}

	private static void scan() {
		Track current = index < TRACKS.size() ? TRACKS.get(index) : null;
		TRACKS.clear();
		COVERS.clear();
		try {
			Files.createDirectories(folder());
			try (Stream<Path> files = Files.list(folder())) {
				files.sorted().forEach(f -> {
					String n = f.getFileName().toString();
					String low = n.toLowerCase(Locale.ROOT);
					if (low.endsWith(".mp3") || low.endsWith(".ogg") || low.endsWith(".wav")) {
						String base = n.substring(0, n.length() - 4);
						int dash = base.indexOf(" - ");
						TRACKS.add(new Track(dash > 0 ? base.substring(dash + 3) : base,
							dash > 0 ? base.substring(0, dash) : "My music", f, null));
					}
				});
			}
		} catch (IOException ignored) {
		}
		String[] names = {"Mutation", "Moog City 2", "Beginning 2", "Floating Trees"};
		boolean none = TRACKS.isEmpty();
		for (int i = 0; none && i < names.length; i++) {
			Identifier id = Identifier.of("minecraft", "sounds/music/menu/menu" + (i + 1) + ".ogg");
			if (MinecraftClient.getInstance().getResourceManager().getResource(id).isPresent()) {
				TRACKS.add(new Track(names[i], "C418", null, id));
			}
		}
		int at = TRACKS.indexOf(current);
		// the same song can move from the game's files to the folder while it plays
		for (int i = 0; at < 0 && current != null && i < TRACKS.size(); i++) {
			if (TRACKS.get(i).title().equals(current.title())) {
				at = i;
			}
		}
		index = Math.max(0, at);
	}

	public static String title() {
		return TRACKS.isEmpty() ? "No music" : TRACKS.get(index).title();
	}

	/**
	 * The cover of the current song as a file path, or "" when there is none. A picture with the song's name next to
	 * it wins; otherwise one of the game's paintings is put in music/covers (replace that file to change it).
	 */
	public static String cover() {
		if (TRACKS.isEmpty()) {
			return "";
		}
		Track track = TRACKS.get(index);
		String file = track.file() == null ? null : track.file().getFileName().toString();
		String name = file == null ? track.title() : file.substring(0, file.length() - 4);
		return COVERS.computeIfAbsent(name, PaneMusic::findCover);
	}

	private static String findCover(String name) {
		for (String type : new String[] {".png", ".jpg", ".jpeg"}) {
			Path own = folder().resolve(name + type);
			if (Files.exists(own)) {
				return own.toString();
			}
		}
		Path out = folder().resolve("covers").resolve(name + ".png");
		if (Files.exists(out)) {
			return out.toString();
		}
		var paintings = MinecraftClient.getInstance().getResourceManager().findResources("textures/painting",
			id -> id.getNamespace().equals("minecraft") && id.getPath().endsWith(".png")
				&& !id.getPath().endsWith("/back.png"));
		if (paintings.isEmpty()) {
			return "";
		}
		List<Identifier> ids = new ArrayList<>(paintings.keySet());
		ids.sort(java.util.Comparator.comparing(Identifier::toString));
		// steps of seven, so songs next to each other do not get look-alike paintings
		Identifier pick = ids.get(Math.floorMod(index * 7, ids.size()));
		try (InputStream in = paintings.get(pick).getInputStream()) {
			var source = javax.imageio.ImageIO.read(in);
			int side = Math.min(source.getWidth(), source.getHeight());
			var square = source.getSubimage((source.getWidth() - side) / 2, (source.getHeight() - side) / 2, side, side);
			var large = new java.awt.image.BufferedImage(512, 512, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			var g = large.createGraphics();
			// pixel art stays sharp
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
				java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			g.drawImage(square, 0, 0, 512, 512, null);
			g.dispose();
			Files.createDirectories(out.getParent());
			javax.imageio.ImageIO.write(large, "png", out.toFile());
			return out.toString();
		} catch (Exception e) {
			System.err.println("[Pane] Could not make a cover: " + e);
			return "";
		}
	}

	public static String artist() {
		if (failures > 0 && clip == null && !loading) {
			return "Cannot play this file";
		}
		return loading ? "Loading..." : TRACKS.isEmpty() ? "Click the note to add songs" : TRACKS.get(index).artist();
	}

	public static boolean playing() {
		return wantPlay;
	}

	public static boolean muted() {
		return muted;
	}

	public static float volumeLevel() {
		return PaneConfig.get().musicVolume;
	}

	public static void setVolume(float v) {
		PaneConfig.get().musicVolume = Math.max(0f, Math.min(1f, v));
		muted = false;
		volume();
	}

	/** True while something else (Spotify, a browser, ...) owns the music card: then the menu music stays silent. */
	private static boolean yielding() {
		return !PaneConfig.get().menuMusicOnly && PaneMedia.current() != null;
	}

	public static float length() {
		return clip == null ? 0f : clip.getMicrosecondLength() / 1_000_000f;
	}

	public static float position() {
		return clip == null ? 0f : Math.min(length(), clip.getMicrosecondPosition() / 1_000_000f);
	}

	public static void toggle() {
		wantPlay = !wantPlay;
		if (clip == null) {
			if (wantPlay && !loading) {
				load(index);
			}
			return;
		}
		if (wantPlay) {
			if (clip.getFramePosition() >= clip.getFrameLength()) {
				clip.setFramePosition(0);
			}
			clip.start();
		} else {
			clip.stop();
		}
	}

	public static void toggleMute() {
		muted = !muted;
		volume();
	}

	public static void skip(int direction) {
		if (TRACKS.isEmpty()) {
			return;
		}
		// like most players: "previous" first restarts the current song
		if (direction < 0 && position() > 3f) {
			seek(0f);
			return;
		}
		wantPlay = true;
		load(Math.floorMod(index + direction, TRACKS.size()));
	}

	public static void seek(float fraction) {
		if (clip == null) {
			return;
		}
		clip.stop();
		clip.flush();
		clip.setFramePosition((int) (Math.max(0f, Math.min(0.999f, fraction)) * clip.getFrameLength()));
		if (wantPlay) {
			clip.start();
		}
	}

	/** Every client tick: silence in worlds, no overlap with vanilla music, next song at the end. */
	public static void tick() {
		if (!PaneConfig.get().enabled && clip != null && clip.isRunning()) {
			clip.stop();
		}
		if (!started || !PaneConfig.get().enabled) {
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world != null) {
			if (clip != null && clip.isRunning()) {
				clip.stop();
			}
			return;
		}
		if (!wantPlay) {
			return;
		}
		mc.getMusicTracker().stop();
		if (yielding() || PaneMedia.starting()) {
			if (clip != null && clip.isRunning()) {
				clip.stop();
			}
			return;
		}
		if (clip != null) {
			volume();
			if (clip.getFramePosition() >= clip.getFrameLength()) {
				load((index + 1) % TRACKS.size());
			} else if (!clip.isRunning()) {
				clip.start();
			}
		}
	}

	private static void volume() {
		if (clip == null || !clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
			return;
		}
		FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
		float v = muted ? 0f : MinecraftClient.getInstance().options.getSoundVolume(SoundCategory.MASTER) * PaneConfig.get().musicVolume;
		float db = v <= 0.001f ? gain.getMinimum() : (float) (20.0 * Math.log10(v));
		gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
	}

	private static void load(int i) {
		index = i;
		int mine = ++generation;
		if (clip != null) {
			clip.close();
			clip = null;
		}
		if (TRACKS.isEmpty()) {
			return;
		}
		loading = true;
		Track track = TRACKS.get(i);
		MinecraftClient mc = MinecraftClient.getInstance();
		Thread t = new Thread(() -> {
			Clip made = null;
			try {
				Pcm pcm = decode(track);
				made = AudioSystem.getClip();
				made.open(pcm.format(), pcm.data(), 0, pcm.data().length);
			} catch (Throwable e) {
				System.err.println("[Pane] Cannot play " + track.title() + ": " + e);
				made = null;
			}
			Clip result = made;
			mc.execute(() -> {
				if (mine != generation) {
					if (result != null) {
						result.close();
					}
					return;
				}
				loading = false;
				clip = result;
				if (result == null) {
					// skip broken files, but never loop forever
					if (++failures < TRACKS.size() && wantPlay) {
						load((index + 1) % TRACKS.size());
					}
					return;
				}
				failures = 0;
				volume();
				if (wantPlay && mc.world == null && !yielding() && !PaneMedia.starting()) {
					result.start();
				}
			});
		}, "Pane music");
		t.setDaemon(true);
		t.start();
	}

	private static Pcm decode(Track track) throws Exception {
		byte[] bytes;
		if (track.file() != null) {
			bytes = Files.readAllBytes(track.file());
		} else {
			try (InputStream in = MinecraftClient.getInstance().getResourceManager()
					.getResource(track.asset()).orElseThrow().getInputStream()) {
				bytes = in.readAllBytes();
			}
		}
		String name = (track.file() != null ? track.file().toString() : track.asset().getPath()).toLowerCase(Locale.ROOT);
		if (name.endsWith(".mp3")) {
			return mp3(bytes);
		}
		if (name.endsWith(".ogg")) {
			return ogg(bytes);
		}
		try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(bytes))) {
			return new Pcm(in.getFormat(), in.readAllBytes());
		}
	}

	private static Pcm ogg(byte[] bytes) throws IOException {
		ByteBuffer in = MemoryUtil.memAlloc(bytes.length);
		in.put(bytes).flip();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer channels = stack.mallocInt(1);
			IntBuffer rate = stack.mallocInt(1);
			ShortBuffer pcm = STBVorbis.stb_vorbis_decode_memory(in, channels, rate);
			if (pcm == null) {
				throw new IOException("Not an ogg vorbis file");
			}
			byte[] out = new byte[pcm.remaining() * 2];
			ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm.duplicate());
			LibCStdlib.free(pcm);
			return new Pcm(new AudioFormat(rate.get(0), 16, channels.get(0), true, false), out);
		} finally {
			MemoryUtil.memFree(in);
		}
	}

	private static Pcm mp3(byte[] bytes) throws Exception {
		Bitstream stream = new Bitstream(new ByteArrayInputStream(bytes));
		Decoder decoder = new Decoder();
		ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length * 10);
		float rate = 44100f;
		int channels = 2;
		Header header;
		while ((header = stream.readFrame()) != null) {
			SampleBuffer frame = (SampleBuffer) decoder.decodeFrame(header, stream);
			rate = frame.getSampleFrequency();
			channels = frame.getChannelCount();
			short[] samples = frame.getBuffer();
			for (int i = 0; i < frame.getBufferLength(); i++) {
				out.write(samples[i] & 0xFF);
				out.write((samples[i] >> 8) & 0xFF);
			}
			stream.closeFrame();
		}
		stream.close();
		return new Pcm(new AudioFormat(rate, 16, channels, true, false), out.toByteArray());
	}
}
