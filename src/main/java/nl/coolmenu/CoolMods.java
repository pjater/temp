package nl.coolmenu;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Every mod that is installed, with its icon and (through Mod Menu's API, when present) its settings screen. */
final class CoolMods {
	record Info(String id, String name, String version, String description, String authors, boolean library) {
	}

	record Icon(Identifier id, int width, int height) {
	}

	private static List<Info> list;
	private static final Map<String, Optional<Icon>> ICONS = new HashMap<>();

	private CoolMods() {
	}

	static List<Info> list() {
		if (list != null) {
			return list;
		}
		List<Info> out = new ArrayList<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			ModMetadata m = mod.getMetadata();
			boolean library = m.getType().equals("builtin") || mod.getContainingMod().isPresent()
				|| m.getId().startsWith("fabric-") || m.getId().equals("mixinextras");
			String authors = m.getAuthors().stream().map(Person::getName).collect(Collectors.joining(", "));
			out.add(new Info(m.getId(), m.getName(), m.getVersion().getFriendlyString(), m.getDescription(), authors,
				library));
		}
		out.sort(Comparator.comparing(i -> i.name().toLowerCase(Locale.ROOT)));
		list = out;
		return out;
	}

	static Icon icon(String id) {
		return ICONS.computeIfAbsent(id, CoolMods::load).orElse(null);
	}

	private static Optional<Icon> load(String id) {
		try {
			ModContainer mod = FabricLoader.getInstance().getModContainer(id).orElseThrow();
			Path path = mod.findPath(mod.getMetadata().getIconPath(64).orElseThrow()).orElseThrow();
			try (InputStream in = Files.newInputStream(path)) {
				NativeImage image = NativeImage.read(in);
				Identifier key = Identifier.of("coolmenu", "modicon/" + id.toLowerCase(Locale.ROOT));
				MinecraftClient.getInstance().getTextureManager()
					.registerTexture(key, new NativeImageBackedTexture(key::toString, image));
				return Optional.of(new Icon(key, image.getWidth(), image.getHeight()));
			}
		} catch (Exception e) {
			return Optional.empty();
		}
	}

	private static Map<String, Object> factories;

	private static final Map<String, Boolean> HAS_CONFIG = new HashMap<>();

	static boolean modMenu() {
		return FabricLoader.getInstance().isModLoaded("modmenu");
	}

	/**
	 * Whether this mod really has a settings screen. Mod Menu hands out an empty factory for mods without
	 * one, so the screen is made once to see, and the answer is kept.
	 */
	static boolean hasConfig(String id, Screen parent) {
		if (id.equals("coolmenu")) {
			return true;
		}
		Boolean known = HAS_CONFIG.get(id);
		if (known == null) {
			known = config(id, parent) != null;
			HAS_CONFIG.put(id, known);
		}
		return known;
	}

	/** The website or source page of a mod, or null. */
	static String website(String id) {
		try {
			var contact = FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata().getContact();
			String url = contact.get("homepage").orElse(contact.get("sources").orElse(null));
			return url != null && url.startsWith("https://") ? url : null;
		} catch (Exception e) {
			return null;
		}
	}

	// ------------------------------------------------------------------ icon tiles
	private static final Map<String, Optional<CoolImages.Tex>> TILES = new HashMap<>();
	private static final Map<String, Integer> COLORS = new HashMap<>();

	private static BufferedImage picture(String id) throws Exception {
		ModContainer mod = FabricLoader.getInstance().getModContainer(id).orElseThrow();
		Path path = mod.findPath(mod.getMetadata().getIconPath(64).orElseThrow()).orElseThrow();
		try (InputStream in = Files.newInputStream(path)) {
			BufferedImage image = ImageIO.read(in);
			if (image == null) {
				throw new IllegalStateException("no picture");
			}
			return CoolImages.copy(image);
		}
	}

	/** The colour the icon has most of, preferring real colours over grey; the accent colour without an icon. */
	static int color(String id) {
		Integer found = COLORS.get(id);
		if (found != null) {
			return found;
		}
		int color = CoolUi.accent();
		try {
			BufferedImage img = picture(id);
			float[] weight = new float[512];
			float[][] sum = new float[512][3];
			int step = Math.max(1, Math.max(img.getWidth(), img.getHeight()) / 64);
			for (int y = 0; y < img.getHeight(); y += step) {
				for (int x = 0; x < img.getWidth(); x += step) {
					int p = img.getRGB(x, y);
					if ((p >>> 24) < 128) {
						continue;
					}
					int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
					int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
					float w = 0.08f + (max - min) / 255f;
					int bucket = (r >> 5) << 6 | (g >> 5) << 3 | (b >> 5);
					weight[bucket] += w;
					sum[bucket][0] += r * w;
					sum[bucket][1] += g * w;
					sum[bucket][2] += b * w;
				}
			}
			int best = 0;
			for (int i = 1; i < 512; i++) {
				if (weight[i] > weight[best]) {
					best = i;
				}
			}
			if (weight[best] > 0f) {
				color = 0xFF000000 | (int) (sum[best][0] / weight[best]) << 16 | (int) (sum[best][1] / weight[best]) << 8
					| (int) (sum[best][2] / weight[best]);
			}
		} catch (Exception ignored) {
		}
		COLORS.put(id, color);
		return color;
	}

	/**
	 * The icon as a square of exactly px screen pixels with its two left corners rounded, so it can fill the
	 * left end of a card from edge to edge. See-through parts get a dark shade of the icon's own colour.
	 */
	static CoolImages.Tex tile(String id, int px, int radius, boolean all) {
		String key = id + ":" + px + ":" + radius + ":" + all;
		Optional<CoolImages.Tex> found = TILES.get(key);
		if (found != null) {
			return found.orElse(null);
		}
		CoolImages.Tex tex = null;
		try {
			BufferedImage in = picture(id);
			int color = color(id);
			BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = out.createGraphics();
			g.setColor(new java.awt.Color(((color >> 16) & 255) / 3, ((color >> 8) & 255) / 3, (color & 255) / 3));
			g.fillRect(0, 0, px, px);
			if (in.getWidth() < px) {
				// pixel art stays crisp when it is made larger
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
					RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
				g.drawImage(in, 0, 0, px, px, null);
			} else {
				g.drawImage(CoolImages.scale(in, px, px), 0, 0, null);
			}
			g.dispose();
			int r = Math.min(radius, px / 2);
			for (int y = 0; y < r; y++) {
				for (int x = 0; x < r; x++) {
					float cover = CoolAnim.clamp01(r - (float) Math.hypot(r - x - 0.5f, r - y - 0.5f) + 0.5f);
					for (int yy : new int[] {y, px - 1 - y}) {
						int p = out.getRGB(x, yy);
						out.setRGB(x, yy, (Math.round((p >>> 24) * cover) << 24) | (p & 0xFFFFFF));
						if (all) {
							int q = out.getRGB(px - 1 - x, yy);
							out.setRGB(px - 1 - x, yy, (Math.round((q >>> 24) * cover) << 24) | (q & 0xFFFFFF));
						}
					}
				}
			}
			tex = CoolImages.texture(out);
		} catch (Exception ignored) {
		}
		TILES.put(key, Optional.ofNullable(tex));
		return tex;
	}

	/** The settings screen of a mod, or null when it has none (or Mod Menu is not installed). */
	static Screen config(String id, Screen parent) {
		try {
			Class<?> api = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi");
			Class<?> factory = Class.forName("com.terraformersmc.modmenu.api.ConfigScreenFactory");
			if (factories == null) {
				factories = new HashMap<>();
				for (EntrypointContainer<Object> e : FabricLoader.getInstance()
						.getEntrypointContainers("modmenu", Object.class)) {
					try {
						Object entry = e.getEntrypoint();
						factories.put(e.getProvider().getMetadata().getId(),
							api.getMethod("getModConfigScreenFactory").invoke(entry));
						Map<?, ?> more = (Map<?, ?>) api.getMethod("getProvidedConfigScreenFactories").invoke(entry);
						more.forEach((k, v) -> factories.putIfAbsent((String) k, v));
					} catch (Throwable ignored) {
						// one broken mod must not hide the others
					}
				}
			}
			Object f = factories.get(id);
			return f == null ? null : (Screen) factory.getMethod("create", Screen.class).invoke(f, parent);
		} catch (Throwable e) {
			return null;
		}
	}
}
