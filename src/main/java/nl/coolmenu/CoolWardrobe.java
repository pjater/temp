package nl.coolmenu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Two wardrobes: the skins saved in the Minecraft Launcher (launcher_skins.json) and CoolMenu's own
 * folder of PNG files (config/coolmenu/wardrobe), which Essential's saved skins can be copied into.
 */
final class CoolWardrobe {
	record Look(String name, boolean slim, byte[] png) {
	}

	private static final Map<String, Identifier> TEXTURES = new HashMap<>();
	private static int next;
	/** The skin picked this session, so the menu can show it right away. */
	private static Identifier worn;
	private static boolean wornSlim;
	private static String wornBy = "";

	private CoolWardrobe() {
	}

	static Identifier worn(String user) {
		return user.equals(wornBy) ? worn : null;
	}

	static boolean wornSlim() {
		return wornSlim;
	}

	static File folder() {
		File dir = FabricLoader.getInstance().getConfigDir().resolve("coolmenu").resolve("wardrobe").toFile();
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
				list.add(new Look(name.replaceAll("_[0-9a-f]{6}$", ""), slim, Files.readAllBytes(f.toPath())));
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not read a skin: " + e);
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
							list.add(new Look(name.isBlank() ? "Skin " + (list.size() + 1) : name, slim, png));
						} catch (Exception bad) {
							System.err.println("[CoolMenu] Skipped a launcher skin: " + bad);
						}
					}
				}
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not read " + p + ": " + e);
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
			return CoolEssential.skins().size();
		} catch (Throwable t) {
			return -1;
		}
	}

	/** Copies every skin saved in Essential into the CoolMenu folder. done runs on the render thread. */
	static void importEssential(Consumer<String> done) {
		List<CoolEssential.Saved> saved;
		try {
			saved = CoolEssential.skins();
		} catch (Throwable t) {
			System.err.println("[CoolMenu] Could not read Essential's skins: " + t);
			done.accept("Could not read Essential's skins");
			return;
		}
		if (saved.isEmpty()) {
			done.accept("No skins yet: open Essential's wardrobe once");
			return;
		}
		File dir = folder();
		background("CoolMenu skin import", () -> {
			HttpClient http = HttpClient.newHttpClient();
			int added = 0;
			int failed = 0;
			for (CoolEssential.Saved s : saved) {
				try {
					String name = s.name().replaceAll("[^A-Za-z0-9 #_-]", "").trim();
					File out = new File(dir, (name.isEmpty() ? "Skin" : name) + "_"
						+ s.hash().substring(0, Math.min(6, s.hash().length())) + (s.slim() ? "_slim" : "") + ".png");
					if (out.exists()) {
						continue;
					}
					HttpResponse<byte[]> r = http.send(HttpRequest.newBuilder(
						URI.create("https://textures.minecraft.net/texture/" + s.hash())).build(),
						HttpResponse.BodyHandlers.ofByteArray());
					if (r.statusCode() != 200) {
						failed++;
						continue;
					}
					Files.write(out.toPath(), r.body());
					added++;
				} catch (Exception e) {
					failed++;
				}
			}
			String message = (added == 0 && failed == 0 ? "Your Essential skins are already here"
				: "Imported " + added + " skins") + (failed > 0 ? ", " + failed + " failed" : "");
			MinecraftClient.getInstance().execute(() -> done.accept(message));
		});
	}

	/** Uploads the skin to Mojang for the signed-in account. */
	static void wear(Look look, Consumer<String> done) {
		MinecraftClient mc = MinecraftClient.getInstance();
		String token = mc.getSession().getAccessToken();
		String user = mc.getSession().getUsername();
		done.accept("Changing skin...");
		background("CoolMenu skin upload", () -> {
			String message;
			boolean ok = false;
			try {
				String line = "----CoolMenu" + System.nanoTime();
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
				message = ok ? "Skin changed" : "Mojang refused the skin (" + r.statusCode() + ")";
			} catch (Exception e) {
				message = "Could not reach Mojang";
			}
			boolean success = ok;
			String text = message;
			mc.execute(() -> {
				if (success) {
					worn = texture(look);
					wornSlim = look.slim();
					wornBy = user;
				}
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
				id = Identifier.of("coolmenu", "wardrobe/" + next++);
				MinecraftClient.getInstance().getTextureManager()
					.registerTexture(id, new NativeImageBackedTexture(id::toString, img));
			}
		} catch (Exception e) {
			System.err.println("[CoolMenu] Not a skin: " + e);
		}
		TEXTURES.put(key, id);
		return id;
	}
}
