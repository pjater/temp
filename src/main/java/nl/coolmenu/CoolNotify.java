package nl.coolmenu;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The list behind the bell: news, new screenshots and what happened to your skins. */
final class CoolNotify {
	static final class Note {
		String key = "";
		String title = "";
		String text = "";
		long time;
		boolean read;
		/** The main menu tab a click goes to. */
		int tab;
	}

	private static final class Data {
		List<Note> notes = new ArrayList<>();
		/** Screenshot names already seen; null until the first look. */
		Set<String> shots;
		String news = "";
	}

	private static final Gson GSON = new Gson();
	private static Data data;

	private CoolNotify() {
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("coolmenu").resolve("notifications.json");
	}

	private static Data data() {
		if (data == null) {
			try {
				if (Files.isRegularFile(path())) {
					data = GSON.fromJson(Files.readString(path()), Data.class);
				}
			} catch (Exception ignored) {
			}
			if (data == null || data.notes == null) {
				data = new Data();
			}
		}
		return data;
	}

	private static void save() {
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(data()));
		} catch (Exception ignored) {
		}
	}

	/** Newest first. */
	static List<Note> list() {
		return data().notes;
	}

	static int unread() {
		int n = 0;
		for (Note note : data().notes) {
			if (!note.read) {
				n++;
			}
		}
		return n;
	}

	static void add(String key, String title, String text, int tab) {
		Note note = new Note();
		note.key = key;
		note.title = title;
		note.text = text;
		note.tab = tab;
		note.time = System.currentTimeMillis();
		List<Note> notes = data().notes;
		notes.removeIf(n -> n.key.equals(key));
		notes.add(0, note);
		while (notes.size() > 30) {
			notes.remove(notes.size() - 1);
		}
		save();
	}

	static void markRead() {
		boolean changed = false;
		for (Note note : data().notes) {
			changed |= !note.read;
			note.read = true;
		}
		if (changed) {
			save();
		}
	}

	static void clear() {
		data().notes.clear();
		save();
	}

	/** Adds a note for a new version and for screenshots that were not there last time. */
	static void check(List<File> shots, int shotsTab, int newsTab) {
		Data d = data();
		CoolNews.Item latest = CoolNews.ITEMS.get(0);
		if (!latest.version().equals(d.news)) {
			// notes about versions from before 1.0 no longer mean anything
			d.notes.removeIf(note -> note.title.startsWith("New in "));
			d.news = latest.version();
			add("news:" + latest.version(), "New in Pane " + latest.version(), latest.title(), newsTab);
		}
		Set<String> now = new HashSet<>();
		for (File f : shots) {
			now.add(f.getName());
		}
		if (d.shots != null) {
			int fresh = 0;
			for (String name : now) {
				if (!d.shots.contains(name) && !name.contains("_edit")) {
					fresh++;
				}
			}
			if (fresh > 0) {
				add("shots:" + System.currentTimeMillis(), fresh == 1 ? "1 new screenshot" : fresh + " new screenshots",
					"Click to look at them", shotsTab);
			}
		}
		if (!now.equals(d.shots)) {
			d.shots = now;
			save();
		}
	}
}
