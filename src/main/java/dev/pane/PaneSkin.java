package dev.pane;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** The skin picked in Pane. It is remembered and laid over the vanilla and Essential skin of your own player. */
public final class PaneSkin {
	private static boolean loaded;
	private static String user = "";
	private static boolean slim;
	private static byte[] png;
	private static Identifier asset;
	private static Identifier texture;
	private static int next;

	private PaneSkin() {
	}

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane");
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			JsonObject info = new Gson().fromJson(Files.readString(dir().resolve("worn.json")), JsonObject.class);
			png = Files.readAllBytes(dir().resolve("worn.png"));
			user = info.get("user").getAsString();
			slim = info.get("slim").getAsBoolean();
		} catch (Exception ignored) {
			png = null; // nothing worn yet
		}
	}

	static void wear(String name, byte[] skin, boolean isSlim) {
		loaded = true;
		user = name;
		png = skin;
		slim = isSlim;
		texture = null;
		try {
			Files.createDirectories(dir());
			Files.write(dir().resolve("worn.png"), skin);
			JsonObject info = new JsonObject();
			info.addProperty("user", name);
			info.addProperty("slim", isSlim);
			Files.writeString(dir().resolve("worn.json"), info.toString());
		} catch (Exception e) {
			System.err.println("[Pane] Could not remember the skin: " + e);
		}
	}

	static boolean slim() {
		return slim;
	}

	static Identifier menuTexture(String name) {
		load();
		return png != null && name.equals(user) && register() ? texture : null;
	}

	/** The base layer of a skin: head, body, arms and legs, as {x1, y1, x2, y2}. The rest are outer layers. */
	private static final int[][] BASE = {{0, 0, 32, 16}, {0, 16, 64, 32}, {16, 48, 48, 64}};

	/** Like vanilla, the base layer can never be see-through: empty pixels turn black. */
	private static void makeSolid(BufferedImage img) {
		for (int[] r : BASE) {
			for (int y = r[1]; y < Math.min(r[3], img.getHeight()); y++) {
				for (int x = r[0]; x < r[2]; x++) {
					int p = img.getRGB(x, y);
					img.setRGB(x, y, (p >>> 24) == 0 ? 0xFF000000 : p | 0xFF000000);
				}
			}
		}
	}

	/** A 64x64 or 64x32 skin as ARGB with a solid base layer; null when it is not a skin. */
	private static BufferedImage read(byte[] skin) throws java.io.IOException {
		BufferedImage in = ImageIO.read(new ByteArrayInputStream(skin));
		if (in == null || in.getWidth() != 64 || (in.getHeight() != 64 && in.getHeight() != 32)) {
			return null;
		}
		BufferedImage out = new BufferedImage(64, in.getHeight(), BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, 64, in.getHeight(), in.getRGB(0, 0, 64, in.getHeight(), null, 0, 64), 0, 64);
		makeSolid(out);
		return out;
	}

	/** The PNG as it may be uploaded: with a solid base layer. */
	static byte[] solid(byte[] skin) {
		try {
			BufferedImage img = read(skin);
			if (img != null) {
				java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
				ImageIO.write(img, "png", out);
				return out.toByteArray();
			}
		} catch (java.io.IOException ignored) {
		}
		return skin;
	}

	/** The pixels of a skin texture (always 64x64), or null when it is not a skin. */
	static NativeImage image(byte[] skin) throws java.io.IOException {
		BufferedImage in = read(skin);
		if (in == null) {
			return null;
		}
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
		return img;
	}

	/** Call on the render thread. */
	private static boolean register() {
		if (texture != null) {
			return true;
		}
		try {
			NativeImage img = image(png);
			if (img == null) {
				png = null;
				return false;
			}
			String name = "worn/" + next++;
			asset = Identifier.of("pane", name);
			Identifier id = Identifier.of("pane", "textures/" + name + ".png");
			MinecraftClient.getInstance().getTextureManager()
				.registerTexture(id, new NativeImageBackedTexture(id::toString, img));
			texture = id;
			return true;
		} catch (Exception e) {
			System.err.println("[Pane] Not a skin: " + e);
			png = null;
			return false;
		}
	}

	/** The textures your own player should be drawn with: the picked skin, then the picked cape. */
	public static SkinTextures apply(SkinTextures original) {
		load();
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.paneSkin) {
			return original;
		}
		SkinTextures textures = original;
		if (png != null && MinecraftClient.getInstance().getSession().getUsername().equals(user) && register()) {
			textures = original.withOverride(SkinTextures.SkinOverride.create(
				Optional.of(new AssetInfo.TextureAssetInfo(asset)), Optional.empty(), Optional.empty(),
				Optional.of(slim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE)));
		}
		return PaneCape.apply(textures);
	}
}
