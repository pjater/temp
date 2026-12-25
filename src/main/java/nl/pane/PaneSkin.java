package nl.pane;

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

	/** Call on the render thread. */
	private static boolean register() {
		if (texture != null) {
			return true;
		}
		try {
			BufferedImage in = ImageIO.read(new ByteArrayInputStream(png));
			NativeImage img = new NativeImage(64, 64, true);
			for (int y = 0; y < Math.min(64, in.getHeight()); y++) {
				for (int x = 0; x < 64; x++) {
					img.setColorArgb(x, y, in.getRGB(x, y));
				}
			}
			if (in.getHeight() == 32) {
				for (int y = 0; y < 16; y++) {
					for (int x = 0; x < 16; x++) {
						img.setColorArgb(16 + x, 48 + y, in.getRGB(x, 16 + y));
						img.setColorArgb(32 + x, 48 + y, in.getRGB(40 + x, 16 + y));
					}
				}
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

	/** The textures your own player should be drawn with. */
	public static SkinTextures apply(SkinTextures original) {
		load();
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!cfg.enabled || !cfg.paneSkin || png == null || !mc.getSession().getUsername().equals(user) || !register()) {
			return original;
		}
		return original.withOverride(SkinTextures.SkinOverride.create(
			Optional.of(new AssetInfo.TextureAssetInfo(asset)), Optional.empty(), Optional.empty(),
			Optional.of(slim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE)));
	}
}
