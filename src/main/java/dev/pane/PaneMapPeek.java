package dev.pane;

import dev.pane.mixin.HandledScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.render.MapRenderState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.MapIdComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.map.MapState;
import net.minecraft.screen.slot.Slot;

/** Map Peek: filled maps show their picture in the slot. */
public final class PaneMapPeek {
	private PaneMapPeek() {
	}

	private static final int PAPER = 0xFFD6C193;
	/** True while the game draws the hotbar. */
	private static boolean hotbar;

	public static void hotbar(boolean drawing) {
		hotbar = drawing;
	}

	private static boolean on() {
		PaneConfig cfg = PaneConfig.get();
		return cfg.enabled && cfg.peek;
	}

	/** Over the item icon, before the stack count is drawn. */
	public static void slot(DrawContext c, ItemStack stack, int x, int y) {
		PaneConfig cfg = PaneConfig.get();
		if (!on() || !(hotbar ? cfg.peekHotbar : cfg.peekInventory)) {
			return;
		}
		MapIdComponent id = stack.get(DataComponentTypes.MAP_ID);
		if (id == null) {
			return;
		}
		int size = cfg.peekSize;
		int inset = (16 - size) / 2;
		if (map(c, id, x + inset, y + inset, size) && cfg.peekNumber) {
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(x + 1f, y + 1f);
			c.getMatrices().scale(0.5f, 0.5f);
			c.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, "#" + id.id(), 0, 0, 0xFFFFFFFF);
			c.getMatrices().popMatrix();
		}
	}

	/** A large picture beside the inventory while you point at a map. */
	public static void preview(DrawContext c, HandledScreen<?> screen) {
		PaneConfig cfg = PaneConfig.get();
		if (!on() || cfg.peekPreview == 0 || cfg.peekPreview == 1 && !PaneFood.shift()) {
			return;
		}
		HandledScreenAccessor at = (HandledScreenAccessor) screen;
		Slot slot = at.pane$getFocusedSlot();
		MapIdComponent id = slot == null ? null : slot.getStack().get(DataComponentTypes.MAP_ID);
		if (id == null) {
			return;
		}
		int size = cfg.peekPreviewSize;
		int left = at.pane$getX() - size - 8;
		if (left < 4) {
			// no room on the left, so on the right
			left = Math.min(at.pane$getX() + at.pane$getBackgroundWidth() + 8, c.getScaledWindowWidth() - size - 4);
		}
		map(c, id, left, at.pane$getY() + 4, size);
	}

	/** False when the game has not received this map yet; the item icon then stays. */
	private static boolean map(DrawContext c, MapIdComponent id, int x, int y, int size) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		MapState state = client.world == null ? null : client.world.getMapState(id);
		if (state == null) {
			return false;
		}
		MapRenderState picture = new MapRenderState();
		client.getMapRenderer().update(id, state, picture);
		if (!cfg.peekMarkers) {
			picture.decorations.clear();
		}
		if (cfg.peekBorder) {
			int i = Math.floorMod(cfg.peekColor, PaneHud.COLORS.length);
			c.fill(x - 1, y - 1, x + size + 1, y + size + 1,
				0xFF000000 | (i == 1 ? PaneUi.accent() : PaneHud.COLORS[i]));
		}
		if (cfg.peekPaper) {
			c.fill(x, y, x + size, y + size, PAPER);
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((float) x, (float) y);
		c.getMatrices().scale(size / 128f, size / 128f);
		c.drawMap(picture);
		c.getMatrices().popMatrix();
		return true;
	}
}
