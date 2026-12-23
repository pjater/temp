package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.input.MouseInput;
import net.minecraft.text.TranslatableTextContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The CoolMenu title screen replaces the vanilla one, so buttons other mods add there would be lost.
 * This builds a vanilla title screen that is never shown and keeps every widget that is not vanilla.
 */
final class CoolModButtons {
	private static final Set<String> VANILLA = Set.of(
		"menu.singleplayer", "menu.multiplayer", "menu.online", "menu.options", "menu.quit",
		"menu.playdemo", "menu.resetdemo", "options.language", "options.accessibility", "title.credits");

	record Entry(String label, Runnable action) {
	}

	private CoolModButtons() {
	}

	static List<Entry> collect(MinecraftClient mc, Runnable account, Consumer<String> error) {
		List<Entry> found = new ArrayList<>();
		Screen shown = mc.currentScreen;
		try {
			TitleScreen hidden = new TitleScreen();
			// some mods only add their button when the screen being built is the open one
			mc.currentScreen = hidden;
			hidden.init(mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
			for (Element e : hidden.children()) {
				if (!(e instanceof ClickableWidget w)) {
					continue;
				}
				if (w.getMessage().getContent() instanceof TranslatableTextContent t && VANILLA.contains(t.getKey())) {
					continue;
				}
				String label = w.getMessage().getString().trim();
				// our own button, and Essential's empty stand-ins (added properly below)
				if (label.equals("CoolMenu") || label.startsWith("<essential_")) {
					continue;
				}
				found.add(new Entry(label.isEmpty() ? "Mod button " + (found.size() + 1) : label, () -> press(w)));
			}
		} catch (Throwable t) {
			System.err.println("[CoolMenu] Could not collect mod buttons: " + t);
		} finally {
			mc.currentScreen = shown;
		}
		if (CoolEssential.present()) {
			found.addAll(CoolEssential.buttons(account, error));
		}
		System.out.println("[CoolMenu] Mod buttons found: " + found.stream().map(Entry::label).toList());
		return found;
	}

	private static void press(ClickableWidget w) {
		w.visible = true;
		double x = w.getX() + w.getWidth() / 2.0;
		double y = w.getY() + w.getHeight() / 2.0;
		w.mouseClicked(new Click(x, y, new MouseInput(0, 0)), false);
	}
}
