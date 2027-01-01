package dev.pane;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** Looks inside a mod jar before it goes into the mods folder: is it for this game, and is anything missing? */
final class PaneJars {
	/** id is null when it is no Fabric mod. A duplicate may never be added: two of one mod stops the game. */
	record Report(String id, String name, boolean duplicate, List<String> problems) {
	}

	private PaneJars() {
	}

	static Path modsDir() {
		return FabricLoader.getInstance().getGameDir().resolve("mods");
	}

	static String gameVersion() {
		return FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion()
			.getFriendlyString();
	}

	private static JsonObject meta(Path jar) {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry entry = zip.getEntry("fabric.mod.json");
			if (entry == null) {
				return null;
			}
			try (InputStream in = zip.getInputStream(entry)) {
				return parse(in.readAllBytes());
			}
		} catch (Exception e) {
			return null;
		}
	}

	private static JsonObject parse(byte[] json) {
		return JsonParser.parseReader(new InputStreamReader(new ByteArrayInputStream(json), StandardCharsets.UTF_8))
			.getAsJsonObject();
	}

	/** Adds the id, version and aliases of a mod, and of the jars packed inside it. */
	private static void provide(Map<String, String> have, JsonObject meta) {
		String version = meta.has("version") ? meta.get("version").getAsString() : "0";
		have.putIfAbsent(meta.get("id").getAsString(), version);
		if (meta.has("provides")) {
			meta.getAsJsonArray("provides").forEach(p -> have.putIfAbsent(p.getAsString(), version));
		}
	}

	private static void nested(Map<String, String> have, Path jar) {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			var entries = zip.entries();
			while (entries.hasMoreElements()) {
				ZipEntry entry = entries.nextElement();
				if (!entry.getName().startsWith("META-INF/jars/") || !entry.getName().endsWith(".jar")) {
					continue;
				}
				try (ZipInputStream in = new ZipInputStream(zip.getInputStream(entry))) {
					for (ZipEntry inner = in.getNextEntry(); inner != null; inner = in.getNextEntry()) {
						if (inner.getName().equals("fabric.mod.json")) {
							provide(have, parse(in.readAllBytes()));
							break;
						}
					}
				}
			}
		} catch (Exception ignored) {
		}
	}

	private static boolean fits(JsonElement wanted, String version) {
		List<String> options = new ArrayList<>();
		if (wanted.isJsonArray()) {
			JsonArray array = wanted.getAsJsonArray();
			array.forEach(e -> options.add(e.getAsString()));
		} else {
			options.add(wanted.getAsString());
		}
		for (String option : options) {
			try {
				if (VersionPredicate.parse(option).test(Version.parse(version))) {
					return true;
				}
			} catch (Exception e) {
				return true; // unreadable: do not raise a false alarm
			}
		}
		return false;
	}

	/** False for a loaded mod whose jar is gone from the disk. */
	static boolean stillThere(ModContainer mod) {
		while (mod.getContainingMod().isPresent()) {
			mod = mod.getContainingMod().get();
		}
		return mod.getOrigin().getKind() != net.fabricmc.loader.api.metadata.ModOrigin.Kind.PATH
			|| mod.getOrigin().getPaths().stream().anyMatch(Files::exists);
	}

	/** Only the mod's name: quick, unlike check(), which compares it with every other mod. */
	static String name(Path jar) {
		JsonObject meta = meta(jar);
		if (meta == null || !meta.has("id")) {
			return null;
		}
		return (meta.has("name") ? meta.get("name") : meta.get("id")).getAsString();
	}

	/** The picture packed inside a mod or pack, at most 64 pixels, or null. */
	static java.awt.image.BufferedImage icon(Path file, boolean mod) {
		try (ZipFile zip = new ZipFile(file.toFile())) {
			String path = "pack.png";
			if (mod) {
				JsonObject meta = meta(file);
				if (meta == null || !meta.has("icon")) {
					return null;
				}
				JsonElement icon = meta.get("icon");
				// either one path, or a path for each size
				path = icon.isJsonObject() ? icon.getAsJsonObject().entrySet().iterator().next().getValue().getAsString()
					: icon.getAsString();
			}
			ZipEntry entry = zip.getEntry(path.startsWith("./") ? path.substring(2) : path);
			if (entry == null) {
				return null;
			}
			try (InputStream in = zip.getInputStream(entry)) {
				return small(javax.imageio.ImageIO.read(in));
			}
		} catch (Exception e) {
			return null;
		}
	}

	static java.awt.image.BufferedImage small(java.awt.image.BufferedImage img) {
		if (img == null) {
			return null;
		}
		return img.getWidth() > 64 || img.getHeight() > 64 ? PaneImages.scale(img, 64, 64) : PaneImages.copy(img);
	}

	static Report check(Path jar) {
		JsonObject meta = meta(jar);
		if (meta == null || !meta.has("id")) {
			return new Report(null, jar.getFileName().toString(), false,
				List.of("This is not a Fabric mod (it may be for Forge)"));
		}
		String id = meta.get("id").getAsString();
		String name = meta.has("name") ? meta.get("name").getAsString() : id;
		Map<String, String> have = new HashMap<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			String version = mod.getMetadata().getVersion().getFriendlyString();
			have.put(mod.getMetadata().getId(), version);
			mod.getMetadata().getProvides().forEach(p -> have.putIfAbsent(p, version));
		}
		// a loaded mod whose jar you have taken away does not count
		boolean duplicate = FabricLoader.getInstance().getModContainer(id).filter(PaneJars::stillThere).isPresent();
		// mods that were added a moment ago count too
		try (DirectoryStream<Path> files = Files.newDirectoryStream(modsDir(), "*.jar")) {
			for (Path file : files) {
				JsonObject other = meta(file);
				if (other != null && other.has("id")) {
					duplicate |= other.get("id").getAsString().equals(id);
					provide(have, other);
					nested(have, file);
				}
			}
		} catch (IOException ignored) {
		}
		nested(have, jar);
		List<String> problems = new ArrayList<>();
		if (meta.has("environment") && meta.get("environment").getAsString().equals("server")) {
			problems.add("This mod is only for servers");
		}
		if (meta.has("depends")) {
			for (var need : meta.getAsJsonObject("depends").entrySet()) {
				String found = have.get(need.getKey());
				if (found == null) {
					problems.add("Missing: " + need.getKey());
				} else if (!fits(need.getValue(), found)) {
					problems.add("Wrong version of " + need.getKey() + " (you have " + found + ")");
				}
			}
		}
		if (meta.has("breaks")) {
			for (var bad : meta.getAsJsonObject("breaks").entrySet()) {
				String found = have.get(bad.getKey());
				if (found != null && fits(bad.getValue(), found)) {
					problems.add("Does not work together with " + bad.getKey());
				}
			}
		}
		return new Report(id, name, duplicate, problems);
	}
}
