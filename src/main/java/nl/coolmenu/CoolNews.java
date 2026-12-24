package nl.coolmenu;

import java.util.List;

/** The News tab. Add a new item at the top for every release. */
final class CoolNews {
	record Item(String version, String title, List<String> lines) {
	}

	static final List<Item> ITEMS = List.of(
		new Item("1.0.0", "Pane 1.0: the first release", List.of(
			"A custom main menu with your skin in a miniature village.",
			"Wardrobe: add, edit, download and delete skins.",
			"Screenshot viewer and editor.",
			"Mods overview, music card and notifications.")));

	private CoolNews() {
	}
}
