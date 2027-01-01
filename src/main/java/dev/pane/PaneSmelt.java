package dev.pane;

import dev.pane.mixin.FurnaceDataAccessor;
import dev.pane.mixin.HandledScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.screen.BlastFurnaceScreenHandler;
import net.minecraft.screen.BrewingStandScreenHandler;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.SmokerScreenHandler;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Smelt Meter: how far the fuel in a furnace or brewing stand gets you. */
public final class PaneSmelt {
	private PaneSmelt() {
	}

	private static boolean on() {
		PaneConfig cfg = PaneConfig.get();
		return cfg.enabled && cfg.smelt;
	}

	/** Called after an inventory screen is drawn. */
	public static void render(DrawContext c, HandledScreen<?> screen, int mouseX, int mouseY) {
		if (!on()) {
			return;
		}
		HandledScreenAccessor at = (HandledScreenAccessor) screen;
		int x = at.pane$getX();
		int y = at.pane$getY();
		int mx = mouseX - x;
		int my = mouseY - y;
		int center = x + at.pane$getBackgroundWidth() / 2;
		if (screen.getScreenHandler() instanceof AbstractFurnaceScreenHandler furnace) {
			furnace(c, furnace, mx, my, mouseX, mouseY, center, y);
		} else if (screen.getScreenHandler() instanceof BrewingStandScreenHandler stand) {
			brewing(c, stand, mx, my, mouseX, mouseY, center, y);
		}
	}

	private static void furnace(DrawContext c, AbstractFurnaceScreenHandler furnace, int mx, int my, int mouseX,
			int mouseY, int center, int top) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null) {
			return;
		}
		PaneConfig cfg = PaneConfig.get();
		PropertyDelegate data = ((FurnaceDataAccessor) furnace).pane$data();
		boolean fast = furnace instanceof BlastFurnaceScreenHandler || furnace instanceof SmokerScreenHandler;
		int lit = data.get(0);
		int spent = data.get(2);
		int perItem = data.get(3) > 0 ? data.get(3) : fast ? 100 : 200;
		int input = furnace.getSlot(0).getStack().getCount();
		ItemStack fuel = furnace.getSlot(1).getStack();
		// blast furnaces and smokers burn fuel twice as fast
		int each = client.world.getFuelRegistry().getFuelTicks(fuel) / (fast ? 2 : 1);
		long ticks = lit + (cfg.smeltCountSlot ? (long) each * fuel.getCount() : 0L);
		int items = PaneSmeltMath.items(ticks, spent, perItem);
		long stop = PaneSmeltMath.ticksToStop(ticks, spent, perItem, input);

		if (cfg.smeltLabel && ticks > 0) {
			label(c, "Fuel for " + items + (items == 1 ? " item" : " items") + "  |  " + time(ticks), center, top);
		}
		boolean flame = cfg.smeltFlame && inside(mx, my, 56, 36, 14, 14);
		boolean arrow = cfg.smeltArrow && inside(mx, my, 79, 34, 24, 16);
		List<Text> lines = new ArrayList<>();
		if (flame) {
			lines.add(line("Fuel for " + items + (items == 1 ? " item" : " items")));
			lines.add(line("Burns for " + time(ticks)));
			if (details()) {
				lines.add(line("Burning now: " + time(lit)));
				lines.add(line("Waiting in slot: " + fuel.getCount() + " (" + time((long) each * fuel.getCount()) + ")"));
			}
		} else if (arrow) {
			if (input == 0) {
				lines.add(line("Nothing to smelt"));
			} else {
				lines.add(line(ticks > 0 ? "Stops in " + time(stop) : "No fuel"));
				if (items < input) {
					lines.add(line("Fuel short for " + (input - items) + " of " + input));
				}
				if (details()) {
					lines.add(line("This item: " + time(Math.max(0, perItem - spent))));
					lines.add(line("All " + input + " need " + time(Math.max(0, (long) input * perItem - spent))));
				}
			}
		}
		tooltip(c, lines, mouseX, mouseY);
	}

	private static void brewing(DrawContext c, BrewingStandScreenHandler stand, int mx, int my, int mouseX,
			int mouseY, int center, int top) {
		PaneConfig cfg = PaneConfig.get();
		int loaded = stand.getFuel();
		ItemStack powder = stand.getSlot(4).getStack();
		int waiting = powder.isOf(Items.BLAZE_POWDER) ? powder.getCount() : 0;
		// one blaze powder is good for twenty brews of up to three potions
		int brews = loaded + (cfg.smeltCountSlot ? waiting * 20 : 0);
		int left = stand.getBrewTime();

		if (cfg.smeltLabel && brews > 0) {
			label(c, brews + (brews == 1 ? " brew" : " brews") + (left > 0 ? "  |  " + time(left) : ""), center, top);
		}
		if (!cfg.smeltBrew) {
			return;
		}
		List<Text> lines = new ArrayList<>();
		if (inside(mx, my, 60, 44, 18, 4) || inside(mx, my, 97, 16, 9, 28)) {
			lines.add(line("Fuel for " + brews + (brews == 1 ? " brew" : " brews")));
			lines.add(line("Up to " + brews * 3 + " potions"));
			if (left > 0) {
				lines.add(line("Ready in " + time(left)));
			}
			if (details()) {
				lines.add(line("Loaded: " + loaded + " brews"));
				lines.add(line("Blaze powder waiting: " + waiting));
			}
		}
		tooltip(c, lines, mouseX, mouseY);
	}

	/** Extra lines in the tooltip of anything that burns. */
	public static void addTooltip(ItemStack stack, TooltipType type, List<Text> lines) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		if (lines == null || !on() || cfg.smeltTooltip == 0 || !client.isOnThread() || client.world == null
				|| cfg.smeltTooltip == 1 && !PaneFood.shift()) {
			return;
		}
		int ticks = client.world.getFuelRegistry().getFuelTicks(stack);
		if (ticks <= 0) {
			return;
		}
		try {
			lines.add(line("Smelts " + PaneSmeltMath.amount(ticks / 200.0) + " (" + time(ticks) + ")"));
			if (stack.getCount() > 1) {
				lines.add(line("Whole stack: " + PaneSmeltMath.amount(ticks * (double) stack.getCount() / 200.0)));
			}
		} catch (UnsupportedOperationException ignored) {
			// some items hand out a list that cannot be changed
		}
	}

	private static boolean details() {
		return PaneConfig.get().smeltDetails == 1 || PaneFood.shift();
	}

	private static String time(long ticks) {
		return PaneSmeltMath.time(ticks, PaneConfig.get().smeltTime);
	}

	private static int color() {
		int i = Math.floorMod(PaneConfig.get().smeltColor, PaneHud.COLORS.length);
		return i == 1 ? PaneUi.accent() : PaneHud.COLORS[i];
	}

	private static Text line(String text) {
		return Text.literal(text).styled(style -> style.withColor(color() & 0xFFFFFF));
	}

	private static void label(DrawContext c, String text, int center, int top) {
		c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, text, center, top - 11,
			color() | 0xFF000000);
	}

	private static void tooltip(DrawContext c, List<Text> lines, int x, int y) {
		if (!lines.isEmpty()) {
			c.drawTooltip(MinecraftClient.getInstance().textRenderer, lines, x, y);
		}
	}

	private static boolean inside(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
