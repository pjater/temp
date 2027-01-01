package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.TooltipDisplayComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.CharacterVisitor;
import net.minecraft.text.OrderedText;
import net.minecraft.text.PlainTextContent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextContent;
import net.minecraft.text.TextVisitFactory;
import net.minecraft.util.Identifier;

import java.util.List;

/** The two rows of icons in a food tooltip: hunger above, saturation below. */
public final class PaneFoodTooltip {
	private PaneFoodTooltip() {
	}

	/**
	 * A tooltip is a list of text lines. This empty line carries the icons along, and is turned into them when
	 * the tooltip is built.
	 */
	public static final class Line implements Text, OrderedText {
		private final TooltipComponent icons;

		Line(TooltipComponent icons) {
			this.icons = icons;
		}

		public TooltipComponent component() {
			return icons;
		}

		@Override
		public Style getStyle() {
			return Style.EMPTY;
		}

		@Override
		public TextContent getContent() {
			return PlainTextContent.EMPTY;
		}

		@Override
		public List<Text> getSiblings() {
			return List.of();
		}

		@Override
		public OrderedText asOrderedText() {
			return this;
		}

		@Override
		public boolean accept(CharacterVisitor visitor) {
			return TextVisitFactory.visitFormatted((Text) this, Style.EMPTY, visitor);
		}
	}

	private static final class Icons implements TooltipComponent {
		private final PaneFood.Meal meal;
		private final int hunger;
		private final float saturation;

		private Icons(PaneFood.Meal meal) {
			this.meal = meal;
			this.hunger = meal.food().nutrition();
			this.saturation = meal.food().saturation();
		}

		/** More than ten icons are written as one icon and a number. */
		private static int count(float points) {
			int icons = (int) Math.ceil(Math.abs(points) / 2f);
			return icons > 10 || icons == 0 ? 1 : icons;
		}

		private static String times(float points) {
			int icons = (int) Math.ceil(Math.abs(points) / 2f);
			return icons > 10 || icons == 0 ? "x" + (points < 0 ? -icons : icons) : null;
		}

		@Override
		public int getHeight(TextRenderer tr) {
			return 10 + PaneFoodIcons.tooltipSize() + 3;
		}

		@Override
		public int getWidth(TextRenderer tr) {
			String more = times(hunger);
			String less = times(saturation);
			return Math.max(count(hunger) * 9 + (more == null ? 0 : tr.getWidth(more) + 2),
				count(saturation) * PaneFoodIcons.tooltipSize() + (less == null ? 0 : tr.getWidth(less) + 2));
		}

		@Override
		public void drawItems(TextRenderer tr, int x, int y, int width, int height, DrawContext c) {
			boolean rotten = meal.rotten();
			int icons = count(hunger);
			for (int i = 0; i < icons; i++) {
				// from right to left, so the icons face the same way as on the hunger bar
				int ix = x + (icons - 1 - i) * 9;
				sprite(c, "hud/food_empty", ix, y);
				if (hunger > i * 2) {
					boolean half = hunger - 1 == i * 2;
					sprite(c, half ? (rotten ? "hud/food_half_hunger" : "hud/food_half")
						: (rotten ? "hud/food_full_hunger" : "hud/food_full"), ix, y);
				}
			}
			if (times(hunger) != null) {
				c.drawTextWithShadow(tr, times(hunger), x + icons * 9 + 2, y + 1, 0xFFAAAAAA);
			}
			int size = PaneFoodIcons.tooltipSize();
			int marks = count(saturation);
			for (int i = 0; i < marks; i++) {
				int ix = x + (marks - 1 - i) * size;
				float part = (Math.abs(saturation) - i * 2) / 2f;
				int column = part >= 1f ? 3 : part > 0.5f ? 2 : part > 0.25f ? 1 : part > 0f ? 0 : 4;
				if (!PaneFoodIcons.sheetTooltip(c, ix, y + 10, column, 0xFFFFFFFF)) {
					sprite(c, "hud/food_empty", ix, y + 10);
					if (column < 4) {
						PaneFoodIcons.outline(c, ix, y + 10, column + 1, 0xFFFFFFFF);
					}
				}
			}
			if (times(saturation) != null) {
				c.drawTextWithShadow(tr, times(saturation), x + marks * size + 2, y + 11, 0xFFAAAAAA);
			}
		}

		private static void sprite(DrawContext c, String name, int x, int y) {
			c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla(name), x, y, 9, 9);
		}
	}

	/** Adds the icon rows to the tooltip of a food item. */
	public static void add(ItemStack stack, TooltipType type, List<Text> lines) {
		PaneConfig cfg = PaneConfig.get();
		if (lines == null || !PaneFood.on() || cfg.foodTooltip == 0 || cfg.foodTooltip == 1 && !PaneFood.shift()
				|| MinecraftClient.getInstance().player == null || !MinecraftClient.getInstance().isOnThread()
				|| !type.isCreative() && stack.getOrDefault(DataComponentTypes.TOOLTIP_DISPLAY,
					TooltipDisplayComponent.DEFAULT).hideTooltip()) {
			return;
		}
		PaneFood.Meal meal = PaneFood.meal(stack);
		if (meal == null || meal.food().nutrition() == 0) {
			return;
		}
		try {
			lines.add(new Line(new Icons(meal)));
		} catch (UnsupportedOperationException ignored) {
			// some items hand out a list that cannot be changed
		}
	}
}
