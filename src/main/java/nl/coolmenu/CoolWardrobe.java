package nl.coolmenu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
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
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Two wardrobes: the skins saved in the Minecraft Launcher (launcher_skins.json) and CoolMenu's own
 * folder of PNG files (config/coolmenu/wardrobe), which Essential's saved skins can be copied into.
 */
final class CoolWardrobe {
	record Look(String name, boolean slim, byte[] png) {
	}

	private static final Map<Look, Identifier> TEXTURES = new HashMap<>();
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

	static List<Look> launcher() {
		List<Look> list = new ArrayList<>();
		String home = System.getProperty("user.home", "");
		String appData = System.getenv("APPDATA");
		List<Path> places = new ArrayList<>();
		places.add(MinecraftClient.getInstance().runDirectory.toPath().resolve("launcher_skins.json"));
		if (appData != null) {
			places.add(Path.of(appData, ".minecraft", "launcher_skins.json"));
		}
		places.add(Path.of(home, "Library", "Application Support", "minecraft", "launcher_skins.json"));
		places.add(Path.of(home, ".minecraft", "launcher_skins.json"));
		for (Path p : places) {
			if (!Files.exists(p)) {
				continue;
			}
			try {
				JsonObject skins = JsonParser.parseString(Files.readString(p)).getAsJsonObject()
					.getAsJsonObject("customSkins");
				for (Map.Entry<String, JsonElement> e : skins.entrySet()) {
					JsonObject o = e.getValue().getAsJsonObject();
					if (!o.has("skinImage")) {
						continue;
					}
					String data = o.get("skinImage").getAsString();
					String name = o.has("name") ? o.get("name").getAsString() : "";
					list.add(new Look(name.isBlank() ? "Skin " + (list.size() + 1) : name,
						o.has("slim") && o.get("slim").getAsBoolean(),
						Base64.getDecoder().decode(data.substring(data.indexOf(',') + 1))));
				}
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not read the launcher skins: " + e);
			}
			break;
		}
		return list;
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
			String message = "Imported " + added + " skins" + (failed > 0 ? ", " + failed + " failed" : "");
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
	private static Identifier texture(Look look) {
		if (TEXTURES.containsKey(look)) {
			return TEXTURES.get(look);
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
		TEXTURES.put(look, id);
		return id;
	}

	/** Front view, 16 x 32 skin pixels times unit, with the top left at (x, y). */
	static void front(DrawContext c, Look look, float x, float y, float unit) {
		Identifier id = texture(look);
		if (id == null) {
			return;
		}
		int arm = look.slim() ? 3 : 4;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(unit, unit);
		// base layer, then hat, jacket, sleeves and trousers
		part(c, id, 4, 0, 8, 8, 8, 8);
		part(c, id, 4, 8, 20, 20, 8, 12);
		part(c, id, 4 - arm, 8, 44, 20, arm, 12);
		part(c, id, 12, 8, 36, 52, arm, 12);
		part(c, id, 4, 20, 4, 20, 4, 12);
		part(c, id, 8, 20, 20, 52, 4, 12);
		part(c, id, 4, 0, 40, 8, 8, 8);
		part(c, id, 4, 8, 20, 36, 8, 12);
		part(c, id, 4 - arm, 8, 44, 36, arm, 12);
		part(c, id, 12, 8, 52, 52, arm, 12);
		part(c, id, 4, 20, 4, 36, 4, 12);
		part(c, id, 8, 20, 4, 52, 4, 12);
		c.getMatrices().popMatrix();
	}

	private static void part(DrawContext c, Identifier id, int x, int y, int u, int v, int w, int h) {
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, 64, 64, CoolUi.a(0xFFFFFFFF));
	}
}
