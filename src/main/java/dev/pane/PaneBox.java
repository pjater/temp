package dev.pane;

import net.minecraft.block.Block;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.util.InputUtil;
import net.minecraft.screen.slot.Slot;
import dev.pane.mixin.HandledScreenAccessor;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Formatting;
import net.minecraft.util.collection.DefaultedList;

import java.util.ArrayList;
import java.util.List;

/** Box Preview: what is inside a shulker box, shown as items. */
public final class PaneBox {
	private PaneBox() {
	}

	private static final int SLOTS = 27;
	/** The ender chest as you last saw it on this server. Kept only while you are connected. */
	private static List<ItemStack> ender;
	private static ClientPlayNetworkHandler enderServer;

	private static boolean on() {
		PaneConfig cfg = PaneConfig.get();
		return cfg.enabled && cfg.box;
	}

	private static boolean showing() {
		return on() && (PaneConfig.get().boxWhen == 1 || PaneFood.shift());
	}

	/** True: the game's own text list of the contents is left out. */
	public static boolean hidesList() {
		// at the side the grid draws the list itself
		return showing() && (PaneConfig.get().boxHideList || PaneConfig.get().boxListPlace >= 2);
	}

	public static void remember(HandledScreen<?> screen) {
		if (!on() || !(screen.getScreenHandler() instanceof GenericContainerScreenHandler chest)
				|| !(screen.getTitle().getContent() instanceof TranslatableTextContent title)
				|| !title.getKey().equals("container.enderchest")) {
			return;
		}
		List<ItemStack> seen = new ArrayList<>(SLOTS);
		for (int i = 0; i < SLOTS; i++) {
			seen.add(chest.getSlot(i).getStack().copy());
		}
		ender = seen;
		enderServer = MinecraftClient.getInstance().getNetworkHandler();
	}

	/** The slots of a box, in place; null when there is nothing to show. */
	private static List<ItemStack> contents(ItemStack stack) {
		if (stack.isOf(Items.ENDER_CHEST)) {
			return PaneConfig.get().boxEnder && enderServer == MinecraftClient.getInstance().getNetworkHandler()
				? ender : null;
		}
		ContainerComponent inside = stack.get(DataComponentTypes.CONTAINER);
		if (inside == null) {
			return null;
		}
		DefaultedList<ItemStack> slots = DefaultedList.ofSize(SLOTS, ItemStack.EMPTY);
		inside.copyTo(slots);
		return slots.stream().allMatch(ItemStack::isEmpty) ? null : slots;
	}

	/** Equal items added together, the largest amount first. */
	private static List<ItemStack> totals(List<ItemStack> slots) {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack stack : slots) {
			if (stack.isEmpty()) {
				continue;
			}
			ItemStack same = out.stream().filter(s -> ItemStack.areItemsAndComponentsEqual(s, stack)).findFirst()
				.orElse(null);
			if (same == null) {
				out.add(stack.copy());
			} else {
				same.setCount(same.getCount() + stack.getCount());
			}
		}
		out.sort((a, b) -> b.getCount() - a.getCount());
		return out;
	}

	public static void addTooltip(ItemStack stack, TooltipType type, List<Text> lines) {
		if (lines == null || !showing() || !MinecraftClient.getInstance().isOnThread()
				|| !type.isCreative() && stack.getOrDefault(DataComponentTypes.TOOLTIP_DISPLAY,
					TooltipDisplayComponent.DEFAULT).hideTooltip()) {
			return;
		}
		PaneConfig cfg = PaneConfig.get();
		List<ItemStack> slots = contents(stack);
		try {
			if (slots == null) {
				if (cfg.boxEnder && stack.isOf(Items.ENDER_CHEST)) {
					lines.add(Text.literal("Open your ender chest once to see it here").formatted(Formatting.GRAY));
				}
				return;
			}
			List<ItemStack> shown = cfg.boxLayout == 1 ? totals(slots) : slots;
			if (!shown.isEmpty()) {
				boolean chest = stack.isOf(Items.ENDER_CHEST);
				int place = chest ? cfg.boxEnderList : cfg.boxHideList ? 4 : cfg.boxListPlace;
				// the game has no list for an ender chest, and its list cannot stand beside the grid
				List<Text> own = place == 2 || place == 3 || chest && place < 2 ? list(slots) : List.of();
				int side = place == 2 || place == 3 ? place : 0;
				// the game's list stands where the grid is not: below it, or above it
				int at = !chest && place == 0 ? lines.size() : Math.min(1, lines.size());
				lines.add(at, new PaneFoodTooltip.Line(new Grid(shown, background(stack), side,
					side == 0 ? List.of() : own)));
				if (chest && place < 2) {
					lines.addAll(place == 0 ? at : at + 1, own);
				}
			}
		} catch (UnsupportedOperationException ignored) {
			// some items hand out a list that cannot be changed
		}
	}

	/** The contents in words, like the game's own list for a shulker box. */
	private static List<Text> list(List<ItemStack> slots) {
		List<ItemStack> all = totals(slots);
		int most = all.size() > 5 ? 4 : all.size();
		List<Text> out = new ArrayList<>();
		for (int i = 0; i < most; i++) {
			out.add(Text.literal(all.get(i).getName().getString() + " x" + all.get(i).getCount())
				.formatted(Formatting.GRAY));
		}
		if (all.size() > most) {
			out.add(Text.literal("and " + (all.size() - most) + " more...").formatted(Formatting.GRAY,
				Formatting.ITALIC));
		}
		return out;
	}

	/** The colour of the box, or 0 when there is none to use. */
	private static int background(ItemStack stack) {
		if (PaneConfig.get().boxTint
				&& Block.getBlockFromItem(stack.getItem()) instanceof ShulkerBoxBlock shulker
				&& shulker.getColor() != null) {
			return 0xFF000000 | shulker.getColor().getEntityColor() & 0xFFFFFF;
		}
		return 0;
	}

	/** Before a tooltip is drawn: one with a coloured box grid gets a background in that colour. */
	public static void tint(List<TooltipComponent> components) {
		PaneRender.tooltipTint = 0;
		for (TooltipComponent component : components) {
			if (component instanceof Grid grid) {
				PaneRender.tooltipTint = grid.colour();
			}
		}
	}

	private static final int CELL = 18;

	private static void cells(DrawContext c, TextRenderer tr, List<ItemStack> stacks, int x, int y) {
		for (int i = 0; i < stacks.size(); i++) {
			ItemStack stack = stacks.get(i);
			int ix = x + i % 9 * CELL + 1;
			int iy = y + i / 9 * CELL + 1;
			// the same slot as in the inventory itself
			PaneRender.slot(c, ix, iy);
			if (!stack.isEmpty()) {
				c.drawItem(stack, ix, iy);
				c.drawStackOverlay(tr, stack, ix, iy);
			}
		}
	}

	/** Held with Ctrl: the preview stays where it is, so you can point at the items in it. */
	private static List<ItemStack> locked;
	private static HandledScreen<?> lockedOn;
	private static int lockX;
	private static int lockY;
	private static int lockColour;

	private static boolean ctrl() {
		var window = MinecraftClient.getInstance().getWindow();
		return InputUtil.isKeyPressed(window, 341) || InputUtil.isKeyPressed(window, 345);
	}

	private static int lockWidth() {
		return Math.min(9, locked.size()) * CELL + 8;
	}

	private static int lockHeight() {
		return (locked.size() + 8) / 9 * CELL + 8;
	}

	/** Draws the locked preview in place of the normal tooltip; false when nothing is locked. */
	public static boolean drawLocked(HandledScreen<?> screen, DrawContext c, int mx, int my) {
		if (!on() || !ctrl() || lockedOn != null && lockedOn != screen) {
			locked = null;
			lockedOn = null;
		}
		if (!on() || !ctrl()) {
			return false;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (locked == null) {
			Slot slot = ((HandledScreenAccessor) screen).pane$getFocusedSlot();
			if (slot == null || !slot.hasStack() || !screen.getScreenHandler().getCursorStack().isEmpty()) {
				return false;
			}
			List<ItemStack> slots = contents(slot.getStack());
			if (slots == null) {
				return false;
			}
			locked = PaneConfig.get().boxLayout == 1 ? totals(slots) : slots;
			lockedOn = screen;
			lockColour = background(slot.getStack());
			lockX = Math.max(4, Math.min(mx + 8, c.getScaledWindowWidth() - lockWidth() - 4));
			lockY = Math.max(4, Math.min(my - 12, c.getScaledWindowHeight() - lockHeight() - 4));
		}
		c.createNewRootLayer();
		int w = lockWidth();
		int h = lockHeight();
		PaneUi.rrect(c, lockX, lockY, w, h, 5f,
			lockColour == 0 ? 0xF6151821 : PaneRender.lerp(0xF6151821, lockColour, 0.4f));
		PaneUi.rrectBorder(c, lockX, lockY, w, h, 5f, 1f, lockColour == 0 ? 0x50FFFFFF : lockColour);
		cells(c, mc.textRenderer, locked, lockX + 4, lockY + 4);
		int column = Math.floorDiv(mx - lockX - 4, CELL);
		int row = Math.floorDiv(my - lockY - 4, CELL);
		int i = row * 9 + column;
		if (column >= 0 && column < 9 && row >= 0 && i < locked.size() && !locked.get(i).isEmpty()) {
			c.fill(lockX + 5 + column * CELL, lockY + 5 + row * CELL, lockX + 21 + column * CELL,
				lockY + 21 + row * CELL, 0x40FFFFFF);
			c.drawItemTooltip(mc.textRenderer, locked.get(i), mx, my);
		}
		return true;
	}

	/** Clicks on the locked preview must not reach the slots behind it. */
	public static boolean covers(double mx, double my) {
		return locked != null && ctrl() && mx >= lockX && mx < lockX + lockWidth() && my >= lockY
			&& my < lockY + lockHeight();
	}

	/** A small item on the box itself, so you can tell boxes apart without hovering. */
	public static void icon(DrawContext c, ItemStack stack, int x, int y) {
		PaneConfig cfg = PaneConfig.get();
		if (!on() || cfg.boxIcon == 0 || stack.get(DataComponentTypes.CONTAINER) == null) {
			return;
		}
		List<ItemStack> slots = contents(stack);
		if (slots == null) {
			return;
		}
		ItemStack pick = cfg.boxIcon == 1 ? totals(slots).get(0)
			: slots.stream().filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x + 7f, y + 7f);
		c.getMatrices().scale(0.56f, 0.56f);
		c.drawItem(pick, 0, 0);
		c.getMatrices().popMatrix();
	}

	private record Grid(List<ItemStack> stacks, int colour, int side, List<Text> names) implements TooltipComponent {
		private static final int GAP = 6;

		private int listWidth(TextRenderer tr) {
			int widest = 0;
			for (Text name : names) {
				widest = Math.max(widest, tr.getWidth(name));
			}
			return widest;
		}

		private int columns() {
			return Math.min(9, stacks.size());
		}

		private int rows() {
			return (stacks.size() + 8) / 9;
		}

		@Override
		public int getHeight(TextRenderer tr) {
			return Math.max(rows() * CELL + 4, names.size() * 10 + 4);
		}

		@Override
		public int getWidth(TextRenderer tr) {
			return columns() * CELL + (side == 0 ? 0 : listWidth(tr) + GAP);
		}

		@Override
		public void drawItems(TextRenderer tr, int x, int y, int width, int height, DrawContext c) {
			cells(c, tr, stacks, side == 2 ? x + listWidth(tr) + GAP : x, y);
			int tx = side == 2 ? x : x + columns() * CELL + GAP;
			for (int i = 0; i < names.size(); i++) {
				c.drawTextWithShadow(tr, names.get(i), tx, y + 2 + i * 10, 0xFFAAAAAA);
			}
		}
	}
}
