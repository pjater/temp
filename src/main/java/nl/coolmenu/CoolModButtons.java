package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.input.MouseInput;
import net.minecraft.text.TranslatableTextContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The CoolMenu title screen replaces the vanilla one, so buttons other mods add there would be lost.
 * This builds a vanilla title screen that is never shown and keeps every widget that is not vanilla.
 */
final class CoolModButtons {
	private static final Set<String> VANILLA = Set.of(
		"menu.singleplayer", "menu.multiplayer", "menu.online", "menu.options", "menu.quit",
		"menu.playdemo", "menu.resetdemo", "options.language", "options.accessibility", "title.credits");

	record Entry(String label, ClickableWidget widget) {
		void press() {
			double x = widget.getX() + widget.getWidth() / 2.0;
			double y = widget.getY() + widget.getHeight() / 2.0;
			widget.mouseClicked(new Click(x, y, new MouseInput(0, 0)), false);
		}
	}

	private CoolModButtons() {
	}

	static List<Entry> collect(MinecraftClient mc) {
		List<Entry> found = new ArrayList<>();
		try {
			TitleScreen hidden = new TitleScreen();
			hidden.init(mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
			for (Element e : hidden.children()) {
				if (!(e instanceof ClickableWidget w) || !w.visible) {
					continue;
				}
				if (w.getMessage().getContent() instanceof TranslatableTextContent t && VANILLA.contains(t.getKey())) {
					continue;
				}
				String label = w.getMessage().getString().trim();
				if (label.equals("CoolMenu")) {
					continue; // our own button on the vanilla screen
				}
				found.add(new Entry(label.isEmpty() ? "Mod button " + (found.size() + 1) : label, w));
			}
		} catch (Throwable t) {
			System.err.println("[CoolMenu] Could not collect mod buttons: " + t);
		}
		return found;
	}
}
