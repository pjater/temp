package dev.pane;

import java.util.Locale;

/** The sums of Smelt Meter, without anything of the game so they are easy to check. */
final class PaneSmeltMath {
	private PaneSmeltMath() {
	}

	/** Items that still get done: the ticks of fuel left plus the progress of the item in the furnace. */
	static int items(long fuelTicks, int spent, int perItem) {
		return perItem <= 0 || fuelTicks <= 0 ? 0 : (int) ((fuelTicks + spent) / perItem);
	}

	/** Ticks until the furnace stops: the input is done or the fuel is gone. */
	static long ticksToStop(long fuelTicks, int spent, int perItem, int input) {
		if (input <= 0 || fuelTicks <= 0 || perItem <= 0) {
			return 0;
		}
		return Math.max(0, Math.min((long) input * perItem - spent, fuelTicks));
	}

	/** 0 = clock, 1 = seconds, 2 = ticks. */
	static String time(long ticks, int format) {
		if (format == 2) {
			return ticks + " ticks";
		}
		long seconds = (ticks + 19) / 20;
		if (format == 1) {
			return seconds + " s";
		}
		long hours = seconds / 3600;
		return hours > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
			: String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
	}

	/** A number of items, with one decimal only when it is not whole (a stick does half an item). */
	static String amount(double items) {
		return items == Math.floor(items) ? Long.toString((long) items) : String.format(Locale.ROOT, "%.1f", items);
	}
}
