package dev.pane;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Capes. Two kinds: the capes your Minecraft account owns (others see those too) and your own PNG files in
 * config/pane/capes (only you see those). The choice is remembered and laid over your own player.
 */
public final class PaneCape {
	record Cape(String name, byte[] png, String id, boolean active, File file) {
	}

	private static final String PROFILE = "https://api.minecraftservices.com/minecraft/profile";

	private static boolean loaded;
	/** The account the choice below belongs to; empty when nothing was ever picked. */
	private static String user = "";
	/** The picked cape; null with a user set means: no cape. */
	private static byte[] worn;
	private static List<Cape> account = List.of();
	private static boolean fetching;
	private static boolean fetched;
	/** The account's capes have been asked for once, with or without success. */
	private static boolean answered;
	private static long askedAt;
	/** After a failed request (often: too many at once) the next try waits until then. */
	private static long retryAt;

	private static final Map<String, Identifier> TEXTURES = new HashMap<>();
	/** Textures whose wing area is painted, so they can be used for an elytra too. */
	private static final Map<Identifier, Boolean> WINGS = new HashMap<>();
	private static int next;

	private PaneCape() {
	}

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane");
	}

	static File folder() {
		File f = dir().resolve("capes").toFile();
		f.mkdirs();
		return f;
	}

	private static String me() {
		return MinecraftClient.getInstance().getSession().getUsername();
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			JsonObject info = new Gson().fromJson(Files.readString(dir().resolve("cape.json")), JsonObject.class);
			worn = info.get("none").getAsBoolean() ? null : Files.readAllBytes(dir().resolve("cape.png"));
			user = info.get("user").getAsString();
		} catch (Exception ignored) {
			worn = null; // nothing picked yet
		}
	}

	private static void remember(byte[] png) {
		loaded = true;
		user = me();
		worn = png;
		try {
			Files.createDirectories(dir());
			if (png != null) {
				Files.write(dir().resolve("cape.png"), png);
			}
			JsonObject info = new JsonObject();
			info.addProperty("user", user);
			info.addProperty("none", png == null);
			Files.writeString(dir().resolve("cape.json"), info.toString());
		} catch (Exception e) {
			System.err.println("[Pane] Could not remember the cape: " + e);
		}
	}

	private static boolean picked() {
		load();
		return me().equals(user);
	}

	/** The cape to show on your figure in the menus, or null. */
	static Identifier menuTexture() {
		if (picked()) {
			return worn == null ? null : texture(worn);
		}
		for (Cape cape : account) {
			if (cape.active()) {
				return texture(cape.png());
			}
		}
		return null;
	}

	static boolean isWorn(Cape cape) {
		if (picked()) {
			return worn != null && Arrays.equals(worn, cape.png());
		}
		return cape.active();
	}

	static boolean noneWorn() {
		return picked() && worn == null;
	}

	static boolean wings(Identifier id) {
		return WINGS.getOrDefault(id, false);
	}

	static SkinTextures apply(SkinTextures original) {
		if (!picked()) {
			return original;
		}
		if (worn == null) {
			return new SkinTextures(original.body(), null, null, original.model(), original.secure());
		}
		Identifier id = texture(worn);
		if (id == null) {
			return original;
		}
		String path = id.getPath();
		Identifier asset = Identifier.of("pane", path.substring("textures/".length(), path.length() - ".png".length()));
		AssetInfo.TextureAssetInfo cape = new AssetInfo.TextureAssetInfo(asset);
		// a cape without painted wings leaves the elytra as it was
		return original.withOverride(SkinTextures.SkinOverride.create(Optional.empty(), Optional.of(cape),
			WINGS.getOrDefault(id, false) ? Optional.of(cape) : Optional.empty(), Optional.empty()));
	}

	/** A cape as a 64x32 layout (or a larger multiple of it); null when the file is not a cape. */
	private static BufferedImage read(byte[] png) throws java.io.IOException {
		BufferedImage in = ImageIO.read(new ByteArrayInputStream(png));
		if (in == null) {
			return null;
		}
		int w = in.getWidth();
		int h = in.getHeight();
		boolean full = w % 64 == 0 && w <= 1024 && h * 2 == w;
		// the small OptiFine sizes: the same layout with the empty edges cut off
		boolean small = (w == 22 && h == 17) || (w == 46 && h == 22);
		if (!full && !small) {
			return null;
		}
		BufferedImage out = new BufferedImage(full ? w : 64, full ? h : 32, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, w, h, in.getRGB(0, 0, w, h, null, 0, w), 0, w);
		return out;
	}

	/** Call on the render thread. */
	static Identifier texture(byte[] png) {
		String key = png.length + ":" + Arrays.hashCode(png);
		if (TEXTURES.containsKey(key)) {
			return TEXTURES.get(key);
		}
		Identifier id = null;
		try {
			BufferedImage in = read(png);
			if (in != null) {
				int w = in.getWidth();
				int h = in.getHeight();
				NativeImage img = new NativeImage(w, h, true);
				boolean wings = false;
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; x++) {
						int p = in.getRGB(x, y);
						img.setColorArgb(x, y, p);
						// the elytra sits at x 22..46, y 0..22 of the 64x32 layout
						wings |= x >= w * 24 / 64 && x < w * 46 / 64 && y >= h * 2 / 32 && y < h * 22 / 32
							&& (p >>> 24) != 0;
					}
				}
				Identifier made = Identifier.of("pane", "textures/cape/" + next++ + ".png");
				MinecraftClient.getInstance().getTextureManager()
					.registerTexture(made, new NativeImageBackedTexture(made::toString, img));
				WINGS.put(made, wings);
				id = made;
			}
		} catch (Exception e) {
			System.err.println("[Pane] Not a cape: " + e);
		}
		TEXTURES.put(key, id);
		return id;
	}

	private static List<Cape> own = List.of();
	private static long ownRead;

	static List<Cape> list() {
		if (!fetched && System.currentTimeMillis() >= retryAt) {
			fetch();
		}
		long now = System.currentTimeMillis();
		if (now - ownRead > 1000L) {
			ownRead = now;
			List<Cape> files = new ArrayList<>();
			File[] found = folder().listFiles((d, n) -> n.toLowerCase().endsWith(".png"));
			if (found != null) {
				Arrays.sort(found);
				for (File f : found) {
					try {
						if (f.length() <= 1_000_000L) {
							String name = f.getName().substring(0, f.getName().length() - 4);
							files.add(new Cape(name, Files.readAllBytes(f.toPath()), null, false, f));
						}
					} catch (Exception e) {
						System.err.println("[Pane] Could not read a cape: " + e);
					}
				}
			}
			own = files;
		}
		List<Cape> all = new ArrayList<>(account);
		// your own files wait for the account's capes, but not for ever
		if (answered || System.currentTimeMillis() - askedAt > 10_000L) {
			all.addAll(own);
		}
		return all;
	}

	static void refresh() {
		fetched = false;
		retryAt = 0L;
		ownRead = 0L;
	}

	static boolean rename(Cape cape, String name) {
		File old = cape.file();
		String clean = name.replaceAll("[^A-Za-z0-9 #_-]", "").trim();
		if (old == null || clean.isEmpty()) {
			return false;
		}
		if (old.getName().equals(clean + ".png")) {
			return true;
		}
		File out = new File(old.getParentFile(), clean + ".png");
		// never over another cape; changing only capitals is the same file on some systems
		for (int i = 2; out.exists() && !out.getName().equalsIgnoreCase(old.getName()); i++) {
			out = new File(old.getParentFile(), clean + " " + i + ".png");
		}
		ownRead = 0L;
		return old.renameTo(out);
	}

	static boolean delete(Cape cape) {
		boolean wasWorn = picked() && worn != null && Arrays.equals(worn, cape.png());
		if (cape.file() == null || !cape.file().delete()) {
			return false;
		}
		ownRead = 0L;
		if (wasWorn) {
			user = "";
			worn = null;
			try {
				Files.deleteIfExists(dir().resolve("cape.json"));
				Files.deleteIfExists(dir().resolve("cape.png"));
			} catch (Exception e) {
				System.err.println("[Pane] Could not forget the cape: " + e);
			}
		}
		return true;
	}

	private static void fetch() {
		if (fetching) {
			return;
		}
		fetching = true;
		fetched = true;
		if (askedAt == 0L) {
			askedAt = System.currentTimeMillis();
		}
		String token = MinecraftClient.getInstance().getSession().getAccessToken();
		background("Pane cape list", () -> {
			List<Cape> found = new ArrayList<>();
			boolean ok = false;
			try {
				HttpResponse<String> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(PROFILE))
					.header("Authorization", "Bearer " + token).timeout(java.time.Duration.ofSeconds(9)).build(),
					HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) {
					JsonElement capes = JsonParser.parseString(r.body()).getAsJsonObject().get("capes");
					for (JsonElement e : capes.getAsJsonArray()) {
						JsonObject o = e.getAsJsonObject();
						byte[] png = PaneWardrobe.get(URI.create(o.get("url").getAsString().replace("http://", "https://")));
						found.add(new Cape(o.get("alias").getAsString(), png, o.get("id").getAsString(),
							"ACTIVE".equals(o.get("state").getAsString()), null));
					}
					ok = true;
				}
			} catch (Exception e) {
				System.err.println("[Pane] Could not get your capes: " + e);
			}
			boolean success = ok;
			MinecraftClient.getInstance().execute(() -> {
				// a refused request must never empty the list that is already shown
				if (success) {
					account = found;
				} else {
					fetched = false;
					retryAt = System.currentTimeMillis() + 20_000L;
				}
				fetching = false;
				answered = true;
			});
		});
	}

	/** Puts a cape on; null takes it off. Account capes and "no cape" are also sent to Mojang. */
	static void wear(Cape cape, Consumer<String> done) {
		remember(cape == null ? null : cape.png());
		if (cape != null && cape.id() == null) {
			done.accept("Cape on; only you can see this one");
			return;
		}
		done.accept("Changing cape...");
		String token = MinecraftClient.getInstance().getSession().getAccessToken();
		background("Pane cape change", () -> {
			String message;
			try {
				HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(PROFILE + "/capes/active"))
					.header("Authorization", "Bearer " + token);
				if (cape == null) {
					request.DELETE();
				} else {
					JsonObject body = new JsonObject();
					body.addProperty("capeId", cape.id());
					request.header("Content-Type", "application/json")
						.PUT(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
				}
				int code = HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding())
					.statusCode();
				if (code == 200) {
					String chosen = cape == null ? null : cape.id();
					MinecraftClient.getInstance().execute(() -> account = account.stream()
						.map(c -> new Cape(c.name(), c.png(), c.id(), c.id().equals(chosen), null)).toList());
				}
				message = code == 200 ? "Cape changed; others see it after you rejoin"
					: "Only visible to you: Mojang refused (" + code + ")";
			} catch (Exception e) {
				message = "Only visible to you: could not reach Mojang";
			}
			String text = message;
			MinecraftClient.getInstance().execute(() -> {
				done.accept(text);
			});
		});
	}

	static void addFromFile(Consumer<String> done) {
		background("Pane file chooser", () -> {
			String result;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(1);
				filters.put(stack.UTF8("*.png"));
				filters.flip();
				String chosen = TinyFileDialogs.tinyfd_openFileDialog("Choose a cape", "", filters, "PNG cape", false);
				if (chosen == null) {
					result = "";
				} else {
					Path p = Path.of(chosen);
					if (Files.size(p) > 1_000_000L || read(Files.readAllBytes(p)) == null) {
						result = "That is not a cape (64x32 PNG)";
					} else {
						String name = p.getFileName().toString().replaceAll("(?i)\\.png$", "");
						File out = new File(folder(), name + ".png");
						for (int i = 2; out.exists(); i++) {
							out = new File(folder(), name + " " + i + ".png");
						}
						Files.copy(p, out.toPath());
						result = "Cape added";
					}
				}
			} catch (Throwable e) {
				System.err.println("[Pane] Could not open the file: " + e);
				result = "Could not open that file";
			}
			String text = result;
			MinecraftClient.getInstance().execute(() -> {
				ownRead = 0L;
				if (!text.isEmpty()) {
					done.accept(text);
				}
			});
		});
	}

	private static void background(String name, Runnable task) {
		Thread t = new Thread(task, name);
		t.setDaemon(true);
		t.start();
	}
}
