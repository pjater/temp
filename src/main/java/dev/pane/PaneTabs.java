package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TabButtonWidget;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** The tabs of the create world screen: flat cards with one pill that slides to the open tab. */
public final class PaneTabs {
	private static final Map<Object, Integer> OPEN = new WeakHashMap<>();
	private static long switchedAt;
	private static int direction;

	private PaneTabs() {
	}

	public static boolean active() {
		return PaneConfig.get().enabled && PaneConfig.get().themedGuis;
	}

	/** Drawn once, under all the tab buttons. */
	public static void bar(DrawContext c, Object nav, List<? extends Element> children) {
		PaneRender.glassUnits();
		TabButtonWidget open = null;
		int index = 0;
		for (int i = 0; i < children.size(); i++) {
			if (children.get(i) instanceof TabButtonWidget tab) {
				PaneUi.alpha = PaneAnim.widgetIntro(tab);
				PaneUi.glass(c, tab.getX() + 2, tab.getY() + 3, tab.getWidth() - 4, tab.getHeight() - 6, 8f,
					PaneUi.GLASS, PaneUi.BORDER);
				if (tab.isCurrentTab()) {
					open = tab;
					index = i;
				}
			}
		}
		if (open != null) {
			Integer before = OPEN.put(nav, index);
			if (before != null && before != index) {
				switchedAt = System.currentTimeMillis();
				direction = index > before ? 1 : -1;
			}
			String key = "tabs." + System.identityHashCode(nav);
			float x = PaneAnim.spring((key + ".x").intern(), open.getX());
			float w = PaneAnim.spring((key + ".w").intern(), open.getWidth());
			// stretches a little while it travels
			float stretch = Math.min(16f, Math.abs(open.getX() - x) * 0.25f);
			PaneUi.alpha = PaneAnim.widgetIntro(open);
			PaneUi.rrect(c, x + 2f - stretch / 2f, open.getY() + 3, w - 4f + stretch, open.getHeight() - 6, 8f,
				PaneUi.fade(PaneUi.accent(), 0.85f));
		}
		PaneUi.alpha = 1f;
	}

	/** Hover light and the label, exactly in the middle of the card. */
	public static void tab(DrawContext c, TabButtonWidget tab) {
		PaneRender.glassUnits();
		PaneUi.alpha = PaneAnim.widgetIntro(tab);
		boolean current = tab.isCurrentTab();
		float hv = PaneAnim.approach(tab, tab.isSelected() && !current ? 1f : 0f, 16f);
		PaneUi.rrect(c, tab.getX() + 2, tab.getY() + 3, tab.getWidth() - 4, tab.getHeight() - 6, 8f,
			PaneUi.fade(0x30FFFFFF, hv));
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		String label = PaneKit.fit(tr, tab.getMessage().getString(), tab.getWidth() - 10, 0.9f, false);
		int color = !tab.active ? PaneUi.TEXT_FAINT
			: current ? 0xFFFFFFFF : PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, hv);
		PaneKit.mid(c, tr, label, tab.getX() + (tab.getWidth() - PaneUi.width(tr, label, 0.9f, false)) / 2f,
			tab.getY() + tab.getHeight() / 2f, color, 0.9f, false);
		PaneUi.alpha = 1f;
	}

	/** Sideways offset of a widget of the tab page right after switching. */
	public static float slide(ClickableWidget w) {
		long age = System.currentTimeMillis() - switchedAt;
		var screen = MinecraftClient.getInstance().currentScreen;
		if (age > 260L || !(screen instanceof CreateWorldScreen) || w instanceof TabButtonWidget
			|| w.getY() > screen.height - 40) {
			return 0f;
		}
		return direction * 18f * (1f - PaneAnim.easeOut(age / 260f));
	}
}
