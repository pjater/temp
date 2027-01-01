package dev.pane;

/** The sums and pixel work of Food Info. Plain Java, so it can be checked without Minecraft. */
final class PaneFoodMath {
	/** Exhaustion at which the game takes a point of saturation or food. */
	static final float MAX_EXHAUSTION = 4f;
	/** Exhaustion that one point of healing costs. */
	private static final float HEAL_COST = 6f;

	private PaneFoodMath() {
	}

	/** The health natural regeneration will still give with this food, saturation and exhaustion. */
	static float healing(int food, float saturation, float exhaustion) {
		float health = 0f;
		if (!Float.isFinite(saturation) || !Float.isFinite(exhaustion)) {
			return 0f;
		}
		while (food >= 18) {
			while (exhaustion > MAX_EXHAUSTION) {
				exhaustion -= MAX_EXHAUSTION;
				if (saturation > 0f) {
					saturation = Math.max(saturation - 1f, 0f);
				} else {
					food--;
				}
			}
			// a saturation too small to move the exhaustion counts as none, or this would never end
			if (food >= 20 && saturation > Float.MIN_NORMAL) {
				// fast healing: do all the steps up to the next exhaustion point at once
				float step = Math.min(saturation, HEAL_COST);
				int times = Math.max(1, (int) Math.ceil((Math.nextUp(MAX_EXHAUSTION) - exhaustion) / step));
				health += step / HEAL_COST * times;
				exhaustion += step * times;
			} else if (food >= 18) {
				health += 1f;
				exhaustion += HEAL_COST;
			}
		}
		return health;
	}

	/**
	 * The rim of a shape, as thick as one vanilla pixel, filled from the bottom right in quarters like AppleSkin's
	 * saturation outline. Returns which pixels of a size x size picture to colour for quarter 1 to 4.
	 */
	static boolean[] rim(boolean[] shape, int size, int quarter) {
		int thick = Math.max(1, Math.round(size / 9f));
		boolean[] rim = new boolean[size * size];
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (shape[y * size + x] && edge(shape, size, x, y, thick)) {
					rim[y * size + x] = true;
					low = Math.min(low, x + y);
					high = Math.max(high, x + y);
				}
			}
		}
		float from = high - (high - low) * (quarter / 4f);
		for (int i = 0; i < rim.length; i++) {
			rim[i] &= i % size + i / size >= from;
		}
		return rim;
	}

	/** Whether an empty pixel (or the border of the picture) is within reach, straight up, down or sideways. */
	private static boolean edge(boolean[] shape, int size, int x, int y, int reach) {
		for (int d = 1; d <= reach; d++) {
			if (x - d < 0 || y - d < 0 || x + d >= size || y + d >= size || !shape[y * size + x - d]
					|| !shape[y * size + x + d] || !shape[(y - d) * size + x] || !shape[(y + d) * size + x]) {
				return true;
			}
		}
		return false;
	}
}
