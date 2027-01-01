package dev.pane;

import net.minecraft.block.Block;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.client.network.ClientPlayNetworkHandler;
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

	/** Whether the preview takes part in tooltips right now. */
	private static boolean showing() {
		return on() && (PaneConfig.get().boxWhen == 1 || PaneFood.shift());
	}

	/** True: the game's own text list of the contents is left out. */
	public static boolean hidesList() {
		return showing() && PaneConfig.get().boxHideList;
	}

	/** Called after a container screen is drawn, to remember the ender chest. */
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
				lines.add(Math.min(1, lines.size()), new PaneFoodTooltip.Line(new Grid(shown, background(stack))));
			}
		} catch (UnsupportedOperationException ignored) {
			// some items hand out a list that cannot be changed
		}
	}

	private static int background(ItemStack stack) {
		if (PaneConfig.get().boxTint
				&& Block.getBlockFromItem(stack.getItem()) instanceof ShulkerBoxBlock shulker
				&& shulker.getColor() != null) {
			return 0x90000000 | shulker.getColor().getEntityColor() & 0xFFFFFF;
		}
		return 0x90303038;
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

	private record Grid(List<ItemStack> stacks, int background) implements TooltipComponent {
		private static final int CELL = 18;

		private int columns() {
			return Math.min(9, stacks.size());
		}

		private int rows() {
			return (stacks.size() + 8) / 9;
		}

		@Override
		public int getHeight(TextRenderer tr) {
			return rows() * CELL + 4;
		}

		@Override
		public int getWidth(TextRenderer tr) {
			return columns() * CELL;
		}

		@Override
		public void drawItems(TextRenderer tr, int x, int y, int width, int height, DrawContext c) {
			c.fill(x, y, x + columns() * CELL, y + rows() * CELL, background);
			for (int i = 0; i < stacks.size(); i++) {
				ItemStack stack = stacks.get(i);
				int ix = x + i % 9 * CELL + 1;
				int iy = y + i / 9 * CELL + 1;
				c.fill(ix, iy, ix + 16, iy + 16, 0x40000000);
				if (!stack.isEmpty()) {
					c.drawItem(stack, ix, iy);
					c.drawStackOverlay(tr, stack, ix, iy);
				}
			}
		}
	}
}
