package dev.pane;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** What Mod Menu shows about a mod besides its settings: links and whether there is a newer version. */
final class PaneModExtras {
	record Link(String label, String url) {
	}

	/** url is null when the update is installed through Pane's own browser. */
	record Update(String message, String url) {
	}

	private static final Map<String, List<Link>> LINKS = new HashMap<>();
	/** From mods' own update checkers. */
	private static final Map<String, Update> OWN = new ConcurrentHashMap<>();
	private static volatile List<PaneStore.Update> files = List.of();
	private static boolean asked;

	private PaneModExtras() {
	}

	static void found(List<PaneStore.Update> updates) {
		files = List.copyOf(updates);
	}

	static Update update(String id) {
		askCheckers();
		Update own = OWN.get(id);
		if (own != null) {
			return own;
		}
		try {
			var jar = PaneRemover.jar(id);
			if (jar != null) {
				for (PaneStore.Update u : files) {
					if (u.old().getFileName().equals(jar.getFileName())) {
						return new Update("Update available", null);
					}
				}
			}
		} catch (Exception ignored) {
		}
		return null;
	}

	static List<Link> links(String id) {
		return LINKS.computeIfAbsent(id, PaneModExtras::read);
	}

	private static List<Link> read(String id) {
		List<Link> out = new ArrayList<>();
		try {
			ModMetadata m = FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata();
			add(out, "Issues", m.getContact().get("issues").orElse(null));
			add(out, "Source", m.getContact().get("sources").orElse(null));
			CustomValue menu = m.getCustomValue("modmenu");
			if (menu != null && menu.getType() == CustomValue.CvType.OBJECT) {
				CustomValue links = menu.getAsObject().get("links");
				if (links != null && links.getType() == CustomValue.CvType.OBJECT) {
					for (Map.Entry<String, CustomValue> e : links.getAsObject()) {
						if (e.getValue().getType() == CustomValue.CvType.STRING) {
							// the key is a translation key, such as "modmenu.discord"
							String key = e.getKey();
							String name = Text.translatable(key).getString();
							if (name.equals(key)) {
								name = key.substring(key.lastIndexOf('.') + 1);
								name = name.isEmpty() ? "Link" : Character.toUpperCase(name.charAt(0)) + name.substring(1);
							}
							add(out, name, e.getValue().getAsString());
						}
					}
				}
			}
		} catch (Exception ignored) {
		}
		return out;
	}

	private static void add(List<Link> out, String label, String url) {
		// only addresses that a browser opens and that are safe to parse
		String safe = url == null ? null : PaneMarkdown.address(url, "https://modrinth.com");
		if (safe != null && out.size() < 8) {
			out.add(new Link(label, safe));
		}
	}

	/** Asks every mod that brings its own update checker, once, away from the game thread. */
	private static void askCheckers() {
		if (asked) {
			return;
		}
		asked = true;
		try {
			Class<?> api = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi");
			Class<?> checkerType = Class.forName("com.terraformersmc.modmenu.api.UpdateChecker");
			Class<?> infoType = Class.forName("com.terraformersmc.modmenu.api.UpdateInfo");
			Map<String, Object> checkers = new HashMap<>();
			for (EntrypointContainer<Object> e : FabricLoader.getInstance()
					.getEntrypointContainers("modmenu", Object.class)) {
				try {
					Object entry = e.getEntrypoint();
					Object own = api.getMethod("getUpdateChecker").invoke(entry);
					if (own != null) {
						checkers.put(e.getProvider().getMetadata().getId(), own);
					}
					Map<?, ?> more = (Map<?, ?>) api.getMethod("getProvidedUpdateCheckers").invoke(entry);
					more.forEach((k, v) -> checkers.putIfAbsent((String) k, v));
				} catch (Throwable ignored) {
					// one broken mod must not hide the others
				}
			}
			checkers.forEach((id, checker) -> CompletableFuture.runAsync(() -> {
				try {
					Object info = checkerType.getMethod("checkForUpdates").invoke(checker);
					if (info == null || !(boolean) infoType.getMethod("isUpdateAvailable").invoke(info)) {
						return;
					}
					Object message = infoType.getMethod("getUpdateMessage").invoke(info);
					String link = (String) infoType.getMethod("getDownloadLink").invoke(info);
					OWN.put(id, new Update(message instanceof Text t ? t.getString() : "Update available",
						link == null ? null : PaneMarkdown.address(link, "https://modrinth.com")));
				} catch (Throwable ignored) {
					// no answer means no notice
				}
			}));
		} catch (Throwable ignored) {
		}
	}
}
