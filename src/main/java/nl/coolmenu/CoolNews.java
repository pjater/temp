package nl.coolmenu;

import java.util.List;

/** The News tab. Add a new item at the top for every release. */
final class CoolNews {
	record Item(String version, String title, List<String> lines) {
	}

	static final List<Item> ITEMS = List.of(
		new Item("1.9.0", "Screenshot editor and 3D wardrobe", List.of(
			"View screenshots in game, also from the pause menu.",
			"Edit them: draw, arrows, blur, text, crop and colours.",
			"3D skins with a large preview you can turn.",
			"Launcher skins show up again.",
			"Icons next to the mod buttons.")),
		new Item("1.8.0", "Wardrobe and news", List.of(
			"New wardrobe: your launcher skins and your own CoolMenu skins.",
			"Copy your saved Essential skins over with one click.",
			"Screenshots: sharper, rounded, 3 to 6 per row.",
			"Click the album cover to jump to where it is playing.",
			"Smoother mod button list and a better campfire.")),
		new Item("1.7.0", "A new settings screen", List.of(
			"Categories, switches, accent colours and a live preview.",
			"Buttons of other mods moved behind one icon.",
			"New Screenshots tab.")),
		new Item("1.6.0", "Rounded and pack-proof", List.of(
			"Rounded album covers and player faces.",
			"One setting keeps resource packs away from the UI.",
			"The campfire in the village is the real Minecraft one.")),
		new Item("1.5.0", "The village", List.of(
			"A miniature village behind every menu, with your skin in it.",
			"Music card that controls what plays on your PC.")));

	private CoolNews() {
	}
}
