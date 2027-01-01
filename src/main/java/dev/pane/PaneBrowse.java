package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;

import java.util.Map;
import java.util.WeakHashMap;

/** The "Get ..." button on vanilla screens: its look, and its place, worked out anew every frame. */
public final class PaneBrowse {
	private static final Map<ClickableWidget, java.lang.ref.WeakReference<Screen>> BUTTONS = new WeakHashMap<>();

	private PaneBrowse() {
	}

	public static void add(ClickableWidget button, Screen screen) {
		BUTTONS.put(button, new java.lang.ref.WeakReference<>(screen));
	}

	public static boolean is(ClickableWidget w) {
		return BUTTONS.containsKey(w);
	}

	private static void place(ClickableWidget b, Screen screen, float textWidth) {
		int w = Math.round(textWidth) + 30;
		b.setWidth(w);
		if (screen instanceof SelectWorldScreen && PaneConfig.get().themedGuis) {
			// in the top bar, opposite the logo
			b.setPosition(screen.width - w - 10, 5);
			return;
		}
		if (screen instanceof CreateWorldScreen) {
			// the tabs own the top: bottom right, beside Create and Cancel, as an icon when space is short
			if (screen.width - w - 8 < screen.width / 2 + 160) {
				b.setWidth(20);
			}
			b.setPosition(screen.width - b.getWidth() - 6, screen.height - 28);
			return;
		}
		for (Element e : screen.children()) {
			if (e instanceof TextFieldWidget field && field.getX() + field.getWidth() + 8 + w <= screen.width) {
				b.setPosition(field.getX() + field.getWidth() + 6,
					field.getY() + (field.getHeight() - b.getHeight()) / 2);
				return;
			}
		}
		b.setPosition(screen.width - w - 8, 6);
	}

	public static void draw(DrawContext c, ClickableWidget b) {
		Screen screen = BUTTONS.get(b).get();
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		PaneRender.glassUnits();
		PaneUi.alpha = PaneAnim.widgetIntro(b);
		String label = b.getMessage().getString();
		if (screen != null) {
			place(b, screen, PaneUi.width(tr, label, 0.8f, true));
		}
		float hv = PaneAnim.approach(b, b.isHovered() ? 1f : 0f, 16f);
		float g = PaneAnim.spring(b, b.isHovered() ? 1.4f : 0f);
		PaneKit.button(c, tr, "download", b.getWidth() <= 24 ? "" : label, b.getX() - g, b.getY() - g,
			b.getWidth() + 2f * g, b.getHeight() + 2f * g, hv, true, true);
		PaneUi.alpha = 1f;
	}
}
