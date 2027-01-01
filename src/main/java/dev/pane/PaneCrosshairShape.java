package dev.pane;

import java.util.ArrayList;
import java.util.List;

/** The rectangles {x1, y1, x2, y2} of a crosshair around 0, 0. */
final class PaneCrosshairShape {
	private PaneCrosshairShape() {
	}

	/** 0 cross, 1 T, 2 circle, 3 square, 4 only the dot. */
	static List<int[]> rects(int shape, int size, int gap, int thick, boolean dot) {
		List<int[]> out = new ArrayList<>();
		int low = -(thick / 2);
		int high = low + thick;
		if (shape == 0 || shape == 1) {
			out.add(new int[] {low - gap - size, low, low - gap, high});
			out.add(new int[] {high + gap, low, high + gap + size, high});
			out.add(new int[] {low, high + gap, high, high + gap + size});
			if (shape == 0) {
				out.add(new int[] {low, low - gap - size, high, low - gap});
			}
		} else if (shape == 2) {
			int radius = gap + size;
			int steps = Math.max(12, radius * 8);
			for (int i = 0; i < steps; i++) {
				double a = Math.PI * 2 * i / steps;
				int x = (int) Math.round(Math.cos(a) * radius) + low;
				int y = (int) Math.round(Math.sin(a) * radius) + low;
				out.add(new int[] {x, y, x + thick, y + thick});
			}
		} else if (shape == 3) {
			int r = gap + size;
			out.add(new int[] {-r, -r, r + 1, -r + thick});
			out.add(new int[] {-r, r + 1 - thick, r + 1, r + 1});
			out.add(new int[] {-r, -r + thick, -r + thick, r + 1 - thick});
			out.add(new int[] {r + 1 - thick, -r + thick, r + 1, r + 1 - thick});
		}
		if (dot || shape == 4) {
			out.add(new int[] {low, low, high, high});
		}
		return out;
	}
}
