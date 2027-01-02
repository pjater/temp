package dev.pane;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Downloads from Modrinth (no key needed) and CurseForge (needs an API key); worlds only exist on CurseForge.
 * Everything here blocks, so call it from a background thread.
 */
public final class PaneStore {
	public enum Kind {
		MOD("mods", ".jar"), RESOURCEPACK("resource packs", ".zip"), DATAPACK("data packs", ".zip"), SHADER("shader packs", ".zip"),
		WORLD("worlds", ".zip");

		public final String label;
		final String ext;

		Kind(String label, String ext) {
			this.label = label;
			this.ext = ext;
		}
	}

	record Hit(String id, String title, String description, boolean curse, String icon, long downloads,
			String banner) {
	}

	record Page(List<Hit> hits, int total) {
	}

	record Download(String url, String file, String sha1) {
	}

	record Update(Path old, Download latest, String project, boolean curse, Update other) {
		/** The same file's update from the other site; only when both have one. */
		Update swapped() {
			return new Update(other.old, other.latest, other.project, other.curse,
				new Update(old, latest, project, curse, null));
		}
	}

	private static final String MODRINTH = "https://api.modrinth.com/v2";
	private static final String CURSE = "https://api.curseforge.com/v1";
	private static final long MAX_BYTES = 2L << 30;
	private static final Gson GSON = new Gson();
	private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(15)).build();

	private PaneStore() {
	}

	private static HttpRequest.Builder request(String url) {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
			.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofMinutes(5));
		if (url.startsWith(CURSE)) {
			b.header("x-api-key", curseKey());
		}
		return b;
	}

	private static JsonElement json(HttpRequest request) throws IOException, InterruptedException {
		HttpResponse<String> r = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) {
			throw new IOException(r.statusCode() == 403 ? "Refused: check your API key" : "Server said " + r.statusCode());
		}
		return JsonParser.parseString(r.body());
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	private static Path keyFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("pane-curseforge-key.txt");
	}

	/** A key you typed in wins; otherwise the one the build put into the jar, if any. */
	static String curseKey() {
		try {
			if (Files.exists(keyFile())) {
				return Files.readString(keyFile()).trim();
			}
			try (InputStream in = PaneStore.class.getResourceAsStream("/assets/pane/curseforge.key")) {
				return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
			}
		} catch (IOException e) {
			return "";
		}
	}

	static void curseKey(String key) {
		try {
			Files.writeString(keyFile(), key.trim());
		} catch (IOException ignored) {
		}
	}

	static Page search(Kind kind, String query, int offset, int source) throws IOException, InterruptedException {
		boolean curse = !curseKey().isEmpty() && (kind == Kind.WORLD || source != 1);
		if (kind == Kind.WORLD || source == 2) {
			return curse ? searchCurse(kind, query, offset) : new Page(new ArrayList<>(), 0);
		}
		Page first = searchModrinth(kind, query, offset);
		if (!curse) {
			return first;
		}
		Page second;
		try {
			second = searchCurse(kind, query, offset);
		} catch (IOException e) {
			return first; // one site being down should not hide the other
		}
		List<Hit> mine = first.hits();
		List<Hit> theirs = second.hits();
		// take turns, and show a project that is on both only once
		List<Hit> out = new ArrayList<>();
		Set<String> titles = new HashSet<>();
		for (int i = 0; i < Math.max(mine.size(), theirs.size()); i++) {
			for (List<Hit> list : List.of(mine, theirs)) {
				if (i < list.size() && titles.add(list.get(i).title().toLowerCase().replaceAll("[^a-z0-9]", "")
					+ "|" + list.get(i).title().length())) {
					out.add(list.get(i));
				}
			}
		}
		return new Page(out, Math.max(first.total(), second.total()));
	}

	/** CurseForge keeps data packs among the resource packs, in a category of their own. */
	private static final int DATA_PACK_CATEGORY = 5193;

	private static Page searchCurse(Kind kind, String query, int offset) throws IOException, InterruptedException {
		int type = switch (kind) {
			case MOD -> 6;
			case RESOURCEPACK, DATAPACK -> 12;
			case SHADER -> 6552;
			case WORLD -> 17;
		};
		String url = CURSE + "/mods/search?gameId=432&classId=" + type + "&sortField=2&sortOrder=desc&pageSize=20&index="
			+ offset + "&searchFilter=" + enc(query);
		if (kind == Kind.DATAPACK) {
			url += "&categoryId=" + DATA_PACK_CATEGORY;
		}
		if (kind == Kind.MOD) {
			url += "&modLoaderType=4";
		}
		// worlds are rarely marked for the newest version, so those are not filtered
		if (kind != Kind.WORLD) {
			url += "&gameVersion=" + PaneJars.gameVersion();
		}
		List<Hit> out = new ArrayList<>();
		JsonObject root = json(request(url).build()).getAsJsonObject();
		for (JsonElement e : root.getAsJsonArray("data")) {
			JsonObject o = e.getAsJsonObject();
			boolean data = false;
			for (JsonElement c : o.getAsJsonArray("categories")) {
				data |= c.getAsJsonObject().get("id").getAsInt() == DATA_PACK_CATEGORY;
			}
			if (kind != Kind.RESOURCEPACK || !data) {
				out.add(new Hit(o.get("id").getAsString(), o.get("name").getAsString(), o.get("summary").getAsString(),
					true, curseIcon(o), number(o, "downloadCount"), curseBanner(o)));
			}
		}
		// CurseForge refuses an index past 10000
		long total = root.has("pagination") ? number(root.getAsJsonObject("pagination"), "totalCount") : out.size();
		return new Page(out, (int) Math.min(total, 10000));
	}

	private static String curseIcon(JsonObject o) {
		return o.has("logo") && o.get("logo").isJsonObject() ? text(o.getAsJsonObject("logo"), "thumbnailUrl") : "";
	}

	/** The first gallery picture, or "" when the project has none. */
	private static String curseBanner(JsonObject o) {
		if (!o.has("screenshots") || o.getAsJsonArray("screenshots").isEmpty()) {
			return "";
		}
		return text(o.getAsJsonArray("screenshots").get(0).getAsJsonObject(), "thumbnailUrl");
	}

	private static String modrinthBanner(JsonObject o) {
		if (o.has("gallery") && o.get("gallery").isJsonArray() && !o.getAsJsonArray("gallery").isEmpty()) {
			return o.getAsJsonArray("gallery").get(0).getAsString();
		}
		return text(o, "featured_gallery");
	}

	private static String text(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
	}

	private static long number(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsLong() : 0L;
	}

	private static Page searchModrinth(Kind kind, String query, int offset)
			throws IOException, InterruptedException {
		String type = switch (kind) {
			case MOD -> "[\"project_type:mod\"],[\"categories:fabric\"]";
			case RESOURCEPACK -> "[\"project_type:resourcepack\"]";
			case SHADER -> "[\"project_type:shader\"],[\"categories:iris\"]";
			default -> "[\"categories:datapack\"]";
		};
		String facets = "[" + type + ",[\"versions:" + PaneJars.gameVersion() + "\"]]";
		String url = MODRINTH + "/search?limit=20&offset=" + offset + "&query=" + enc(query) + "&facets=" + enc(facets);
		List<Hit> out = new ArrayList<>();
		JsonObject root = json(request(url).build()).getAsJsonObject();
		for (JsonElement e : root.getAsJsonArray("hits")) {
			JsonObject o = e.getAsJsonObject();
			out.add(new Hit(o.get("project_id").getAsString(), o.get("title").getAsString(),
				o.get("description").getAsString(), false, text(o, "icon_url"), number(o, "downloads"), modrinthBanner(o)));
		}
		return new Page(out, (int) number(root, "total_hits"));
	}

	private static String loader(Kind kind) {
		return switch (kind) {
			case MOD -> "fabric";
			case DATAPACK -> "datapack";
			case SHADER -> "iris";
			default -> "minecraft";
		};
	}

	private static Download primary(JsonObject version) {
		JsonArray files = version.getAsJsonArray("files");
		JsonObject file = files.get(0).getAsJsonObject();
		for (JsonElement e : files) {
			if (e.getAsJsonObject().get("primary").getAsBoolean()) {
				file = e.getAsJsonObject();
			}
		}
		return new Download(file.get("url").getAsString(), file.get("filename").getAsString(),
			file.getAsJsonObject("hashes").get("sha1").getAsString());
	}

	/** The newest version of a project for this game, or null. */
	private static JsonObject newest(Kind kind, String project) throws IOException, InterruptedException {
		String url = MODRINTH + "/project/" + enc(project) + "/version?loaders=" + enc("[\"" + loader(kind) + "\"]")
			+ "&game_versions=" + enc("[\"" + PaneJars.gameVersion() + "\"]");
		JsonArray versions = json(request(url).build()).getAsJsonArray();
		return versions.isEmpty() ? null : versions.get(0).getAsJsonObject();
	}

	/** The newest CurseForge file of a project for this game, or null. */
	private static JsonObject newestCurse(Kind kind, long project) throws IOException, InterruptedException {
		String url = CURSE + "/mods/" + project + "/files?pageSize=1&gameVersion=" + PaneJars.gameVersion()
			+ (kind == Kind.MOD ? "&modLoaderType=4" : "");
		JsonArray files = json(request(url).build()).getAsJsonObject().getAsJsonArray("data");
		return files.isEmpty() ? null : files.get(0).getAsJsonObject();
	}

	/** Null when the maker does not allow downloading outside the website. */
	private static Download download(JsonObject file) {
		if (!file.has("downloadUrl") || file.get("downloadUrl").isJsonNull()) {
			return null;
		}
		String sha1 = null;
		for (JsonElement e : file.getAsJsonArray("hashes")) {
			if (e.getAsJsonObject().get("algo").getAsInt() == 1) {
				sha1 = e.getAsJsonObject().get("value").getAsString();
			}
		}
		return new Download(file.get("downloadUrl").getAsString(), file.get("fileName").getAsString(), sha1);
	}

	private static final String WEBSITE_ONLY = "The maker only allows downloading on the CurseForge website";

	static String install(Kind kind, Hit hit, Path folder) throws Exception {
		if (kind == Kind.WORLD) {
			return installWorld(hit, folder);
		}
		if (kind == Kind.MOD) {
			List<String> notes = new ArrayList<>();
			if (hit.curse()) {
				installCurseMod(Long.parseLong(hit.id()), new HashSet<>(), notes);
			} else {
				installMod(hit.id(), new HashSet<>(), notes);
			}
			if (notes.isEmpty()) {
				return hit.title() + " is already installed";
			}
			if (notes.stream().noneMatch(n -> n.startsWith("Added "))) {
				throw new IOException(String.join(", ", notes));
			}
			return String.join(", ", notes) + ". Restart to load";
		}
		Download d;
		if (hit.curse()) {
			JsonObject file = newestCurse(kind, Long.parseLong(hit.id()));
			if (file == null) {
				throw new IOException("No version for " + PaneJars.gameVersion());
			}
			d = download(file);
			if (d == null) {
				throw new IOException(WEBSITE_ONLY);
			}
		} else {
			JsonObject version = newest(kind, hit.id());
			if (version == null) {
				throw new IOException("No version for " + PaneJars.gameVersion());
			}
			d = primary(version);
		}
		Path target = folder.resolve(safe(d.file(), kind));
		if (Files.exists(target)) {
			return "You already have " + d.file();
		}
		fetch(d, target);
		return "Added " + hit.title();
	}

	private static void installMod(String project, Set<String> seen, List<String> notes) throws Exception {
		if (!seen.add(project) || seen.size() > 20) {
			return;
		}
		JsonObject version = newest(Kind.MOD, project);
		if (version == null) {
			notes.add("A required mod has no version for " + PaneJars.gameVersion());
			return;
		}
		for (JsonElement e : version.getAsJsonArray("dependencies")) {
			JsonObject dep = e.getAsJsonObject();
			if (dep.get("dependency_type").getAsString().equals("required") && !dep.get("project_id").isJsonNull()) {
				installMod(dep.get("project_id").getAsString(), seen, notes);
			}
		}
		placeMod(primary(version), notes);
	}

	private static void installCurseMod(long project, Set<Long> seen, List<String> notes) throws Exception {
		if (!seen.add(project) || seen.size() > 20) {
			return;
		}
		JsonObject file = newestCurse(Kind.MOD, project);
		if (file == null) {
			notes.add("A required mod has no version for " + PaneJars.gameVersion());
			return;
		}
		for (JsonElement e : file.getAsJsonArray("dependencies")) {
			JsonObject dep = e.getAsJsonObject();
			// 3 = required
			if (dep.get("relationType").getAsInt() == 3) {
				installCurseMod(dep.get("modId").getAsLong(), seen, notes);
			}
		}
		Download d = download(file);
		if (d == null) {
			notes.add(file.get("fileName").getAsString() + ": " + WEBSITE_ONLY);
			return;
		}
		placeMod(d, notes);
	}

	private static void placeMod(Download d, List<String> notes) throws Exception {
		Path target = PaneJars.modsDir().resolve(safe(d.file(), Kind.MOD));
		if (Files.exists(target)) {
			return;
		}
		// checked under another name first, so a wrong jar never lands in the mods folder
		Path temp = target.resolveSibling(target.getFileName() + ".check");
		fetch(d, temp);
		PaneJars.Report report = PaneJars.check(temp);
		if (report.duplicate() || report.id() == null) {
			Files.delete(temp);
			return;
		}
		Files.move(temp, target);
		notes.add("Added " + report.name() + (report.problems().isEmpty() ? "" : " (" + report.problems().get(0) + ")"));
	}

	private static String lastWorld;

	/** The save folder of the world installed last; only once. Same thread as install. */
	static String takeWorld() {
		String name = lastWorld;
		lastWorld = null;
		return name;
	}

	private static String installWorld(Hit hit, Path saves) throws Exception {
		String base = CURSE + "/mods/" + Long.parseLong(hit.id()) + "/files?pageSize=10";
		JsonArray files = json(request(base + "&gameVersion=" + PaneJars.gameVersion()).build()).getAsJsonObject()
			.getAsJsonArray("data");
		boolean exact = !files.isEmpty();
		if (!exact) {
			files = json(request(base).build()).getAsJsonObject().getAsJsonArray("data");
		}
		if (files.isEmpty()) {
			throw new IOException("This world has no download");
		}
		return installWorld(hit, saves, files.get(0).getAsJsonObject(), exact);
	}

	private static String installWorld(Hit hit, Path saves, JsonObject file, boolean exact) throws Exception {
		if (!file.has("downloadUrl") || file.get("downloadUrl").isJsonNull()) {
			throw new IOException(WEBSITE_ONLY);
		}
		String sha1 = null;
		for (JsonElement e : file.getAsJsonArray("hashes")) {
			if (e.getAsJsonObject().get("algo").getAsInt() == 1) {
				sha1 = e.getAsJsonObject().get("value").getAsString();
			}
		}
		Path zip = Files.createTempFile("pane-world", ".zip");
		try {
			fetch(new Download(file.get("downloadUrl").getAsString(), "world.zip", sha1), zip);
			unpack(zip, saves, hit.title());
		} finally {
			Files.deleteIfExists(zip);
		}
		return "Added " + hit.title() + (exact ? "" : " (made for another Minecraft version)");
	}

	private static void unpack(Path zip, Path saves, String title) throws IOException {
		try (ZipFile in = new ZipFile(zip.toFile())) {
			String root = null;
			for (ZipEntry e : java.util.Collections.list(in.entries())) {
				String name = e.getName();
				if ((name.equals("level.dat") || name.endsWith("/level.dat"))
					&& (root == null || name.length() - 9 < root.length())) {
					root = name.substring(0, name.length() - 9);
				}
			}
			if (root == null) {
				throw new IOException("There is no world in this download");
			}
			String clean = title.replaceAll("[^A-Za-z0-9 _-]", "").trim();
			clean = clean.isEmpty() ? "World" : clean.substring(0, Math.min(40, clean.length())).trim();
			Path world = saves.resolve(clean).normalize();
			for (int i = 2; Files.exists(world); i++) {
				world = saves.resolve(clean + " " + i).normalize();
			}
			long total = 0;
			for (ZipEntry e : java.util.Collections.list(in.entries())) {
				if (e.isDirectory() || !e.getName().startsWith(root)) {
					continue;
				}
				Path out = world.resolve(e.getName().substring(root.length())).normalize();
				if (!out.startsWith(world)) {
					throw new IOException("Unsafe file in this download");
				}
				Files.createDirectories(out.getParent());
				try (InputStream data = in.getInputStream(e)) {
					total += Files.copy(data, out);
				}
				if (total > MAX_BYTES) {
					throw new IOException("This world is too large");
				}
			}
			lastWorld = world.getFileName().toString();
		}
	}

	private static String safe(String file, Kind kind) throws IOException {
		if (file.contains("/") || file.contains("\\") || file.startsWith(".") || !file.toLowerCase().endsWith(kind.ext)) {
			throw new IOException("Unexpected file name");
		}
		return file;
	}

	static String sha1(Path file) throws Exception {
		MessageDigest digest = MessageDigest.getInstance("SHA-1");
		byte[] buffer = new byte[65536];
		try (InputStream in = Files.newInputStream(file)) {
			for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
				digest.update(buffer, 0, n);
			}
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	/** Downloads to a part file, checks it, and only then gives it its real name. */
	private static void fetch(Download d, Path target) throws Exception {
		if (!d.url().startsWith("https://")) {
			throw new IOException("Unsafe download address");
		}
		Files.createDirectories(target.getParent());
		Path part = target.resolveSibling(target.getFileName() + ".part");
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(d.url().replace(" ", "%20")))
				.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofMinutes(10)).build();
			if (HTTP.send(request, HttpResponse.BodyHandlers.ofFile(part)).statusCode() != 200) {
				throw new IOException("Download failed");
			}
			if (d.sha1() != null && !sha1(part).equalsIgnoreCase(d.sha1())) {
				throw new IOException("Download was damaged");
			}
			Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(part);
		}
	}

	/** Projects by id ("m" Modrinth, "c" CurseForge) and the plain names of what is there. */
	record Have(Set<String> ids, Set<String> names) {
		static final Have NOTHING = new Have(Set.of(), Set.of());

		boolean has(Hit hit) {
			String name = plain(hit.title());
			return ids.contains((hit.curse() ? "c" : "m") + hit.id()) || !name.isEmpty() && names.contains(name);
		}
	}

	/** "Sodium (Fabric)" and "sodium" are the same thing. */
	private static String plain(String name) {
		return name.replaceAll("\\([^)]*\\)|\\[[^\\]]*]", "").toLowerCase(java.util.Locale.ROOT)
			.replaceAll("[^\\p{L}\\p{N}]", "");
	}

	/** The quick part, without the internet: names of mods, files and world folders. */
	static Have haveByName(Kind kind, Path folder) {
		Set<String> names = new HashSet<>();
		if (kind == Kind.MOD) {
			for (var mod : FabricLoader.getInstance().getAllMods()) {
				if (PaneJars.stillThere(mod)) {
					names.add(plain(mod.getMetadata().getName()));
				}
			}
		}
		for (Path file : entries(folder)) {
			String name = file.getFileName().toString();
			if (kind == Kind.MOD) {
				if (name.endsWith(kind.ext) || name.endsWith(kind.ext + ".disabled")) {
					// mods that were added a moment ago are not loaded yet
					String mod = PaneJars.name(file);
					if (mod != null) {
						names.add(plain(mod));
					}
				}
			} else if (kind == Kind.WORLD) {
				names.add(plain(name));
			} else if (name.endsWith(kind.ext) || Files.isDirectory(file)) {
				names.add(plain(name.endsWith(kind.ext) ? name.substring(0, name.length() - kind.ext.length()) : name));
			}
		}
		names.remove("");
		return new Have(Set.of(), names);
	}

	/** Also asks both sites which projects your files belong to, so renamed files are known too. */
	static Have have(Kind kind, Path folder, Have byName) {
		if (kind == Kind.WORLD) {
			return byName;
		}
		Set<String> ids = new HashSet<>();
		List<Path> files = entries(folder).stream()
			.filter(f -> Files.isRegularFile(f) && (f.getFileName().toString().endsWith(kind.ext)
				|| kind == Kind.MOD && f.getFileName().toString().endsWith(kind.ext + ".disabled"))).toList();
		if (files.isEmpty()) {
			return byName;
		}
		PaneInstalled.Memory memory = PaneInstalled.memory();
		try {
			// only files that were never looked up go to the site
			Map<String, String> asked = new LinkedHashMap<>();
			for (Path file : files) {
				if (!memory.modrinth.containsKey(PaneInstalled.key(file))) {
					asked.put(sha1(file), PaneInstalled.key(file));
				}
			}
			if (!asked.isEmpty()) {
				String body = GSON.toJson(Map.of("hashes", List.copyOf(asked.keySet()), "algorithm", "sha1"));
				JsonObject found = json(request(MODRINTH + "/version_files").header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body)).build()).getAsJsonObject();
				asked.forEach((hash, key) -> memory.modrinth.put(key,
					found.has(hash) ? text(found.getAsJsonObject(hash), "project_id") : ""));
			}
		} catch (Exception e) {
		}
		if (!curseKey().isEmpty()) {
			try {
				Map<Long, String> asked = new LinkedHashMap<>();
				for (Path file : files) {
					if (!memory.curse.containsKey(PaneInstalled.key(file))) {
						asked.put(fingerprint(Files.readAllBytes(file)), PaneInstalled.key(file));
					}
				}
				if (!asked.isEmpty()) {
					String body = GSON.toJson(Map.of("fingerprints", List.copyOf(asked.keySet())));
					JsonObject data = json(request(CURSE + "/fingerprints/432").header("Content-Type", "application/json")
						.POST(HttpRequest.BodyPublishers.ofString(body)).build()).getAsJsonObject().getAsJsonObject("data");
					Map<Long, String> found = new java.util.HashMap<>();
					for (JsonElement e : data.getAsJsonArray("exactMatches")) {
						JsonObject file = e.getAsJsonObject().getAsJsonObject("file");
						found.put(file.get("fileFingerprint").getAsLong(), file.get("modId").getAsString());
					}
					asked.forEach((print, key) -> memory.curse.put(key, found.getOrDefault(print, "")));
				}
			} catch (Exception e) {
			}
		}
		for (Path file : files) {
			String key = PaneInstalled.key(file);
			String m = memory.modrinth.getOrDefault(key, "");
			String cf = memory.curse.getOrDefault(key, "");
			if (!m.isEmpty()) {
				ids.add("m" + m);
			}
			if (!cf.isEmpty()) {
				ids.add("c" + cf);
			}
		}
		PaneInstalled.save();
		return new Have(ids, byName.names());
	}

	private static List<Path> entries(Path folder) {
		List<Path> out = new ArrayList<>();
		if (Files.isDirectory(folder)) {
			try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
				files.forEach(out::add);
			} catch (IOException ignored) {
			}
		}
		return out;
	}

	static List<Update> updates(Kind kind, Path folder) throws Exception {
		Map<String, Path> mine = new LinkedHashMap<>();
		if (kind != Kind.WORLD && Files.isDirectory(folder)) {
			try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + kind.ext)) {
				for (Path file : files) {
					if (Files.isRegularFile(file)) {
						mine.put(sha1(file), file);
					}
				}
			}
		}
		List<Update> out = new ArrayList<>();
		if (mine.isEmpty()) {
			return out;
		}
		// Modrinth first; what it does not know is looked up on CurseForge
		Set<Path> known = new HashSet<>();
		try {
			String body = GSON.toJson(Map.of("hashes", mine.keySet(), "algorithm", "sha1", "loaders",
				List.of(loader(kind)), "game_versions", List.of(PaneJars.gameVersion())));
			JsonObject found = json(request(MODRINTH + "/version_files/update").header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build()).getAsJsonObject();
			for (var e : found.entrySet()) {
				Path old = mine.get(e.getKey());
				if (old == null) {
					continue;
				}
				known.add(old);
				Download latest = primary(e.getValue().getAsJsonObject());
				if (!latest.sha1().equalsIgnoreCase(e.getKey())) {
					out.add(new Update(old, latest,
						text(e.getValue().getAsJsonObject(), "project_id"), false, null));
				}
			}
		} catch (IOException e) {
			if (curseKey().isEmpty()) {
				throw e;
			}
		}
		if (!curseKey().isEmpty()) {
			// every file is asked at CurseForge too, so you can choose where an update comes from
			List<Update> theirs = new ArrayList<>();
			try {
				curseUpdates(kind, new ArrayList<>(mine.values()), theirs);
			} catch (IOException e) {
				if (out.isEmpty() && known.isEmpty()) {
					throw e;
				}
			}
			for (Update curse : theirs) {
				int at = -1;
				for (int i = 0; i < out.size(); i++) {
					if (out.get(i).old().equals(curse.old())) {
						at = i;
					}
				}
				if (at < 0) {
					out.add(curse);
					continue;
				}
				Update first = out.get(at);
				Update both = new Update(first.old(), first.latest(), first.project(), false, curse);
				boolean wantsCurse = PaneConfig.get().updateFromCurse.contains(first.project());
				out.set(at, wantsCurse ? both.swapped() : both);
			}
		}
		return out;
	}

	static Map<String, Hit> projects(List<Update> found) {
		Map<String, Hit> out = new java.util.HashMap<>();
		List<Update> updates = new ArrayList<>(found);
		found.stream().filter(u -> u.other() != null).forEach(u -> updates.add(u.other()));
		List<String> mine = updates.stream().filter(u -> !u.curse()).map(Update::project).toList();
		List<Long> theirs = updates.stream().filter(Update::curse).map(u -> Long.parseLong(u.project())).toList();
		try {
			if (!mine.isEmpty()) {
				for (JsonElement e : json(request(MODRINTH + "/projects?ids=" + enc(GSON.toJson(mine))).build())
						.getAsJsonArray()) {
					JsonObject o = e.getAsJsonObject();
					out.put(text(o, "id"), new Hit(text(o, "id"), text(o, "title"), text(o, "description"), false,
						text(o, "icon_url"), number(o, "downloads"), ""));
				}
			}
			if (!theirs.isEmpty()) {
				String body = GSON.toJson(Map.of("modIds", theirs));
				for (JsonElement e : json(request(CURSE + "/mods").header("Content-Type", "application/json")
						.POST(HttpRequest.BodyPublishers.ofString(body)).build()).getAsJsonObject().getAsJsonArray("data")) {
					JsonObject o = e.getAsJsonObject();
					out.put(text(o, "id"), new Hit(text(o, "id"), text(o, "name"), text(o, "summary"), true,
						curseIcon(o), number(o, "downloadCount"), ""));
				}
			}
		} catch (IOException e) {
			// the file names are still shown
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return out;
	}

	/** CurseForge knows your files by a fingerprint of their contents. */
	private static void curseUpdates(Kind kind, List<Path> files, List<Update> out) throws Exception {
		Map<Long, Path> prints = new LinkedHashMap<>();
		for (Path file : files) {
			prints.put(fingerprint(Files.readAllBytes(file)), file);
		}
		if (prints.isEmpty()) {
			return;
		}
		String body = GSON.toJson(Map.of("fingerprints", prints.keySet()));
		JsonObject data = json(request(CURSE + "/fingerprints/432").header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(body)).build()).getAsJsonObject().getAsJsonObject("data");
		for (JsonElement e : data.getAsJsonArray("exactMatches")) {
			JsonObject have = e.getAsJsonObject().getAsJsonObject("file");
			Path old = prints.remove(have.get("fileFingerprint").getAsLong());
			if (old == null) {
				continue;
			}
			JsonObject latest = newestCurse(kind, have.get("modId").getAsLong());
			// only a file that is really newer, never a step back
			if (latest == null || latest.get("fileDate").getAsString().compareTo(have.get("fileDate").getAsString()) <= 0) {
				continue;
			}
			Download d = download(latest);
			if (d != null) {
				out.add(new Update(old, d, have.get("modId").getAsString(), true, null));
			}
		}
	}

	/** MurmurHash2 (seed 1) over the bytes without tabs, line ends and spaces, as CurseForge does it. */
	static long fingerprint(byte[] file) {
		byte[] data = new byte[file.length];
		int n = 0;
		for (byte b : file) {
			if (b != 9 && b != 10 && b != 13 && b != 32) {
				data[n++] = b;
			}
		}
		int m = 0x5bd1e995;
		int h = 1 ^ n;
		int i = 0;
		for (; i + 4 <= n; i += 4) {
			int k = data[i] & 255 | (data[i + 1] & 255) << 8 | (data[i + 2] & 255) << 16 | (data[i + 3] & 255) << 24;
			k *= m;
			k ^= k >>> 24;
			k *= m;
			h = h * m ^ k;
		}
		if (n - i == 3) {
			h ^= (data[i + 2] & 255) << 16;
		}
		if (n - i >= 2) {
			h ^= (data[i + 1] & 255) << 8;
		}
		if (n - i >= 1) {
			h ^= data[i] & 255;
			h *= m;
		}
		h ^= h >>> 13;
		h *= m;
		h ^= h >>> 15;
		return h & 0xFFFFFFFFL;
	}

	/**
	 * Packs are swapped at once and the old file is deleted. A mod jar is in use while the game runs, so its
	 * new version waits in pane-updates and changes places with the old one when the game closes.
	 */
	static String update(Kind kind, Update u) throws Exception {
		String name = safe(u.latest().file(), kind);
		Path target = u.old().resolveSibling(name);
		Path staged = u.old().resolveSibling("pane-updates").resolve(name);
		fetch(u.latest(), staged);
		if (kind == Kind.MOD) {
			if (!PaneRemover.replaceOnClose(u.old(), staged, target)) {
				throw new IOException("Could not plan this update");
			}
			return "Ready: restart to finish. The old version is then deleted";
		}
		if (kind == Kind.RESOURCEPACK) {
			MinecraftClient mc = MinecraftClient.getInstance();
			return CompletableFuture.supplyAsync(() -> PanePackSwap.swap(u.old(), staged, target), mc)
				.thenCompose(f -> f).get(3, TimeUnit.MINUTES);
		}
		// Iris keeps a shader pack's settings in a text file with the same name
		Path settings = u.old().resolveSibling(u.old().getFileName() + ".txt");
		Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
		if (kind == Kind.SHADER && !target.equals(u.old()) && Files.exists(settings)) {
			Files.move(settings, u.old().resolveSibling(name + ".txt"), StandardCopyOption.REPLACE_EXISTING);
		}
		if (!target.equals(u.old())) {
			PanePackSwap.delete(u.old());
		}
		return kind == Kind.SHADER ? "Updated. Pick it again in the shader list" : "Updated, the old version is gone";
	}

	/** One version of a project for this game. file is null when it can only be downloaded on the website. */
	record Version(String name, String channel, String date, long downloads, Download file, JsonObject raw) {
	}

	/** A version picked on the project page. */
	record Pick(Hit hit, Version version) {
	}

	/** What installing a picked version did; old is the file name it replaces, or null. */
	record Placed(String message, String old, String file) {
	}

	static List<Version> versions(Kind kind, Hit hit) throws IOException, InterruptedException {
		List<Version> out = new ArrayList<>();
		if (hit.curse()) {
			String base = CURSE + "/mods/" + Long.parseLong(hit.id()) + "/files?pageSize=50"
				+ (kind == Kind.MOD ? "&modLoaderType=4" : "");
			JsonArray files = json(request(base + "&gameVersion=" + PaneJars.gameVersion()).build()).getAsJsonObject()
				.getAsJsonArray("data");
			// worlds are rarely marked for the newest version
			if (files.isEmpty() && kind == Kind.WORLD) {
				files = json(request(base).build()).getAsJsonObject().getAsJsonArray("data");
			}
			for (JsonElement e : files) {
				JsonObject o = e.getAsJsonObject();
				long type = number(o, "releaseType");
				out.add(new Version(text(o, "displayName"), type == 3 ? "Alpha" : type == 2 ? "Beta" : "Release",
					day(text(o, "fileDate")), number(o, "downloadCount"), download(o), o));
			}
		} else {
			String url = MODRINTH + "/project/" + enc(hit.id()) + "/version?loaders="
				+ enc("[\"" + loader(kind) + "\"]") + "&game_versions=" + enc("[\"" + PaneJars.gameVersion() + "\"]");
			for (JsonElement e : json(request(url).build()).getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				String type = text(o, "version_type");
				out.add(new Version(text(o, "version_number"), type.isEmpty() ? "Release"
					: Character.toUpperCase(type.charAt(0)) + type.substring(1), day(text(o, "date_published")),
					number(o, "downloads"), primary(o), o));
			}
		}
		// newest first
		out.sort(java.util.Comparator.comparing(Version::date).reversed());
		return out;
	}

	private static String day(String time) {
		return time.length() > 10 ? time.substring(0, 10) : time;
	}

	/** The file in your folder that belongs to this project, or null. Asks the sites, so not on the render thread. */
	static Path installedFile(Kind kind, Path folder, Hit hit) {
		if (kind == Kind.WORLD) {
			return null;
		}
		have(kind, folder, haveByName(kind, folder));
		Map<String, String> known = hit.curse() ? PaneInstalled.memory().curse : PaneInstalled.memory().modrinth;
		for (Path file : entries(folder)) {
			if (Files.isRegularFile(file) && file.getFileName().toString().endsWith(kind.ext)
					&& hit.id().equals(known.get(PaneInstalled.key(file)))) {
				return file;
			}
		}
		return null;
	}

	/** Installs exactly this version; another version you have is replaced, like with an update. */
	static Placed install(Kind kind, Pick pick, Path folder) throws Exception {
		Hit hit = pick.hit();
		Version version = pick.version();
		Download d = version.file();
		if (d == null) {
			throw new IOException(WEBSITE_ONLY);
		}
		if (kind == Kind.WORLD) {
			return new Placed(installWorld(hit, folder, version.raw(), !version.raw().has("gameVersions")
				|| version.raw().getAsJsonArray("gameVersions").contains(new com.google.gson.JsonPrimitive(PaneJars.gameVersion()))), null, d.file());
		}
		List<String> notes = new ArrayList<>();
		if (kind == Kind.MOD) {
			if (hit.curse()) {
				Set<Long> seen = new HashSet<>(Set.of(Long.parseLong(hit.id())));
				for (JsonElement e : version.raw().getAsJsonArray("dependencies")) {
					JsonObject dep = e.getAsJsonObject();
					if (dep.get("relationType").getAsInt() == 3) {
						installCurseMod(dep.get("modId").getAsLong(), seen, notes);
					}
				}
			} else {
				Set<String> seen = new HashSet<>(Set.of(hit.id()));
				for (JsonElement e : version.raw().getAsJsonArray("dependencies")) {
					JsonObject dep = e.getAsJsonObject();
					if (dep.get("dependency_type").getAsString().equals("required") && !dep.get("project_id").isJsonNull()) {
						installMod(dep.get("project_id").getAsString(), seen, notes);
					}
				}
			}
		}
		Path old = installedFile(kind, folder, hit);
		if (old != null) {
			String message = update(kind, new Update(old, d, hit.id(), hit.curse(), null));
			return new Placed(message, old.getFileName().toString(), d.file());
		}
		if (kind == Kind.MOD) {
			int before = notes.size();
			placeMod(d, notes);
			if (notes.size() == before) {
				throw new IOException("You already have this mod in another file");
			}
			return new Placed(String.join(", ", notes) + ". Restart to load", null, d.file());
		}
		Path target = folder.resolve(safe(d.file(), kind));
		if (Files.exists(target)) {
			return new Placed("You already have " + d.file(), null, d.file());
		}
		fetch(d, target);
		return new Placed("Added " + hit.title() + " " + version.name(), null, d.file());
	}

	record Picture(String url, String title) {
	}

	record Project(String body, List<Picture> gallery, List<String> tags, String website) {
	}

	private static final Map<String, String> FIRST_PICTURE = new java.util.concurrent.ConcurrentHashMap<>();
	private static final java.util.concurrent.ExecutorService LOOKUP =
		java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
			Thread t = new Thread(r, "pane-description");
			t.setDaemon(true);
			return t;
		});
	/**
	 * For a project without gallery: the first real picture of its description. "" while it is being looked up
	 * or when there is none.
	 */
	static String descriptionPicture(Hit hit) {
		String key = hit.curse() + hit.id();
		String found = FIRST_PICTURE.get(key);
		if (found != null) {
			return found;
		}
		FIRST_PICTURE.put(key, "");
		LOOKUP.execute(() -> {
			try {
				// the first picture of the description that is not a link
				for (PaneMarkdown.Block block : PaneMarkdown.parse(project(hit).body(), hit.curse())) {
					if (block.kind() != 4 || block.link() != null) {
						continue;
					}
					String url = block.text();
					String low = url.toLowerCase(java.util.Locale.ROOT);
					// badges and buttons are not pictures of the project
					if (url.startsWith("https://") && java.util.stream.Stream.of("ko-fi", "kofi", "patreon",
							"discord.com/api", "paypal", "bisecthosting", "button").noneMatch(low::contains)) {
						FIRST_PICTURE.put(key, url);
						break;
					}
				}
			} catch (Exception ignored) {
				// the icon stands in for it
			}
		});
		return "";
	}

	static Project project(Hit hit) throws IOException, InterruptedException {
		List<Picture> gallery = new ArrayList<>();
		List<String> tags = new ArrayList<>();
		if (hit.curse()) {
			String base = CURSE + "/mods/" + Long.parseLong(hit.id());
			JsonObject o = json(request(base).build()).getAsJsonObject().getAsJsonObject("data");
			if (o.has("screenshots")) {
				for (JsonElement e : o.getAsJsonArray("screenshots")) {
					gallery.add(new Picture(text(e.getAsJsonObject(), "url"), text(e.getAsJsonObject(), "title")));
				}
			}
			for (JsonElement e : o.getAsJsonArray("categories")) {
				tags.add(text(e.getAsJsonObject(), "name"));
			}
			String body = text(json(request(base + "/description").build()).getAsJsonObject(), "data");
			String site = o.has("links") && o.get("links").isJsonObject()
				? text(o.getAsJsonObject("links"), "websiteUrl") : "";
			return new Project(body, gallery, tags, site);
		}
		JsonObject o = json(request(MODRINTH + "/project/" + enc(hit.id())).build()).getAsJsonObject();
		if (o.has("gallery")) {
			for (JsonElement e : o.getAsJsonArray("gallery")) {
				gallery.add(new Picture(text(e.getAsJsonObject(), "url"), text(e.getAsJsonObject(), "title")));
			}
		}
		for (JsonElement e : o.getAsJsonArray("categories")) {
			tags.add(e.getAsString());
		}
		return new Project(text(o, "body"), gallery, tags, "https://modrinth.com/project/" + hit.id());
	}
}
