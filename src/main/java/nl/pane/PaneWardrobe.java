package nl.pane;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Two wardrobes: the skins saved in the Minecraft Launcher (launcher_skins.json) and Pane's own
 * folder of PNG files (config/pane/wardrobe), which Essential's saved skins can be copied into.
 */
final class PaneWardrobe {
	/** file is null for skins of the launcher, which cannot be changed here. */
	record Look(String name, boolean slim, byte[] png, File file) {
	}

	enum Added {
		ADDED, DUPLICATE, INVALID
	}

	/** Remembers where skins came from, so an import never brings the same one in twice. */
	private static final class Index {
		Map<String, String> sources = new HashMap<>();
		long essentialImported;
	}

	private static Index index;

	private static final Map<String, Identifier> TEXTURES = new HashMap<>();
	private static int next;
	/** The skin picked this session, so the menu can show it right away. */
	private static Identifier worn;
	private static boolean wornSlim;
	private static String wornBy = "";

	private PaneWardrobe() {
	}

	static Identifier worn(String user) {
		if (user.equals(wornBy)) {
			return worn;
		}
		return PaneSkin.menuTexture(user);
	}

	static boolean wornSlim() {
		return wornBy.isEmpty() ? PaneSkin.slim() : wornSlim;
	}

	static File folder() {
		File dir = FabricLoader.getInstance().getConfigDir().resolve("pane").resolve("wardrobe").toFile();
		dir.mkdirs();
		return dir;
	}

	static List<Look> own() {
		List<Look> list = new ArrayList<>();
		File[] files = folder().listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
		if (files == null) {
			return list;
		}
		Arrays.sort(files);
		for (File f : files) {
			try {
				String name = f.getName().substring(0, f.getName().length() - 4);
				boolean slim = name.endsWith("_slim");
				if (slim) {
					name = name.substring(0, name.length() - 5);
				}
				list.add(new Look(name.replaceAll("_[0-9a-f]{6}$", ""), slim, Files.readAllBytes(f.toPath()), f));
			} catch (Exception e) {
				System.err.println("[Pane] Could not read a skin: " + e);
			}
		}
		return list;
	}

	/** Every place the Minecraft Launcher may keep its skin library. */
	private static List<Path> launcherFiles() {
		String home = System.getProperty("user.home", "");
		String appData = System.getenv("APPDATA");
		List<Path> dirs = new ArrayList<>();
		if (appData != null) {
			dirs.add(Path.of(appData, ".minecraft"));
		}
		dirs.add(Path.of(home, "Library", "Application Support", "minecraft"));
		dirs.add(Path.of(home, ".minecraft"));
		dirs.add(MinecraftClient.getInstance().runDirectory.toPath());
		List<Path> files = new ArrayList<>();
		for (Path dir : dirs) {
			for (String name : new String[] {"launcher_skins.json", "launcher_custom_skins.json"}) {
				Path p = dir.resolve(name).toAbsolutePath().normalize();
				if (!files.contains(p) && Files.isRegularFile(p)) {
					files.add(p);
				}
			}
		}
		return files;
	}

	static boolean launcherFound() {
		return !launcherFiles().isEmpty();
	}

	/**
	 * The launcher's library. Current launchers keep the skins under "skins", older ones under "customSkins".
	 * All files that exist are read, so an empty one in the game folder cannot hide the real library.
	 */
	static List<Look> launcher() {
		List<Look> list = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Path p : launcherFiles()) {
			try {
				JsonObject root = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
				for (String section : new String[] {"skins", "customSkins"}) {
					JsonElement skins = root.get(section);
					if (skins == null || !skins.isJsonObject()) {
						continue;
					}
					for (Map.Entry<String, JsonElement> e : skins.getAsJsonObject().entrySet()) {
						try {
							JsonObject o = e.getValue().getAsJsonObject();
							String data = string(o, "skinImage");
							if (data.isEmpty()) {
								continue;
							}
							byte[] png = Base64.getMimeDecoder().decode(data.substring(data.indexOf(',') + 1));
							boolean slim = o.has("slim") && !o.get("slim").isJsonNull() && o.get("slim").getAsBoolean();
							if (!seen.add(key(png) + slim)) {
								continue;
							}
							String name = string(o, "name");
							list.add(new Look(name.isBlank() ? "Skin " + (list.size() + 1) : name, slim, png, null));
						} catch (Exception bad) {
							System.err.println("[Pane] Skipped a launcher skin: " + bad);
						}
					}
				}
			} catch (Exception e) {
				System.err.println("[Pane] Could not read " + p + ": " + e);
			}
		}
		return list;
	}

	private static String string(JsonObject o, String name) {
		JsonElement e = o.get(name);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static String key(byte[] png) {
		return png.length + ":" + Arrays.hashCode(png);
	}

	/** Changes when a skin is added, removed or saved, so the list can refresh itself. */
	static String signature(boolean own) {
		StringBuilder s = new StringBuilder();
		if (own) {
			File[] files = folder().listFiles();
			if (files != null) {
				Arrays.sort(files);
				for (File f : files) {
					s.append(f.getName()).append(f.length()).append(f.lastModified());
				}
			}
		} else {
			for (Path p : launcherFiles()) {
				File f = p.toFile();
				s.append(p).append(f.length()).append(f.lastModified());
			}
		}
		return s.toString();
	}

	/** How many skins Essential has loaded right now; -1 when they cannot be read. */
	static int essentialCount() {
		try {
			return PaneEssential.skins().size();
		} catch (Throwable t) {
			return -1;
		}
	}

	private static Path indexPath() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane").resolve("skins.json");
	}

	private static synchronized Index index() {
		if (index == null) {
			try {
				if (Files.isRegularFile(indexPath())) {
					index = new Gson().fromJson(Files.readString(indexPath()), Index.class);
				}
			} catch (Exception ignored) {
			}
			if (index == null || index.sources == null) {
				index = new Index();
			}
		}
		return index;
	}

	private static synchronized void saveIndex() {
		try {
			Files.writeString(indexPath(), new Gson().toJson(index()));
		} catch (Exception e) {
			System.err.println("[Pane] Could not save the skin index: " + e);
		}
	}

	/** When the last Essential import ran; 0 when there never was one. */
	static long essentialImported() {
		return index().essentialImported;
	}

	/** The same for two files that show the same skin, however they were saved; null when it is not a skin. */
	private static String pixelKey(byte[] png) {
		try {
			BufferedImage in = ImageIO.read(new ByteArrayInputStream(png));
			if (in == null || in.getWidth() != 64 || (in.getHeight() != 64 && in.getHeight() != 32)) {
				return null;
			}
			int[] px = in.getRGB(0, 0, 64, in.getHeight(), null, 0, 64);
			ByteBuffer bytes = ByteBuffer.allocate(px.length * 4);
			for (int p : px) {
				// the colour of a see-through pixel does not count
				bytes.putInt((p >>> 24) == 0 ? 0 : p);
			}
			return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(bytes.array()));
		} catch (Exception e) {
			return null;
		}
	}

	private static String clean(String name) {
		String s = name.replaceAll("[^A-Za-z0-9 #_-]", "").trim();
		while (s.toLowerCase().endsWith("_slim")) {
			s = s.substring(0, s.length() - 5);
		}
		if (s.length() > 40) {
			s = s.substring(0, 40).trim();
		}
		return s.isEmpty() ? "Skin" : s;
	}

	private static File free(File dir, String base, String end) {
		File f = new File(dir, base + end);
		for (int i = 2; f.exists(); i++) {
			f = new File(dir, base + " " + i + end);
		}
		return f;
	}

	/** Adds a skin unless the list already has one with the same pixels. */
	static synchronized Added add(String name, byte[] png, boolean slim, String source) {
		String key = pixelKey(png);
		if (key == null) {
			return Added.INVALID;
		}
		for (Look look : own()) {
			if (key.equals(pixelKey(look.png()))) {
				if (source != null) {
					index().sources.put(look.file().getName(), source);
					saveIndex();
				}
				return Added.DUPLICATE;
			}
		}
		try {
			File out = free(folder(), clean(name), (slim ? "_slim" : "") + ".png");
			Files.write(out.toPath(), png);
			if (source != null) {
				index().sources.put(out.getName(), source);
				saveIndex();
			}
			return Added.ADDED;
		} catch (Exception e) {
			System.err.println("[Pane] Could not save a skin: " + e);
			return Added.INVALID;
		}
	}

	/** Changes the name and arm width. The skin keeps its place in the import index. */
	static synchronized boolean edit(Look look, String name, boolean slim) {
		File old = look.file();
		if (old == null) {
			return false;
		}
		String stem = old.getName().substring(0, old.getName().length() - 4);
		if (stem.endsWith("_slim")) {
			stem = stem.substring(0, stem.length() - 5);
		}
		Matcher hex = Pattern.compile("_[0-9a-f]{6}$").matcher(stem);
		String suffix = hex.find() ? hex.group() : "";
		String base = clean(name) + suffix;
		String end = (slim ? "_slim" : "") + ".png";
		if (old.getName().equals(base + end)) {
			return true;
		}
		File out = free(old.getParentFile(), base, end);
		if (!old.renameTo(out)) {
			return false;
		}
		String source = index().sources.remove(old.getName());
		if (source != null) {
			index().sources.put(out.getName(), source);
			saveIndex();
		}
		return true;
	}

	static synchronized boolean delete(Look look) {
		if (look.file() == null || !look.file().delete()) {
			return false;
		}
		index().sources.remove(look.file().getName());
		saveIndex();
		return true;
	}

	/** Saves a copy of the skin to the Downloads folder; null when that failed. */
	static File download(Look look) {
		try {
			File dir = new File(System.getProperty("user.home", "."), "Downloads");
			if (!dir.isDirectory()) {
				dir = FabricLoader.getInstance().getConfigDir().resolve("pane").resolve("downloads").toFile();
				dir.mkdirs();
			}
			File out = free(dir, clean(look.name()), ".png");
			Files.write(out.toPath(), look.png());
			return out;
		} catch (Exception e) {
			return null;
		}
	}

	private static String message(Added added) {
		return switch (added) {
			case ADDED -> "Skin added";
			case DUPLICATE -> "This skin is already in your list";
			case INVALID -> "That is not a 64x64 skin";
		};
	}

	/** Opens the file chooser of the operating system. */
	static void addFromFile(boolean slim, Consumer<String> done) {
		background("Pane file chooser", () -> {
			String result;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(1);
				filters.put(stack.UTF8("*.png"));
				filters.flip();
				String chosen = TinyFileDialogs.tinyfd_openFileDialog("Choose a skin", "", filters, "PNG skin", false);
				if (chosen == null) {
					result = "";
				} else {
					Path p = Path.of(chosen);
					String name = p.getFileName().toString().replaceAll("(?i)\\.png$", "");
					result = message(Files.size(p) > 1_000_000L ? Added.INVALID
						: add(name, Files.readAllBytes(p), slim || name.endsWith("_slim"), null));
				}
			} catch (Throwable e) {
				System.err.println("[Pane] Could not open the file: " + e);
				result = "Could not open that file";
			}
			String text = result;
			MinecraftClient.getInstance().execute(() -> done.accept(text));
		});
	}

	static void addFromUrl(String url, boolean slim, Consumer<String> done) {
		background("Pane skin download", () -> {
			String result;
			try {
				URI uri = URI.create(url.trim());
				if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
					throw new IllegalArgumentException("not a web address");
				}
				String path = uri.getPath() == null ? "" : uri.getPath();
				String name = path.substring(path.lastIndexOf('/') + 1).replaceAll("(?i)\\.png$", "");
				byte[] png = get(uri);
				result = message(add(name.isEmpty() || name.length() > 24 ? "Web skin" : name, png, slim, null));
			} catch (Exception e) {
				result = "Could not download a skin from that address";
			}
			String text = result;
			MinecraftClient.getInstance().execute(() -> done.accept(text));
		});
	}

	/** Takes the skin a player is wearing right now, with their arm width. */
	static void addFromName(String player, Consumer<String> done) {
		background("Pane skin lookup", () -> {
			String result;
			try {
				String name = player.trim();
				if (!name.matches("[A-Za-z0-9_]{1,16}")) {
					throw new IllegalArgumentException("not a username");
				}
				JsonObject user = json(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name));
				JsonObject profile = json(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/"
					+ user.get("id").getAsString()));
				String data = profile.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
				JsonObject skin = JsonParser.parseString(new String(Base64.getDecoder().decode(data), StandardCharsets.UTF_8))
					.getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
				boolean slim = skin.has("metadata")
					&& "slim".equals(string(skin.getAsJsonObject("metadata"), "model"));
				byte[] png = get(URI.create(skin.get("url").getAsString().replace("http://", "https://")));
				result = message(add(user.get("name").getAsString(), png, slim, null));
			} catch (Exception e) {
				result = "No skin found for that username";
			}
			String text = result;
			MinecraftClient.getInstance().execute(() -> done.accept(text));
		});
	}

	private static byte[] get(URI uri) throws Exception {
		HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(8)).build();
		HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
			.header("User-Agent", "Pane").build(), HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream in = r.body()) {
			byte[] body = in.readNBytes(1_000_001);
			if (r.statusCode() != 200 || body.length > 1_000_000) {
				throw new IllegalStateException("HTTP " + r.statusCode());
			}
			return body;
		}
	}

	private static JsonObject json(URI uri) throws Exception {
		return JsonParser.parseString(new String(get(uri), StandardCharsets.UTF_8)).getAsJsonObject();
	}

	/**
	 * Copies the Essential skins that are not in the list yet. Skins that were imported before, also when they
	 * were renamed or changed since, are left alone. done runs on the render thread.
	 */
	static void importEssential(Consumer<String> done) {
		List<PaneEssential.Saved> saved;
		try {
			saved = PaneEssential.skins();
		} catch (Throwable t) {
			System.err.println("[Pane] Could not read Essential's skins: " + t);
			done.accept("Could not read Essential's skins");
			return;
		}
		if (saved.isEmpty()) {
			done.accept("No skins yet: open Essential's wardrobe once");
			return;
		}
		background("Pane skin import", () -> {
			Set<String> sources = new HashSet<>();
			List<String> names = new ArrayList<>();
			synchronized (PaneWardrobe.class) {
				for (Look look : own()) {
					String file = look.file().getName();
					names.add(file);
					String source = index().sources.get(file);
					if (source != null) {
						sources.add(source);
					}
				}
			}
			int added = 0;
			int kept = 0;
			int failed = 0;
			for (PaneEssential.Saved s : saved) {
				String source = "essential:" + s.hash();
				// files of earlier versions carry the start of the hash in their name
				String old = "_" + s.hash().substring(0, Math.min(6, s.hash().length()));
				if (sources.contains(source) || names.stream().anyMatch(n -> n.contains(old))) {
					kept++;
					continue;
				}
				try {
					byte[] png = get(URI.create("https://textures.minecraft.net/texture/" + s.hash()));
					Added result = add(s.name(), png, s.slim(), source);
					if (result == Added.ADDED) {
						added++;
						sources.add(source);
					} else if (result == Added.DUPLICATE) {
						kept++;
					} else {
						failed++;
					}
				} catch (Exception e) {
					failed++;
				}
			}
			if (added > 0 || kept > 0) {
				index().essentialImported = System.currentTimeMillis();
				saveIndex();
			}
			String message = (added == 0 ? "No new skins" : "Added " + added + (added == 1 ? " new skin" : " new skins"))
				+ (kept > 0 ? ", " + kept + " already in your list" : "") + (failed > 0 ? ", " + failed + " failed" : "");
			MinecraftClient.getInstance().execute(() -> done.accept(message));
		});
	}

	/** Uploads the skin to Mojang for the signed-in account. */
	static void wear(Look look, Consumer<String> done) {
		MinecraftClient mc = MinecraftClient.getInstance();
		String token = mc.getSession().getAccessToken();
		String user = mc.getSession().getUsername();
		done.accept("Changing skin...");
		background("Pane skin upload", () -> {
			String message;
			boolean ok = false;
			try {
				String line = "----Pane" + System.nanoTime();
				ByteArrayOutputStream body = new ByteArrayOutputStream();
				body.write(("--" + line + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n"
					+ (look.slim() ? "slim" : "classic") + "\r\n--" + line
					+ "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
					+ "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
				body.write(look.png());
				body.write(("\r\n--" + line + "--\r\n").getBytes(StandardCharsets.UTF_8));
				HttpResponse<String> r = HttpClient.newHttpClient().send(HttpRequest
					.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/skins"))
					.header("Authorization", "Bearer " + token)
					.header("Content-Type", "multipart/form-data; boundary=" + line)
					.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
					HttpResponse.BodyHandlers.ofString());
				ok = r.statusCode() == 200;
				message = ok ? "Skin changed" : "Only visible to you: Mojang refused (" + r.statusCode() + ")";
			} catch (Exception e) {
				message = "Only visible to you: could not reach Mojang";
			}
			boolean success = ok;
			String text = message;
			mc.execute(() -> {
				// shown in your own game even when Mojang refuses or cannot be reached
				PaneSkin.wear(user, look.png(), look.slim());
				worn = texture(look);
				wornSlim = look.slim();
				wornBy = user;
				done.accept(text);
			});
		});
	}

	private static void background(String name, Runnable task) {
		Thread t = new Thread(task, name);
		t.setDaemon(true);
		t.start();
	}

	/** The skin as a 64x64 texture, or null when the file is not a skin. */
	static Identifier texture(Look look) {
		String key = key(look.png());
		if (TEXTURES.containsKey(key)) {
			return TEXTURES.get(key);
		}
		Identifier id = null;
		try {
			BufferedImage in = ImageIO.read(new ByteArrayInputStream(look.png()));
			if (in != null && in.getWidth() == 64 && (in.getHeight() == 64 || in.getHeight() == 32)) {
				NativeImage img = new NativeImage(64, 64, true);
				for (int y = 0; y < in.getHeight(); y++) {
					for (int x = 0; x < 64; x++) {
						img.setColorArgb(x, y, in.getRGB(x, y));
					}
				}
				if (in.getHeight() == 32) {
					// old skins have one arm and one leg: use them for both sides
					for (int y = 0; y < 16; y++) {
						for (int x = 0; x < 16; x++) {
							img.setColorArgb(16 + x, 48 + y, in.getRGB(x, 16 + y));
							img.setColorArgb(32 + x, 48 + y, in.getRGB(40 + x, 16 + y));
						}
					}
				}
				id = Identifier.of("pane", "wardrobe/" + next++);
				MinecraftClient.getInstance().getTextureManager()
					.registerTexture(id, new NativeImageBackedTexture(id::toString, img));
			}
		} catch (Exception e) {
			System.err.println("[Pane] Not a skin: " + e);
		}
		TEXTURES.put(key, id);
		return id;
	}
}
