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
