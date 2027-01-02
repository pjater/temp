package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.EntryListWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.TextWidget;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The new layout of the singleplayer and multiplayer menus: the list in a panel on the left, the actions
 * in a sidebar on the right. Runs every frame before the widgets are drawn, so it survives resizing.
 */
final class PaneLists {
	/** Essential's tabs on the server screen, by their fixed English labels. */
	private static final List<String> TABS = List.of("Favorites", "Friends", "Discover");
	private static final Set<ClickableWidget> TAB_BUTTONS = Collections.newSetFromMap(new WeakHashMap<>());

	private PaneLists() {
	}

	/** True for the tab that is open: Essential switches its button off, but it should not look unavailable. */
	static boolean openTab(ClickableWidget w) {
		return !w.active && TAB_BUTTONS.contains(w);
	}

	static void layout(DrawContext c, Screen screen) {
		int w = screen.width;
		int h = screen.height;
		boolean servers = screen instanceof MultiplayerScreen;
		int side = Math.max(106, Math.min(170, Math.round(w * 0.26f)));
		int sideX = w - side - 8;
		int listW = sideX - 16;
		int top = 32;

		List<ClickableWidget> buttons = new ArrayList<>();
		List<ClickableWidget> tabs = new ArrayList<>();
		boolean essential = servers && PaneEssential.present();
		EntryListWidget<?> list = null;
		TextFieldWidget search = null;
		int iconX = w - 12;
		for (Element e : screen.children()) {
			if (e instanceof EntryListWidget<?> l) {
				list = l;
			} else if (e instanceof TextFieldWidget t) {
				search = t;
			} else if (e instanceof TextWidget t) {
				t.setPosition(32, 11);
			} else if (e instanceof ClickableWidget b && !PaneBrowse.is(b)) {
				if (essential && b instanceof ButtonWidget && TABS.contains(b.getMessage().getString())) {
					tabs.add(b);
				} else if (b.getWidth() <= 24) {
					iconX -= b.getWidth() + 2;
					b.setPosition(iconX, 5);
				} else {
					buttons.add(b);
				}
			}
		}

		// the layout stays when the boxes are switched off, only the boxes themselves go
		boolean boxes = PaneConfig.get().themeBoxes;
		if (boxes) {
			PaneUi.glass(c, 6, 4, w - 12, 22, 10f);
			PaneUi.glass(c, 8, top, listW, h - top - 8, 10f);
			PaneUi.glass(c, sideX, top, side, h - top - 8, 10f);
		}
		PaneLogo.draw(c, 11, 7, 16);

		int listTop = top + 5;
		int under = top + 6;
		if (!tabs.isEmpty()) {
			// a row of tabs above the list they switch
			tabs.sort(Comparator.comparingInt(b -> TABS.indexOf(b.getMessage().getString())));
			int each = (listW - 12 - (tabs.size() - 1) * 4) / tabs.size();
			for (int i = 0; i < tabs.size(); i++) {
				ClickableWidget b = tabs.get(i);
				TAB_BUTTONS.add(b);
				b.setWidth(each);
				b.setPosition(14 + i * (each + 4), under);
			}
			under += tabs.get(0).getHeight() + 4;
			listTop = under;
		}
		if (search != null) {
			search.setPosition(14, under);
			search.setWidth(listW - 12);
			listTop = under + search.getHeight() + 4;
		}
		if (list != null) {
			int lh = h - 12 - listTop;
			if (list.getX() != 10 || list.getY() != listTop || list.getWidth() != listW - 4 || list.getHeight() != lh) {
				list.position(listW - 4, lh, 10, listTop);
			}
		}

		// join / play on top, "back" at the bottom, the rest in between
		int count = buttons.size();
		int step = count == 0 ? 24 : Math.min(26, (h - top - 20) / count);
		int y = top + 6;
		for (int i = 0; i < count; i++) {
			ClickableWidget b = buttons.get(i);
			boolean last = i == count - 1;
			b.setWidth(side - 12);
			b.setPosition(sideX + 6, last ? Math.max(y, h - 14 - b.getHeight()) : y);
			y += step;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		String hint = servers ? "Double-click to join" : "Double-click to play";
		float hw = PaneUi.width(mc.textRenderer, hint, 0.7f, false);
		if (y + 40 < h && hw < side - 8) {
			PaneUi.text(c, mc.textRenderer, hint, sideX + (side - hw) / 2f, y + 4, PaneUi.TEXT_FAINT, 0.7f, false, false);
		}
	}
}
