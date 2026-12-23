package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Resource packs: with "Pack-proof" off, a pack that brings its own texture wins over CoolMenu's drawing.
 * Also makes dark copies of grey GUI textures that are not drawn in code (container previews of other mods).
 */
public final class CoolPacks {
	private static final Map<Identifier, String> PACK = new HashMap<>();
	private static final Map<String, Identifier> DARK = new HashMap<>();
	private static long checkedAt;
	private static int next;

	private CoolPacks() {
	}

	/** Which pack a texture comes from ("" when it does not exist); looked up again every few seconds. */
	private static String pack(Identifier file) {
		long now = System.currentTimeMillis();
		if (now - checkedAt > 3000L) {
			checkedAt = now;
			PACK.clear();
		}
		return PACK.computeIfAbsent(file, id -> MinecraftClient.getInstance().getResourceManager()
			.getResource(id).map(Resource::getPackId).orElse(""));
	}

	/** True when CoolMenu has to step aside for a resource pack. */
	public static boolean yields(Identifier file) {
		if (CoolConfig.get().packProof) {
			return false;
		}
		String pack = pack(file);
		return pack.startsWith("file/") || pack.startsWith("server") || pack.equals("programmer_art")
			|| pack.equals("high_contrast");
	}

	public static boolean yieldsSprite(String sprite) {
		return yields(Identifier.of("minecraft", "textures/gui/sprites/" + sprite + ".png"));
	}

	/** A dark copy of a container-like GUI texture, or null when the original should be drawn. */
	public static Identifier recolored(Identifier file) {
		CoolConfig cfg = CoolConfig.get();
		String path = file.getPath();
		if (!cfg.enabled || !cfg.themedGuis || "coolmenu".equals(file.getNamespace()) || !path.startsWith("textures/")
			|| !(path.contains("container") || path.contains("shulker") || path.contains("tooltip"))
			|| yields(file)) {
			return null;
		}
		String key = file + "|" + pack(file);
		if (DARK.containsKey(key)) {
			return DARK.get(key);
		}
		Identifier made = null;
		try {
			Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager().getResource(file);
			if (resource.isPresent()) {
				try (InputStream in = resource.get().getInputStream()) {
					NativeImage img = NativeImage.read(in);
					for (int y = 0; y < img.getHeight(); y++) {
						for (int x = 0; x < img.getWidth(); x++) {
							img.setColorArgb(x, y, darken(img.getColorArgb(x, y)));
						}
					}
					Identifier id = Identifier.of("coolmenu", "recolor/" + next++);
					MinecraftClient.getInstance().getTextureManager()
						.registerTexture(id, new NativeImageBackedTexture(id::toString, img));
					made = id;
				}
			}
		} catch (Exception e) {
			System.err.println("[CoolMenu] Could not recolour " + file + ": " + e);
		}
		DARK.put(key, made);
		return made;
	}

	/** Greys become the theme's dark tones, coloured pixels stay. */
	private static int darken(int argb) {
		int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
		if ((argb >>> 24) == 0 || Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 18) {
			return argb;
		}
		int lum = (r + g + b) / 3;
		int tone = lum > 225 ? 0xFF2E3A66 : lum > 170 ? 0xFF11152A : lum > 110 ? 0xFF222A4A
			: lum > 60 ? 0xFF0A0D1B : 0xFF070913;
		return (argb & 0xFF000000) | (CoolRender.pal(tone) & 0xFFFFFF);
	}
}
