package dev.pane;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * The little world of the loading screen: a floating island with a house, trees, a pond with a waterfall and ore in
 * the rock underneath, painted block by block into a pixel picture. In winter it is snowed under: ice, icicles, a
 * snowman and falling snow. Plain Java, so it does not need the game.
 */
final class PaneIsland {
	static final int W = 150;
	static final int H = 146;

	private enum Kind {
		GRASS, DIRT, STONE, COAL, IRON, GOLD, DIAMOND, SAND, WATER, FALL, LOG, LEAVES, PLANKS, ROOF, WINDOW, DOOR,
		PATH, COBBLE, WOOL, HEAD, FLOWER_RED, FLOWER_YELLOW, TUFT, TORCH, SNOWMAN
	}

	private record Block(int x, int y, int z, Kind kind, float order) {
	}

	/** Where x = 0, y = 0, z = 0 ends up: the middle of the back corner. */
	private static final int OX = W / 2 - 6;
	private static final int OY = 44;
	private static final List<Block> SUMMER = build(false);
	private static final List<Block> WINTER = build(true);

	final boolean winter;
	private final int[] pixels = new int[W * H];

	PaneIsland(boolean winter) {
		this.winter = winter;
	}

	/**
	 * @param built how much has been built, 0..1 (more is simply complete)
	 * @param time  seconds, for the water, clouds and smoke
	 * @return W by H pixels as 0xAARRGGBB; the same array every time
	 */
	int[] render(float built, float time) {
		Arrays.fill(pixels, 0);
		cloud(time, 2.2f, 0, 16, 26);
		cloud(time, 1.4f, 90, 34, 18);
		int bob = Math.round((float) Math.sin(time * 1.3f) * 1.4f);
		for (Block b : winter ? WINTER : SUMMER) {
			float t = clamp((built - b.order()) * 7f);
			if (t <= 0f) {
				continue;
			}
			float left = (1f - t) * (1f - t);
			// the rock rises into place from below, everything on top of it drops in
			int drop = Math.round(left * (b.z() < 0 ? 14f : -22f));
			int sx = OX + (b.x() - b.y()) * 6;
			int sy = OY + (b.x() + b.y()) * 3 - b.z() * 6 + drop + bob;
			draw(b, sx, sy, time, clamp(t * 2f));
		}
		if (built >= 1f) {
			smoke(time, bob);
		}
		cloud(time, 3.1f, 40, 126, 22);
		if (winter) {
			snowfall(time);
		}
		return pixels;
	}

	// ---- the world

	private static List<Block> build(boolean winter) {
		List<Block> out = new ArrayList<>();
		// the ground: a rounded square of 11 by 11 with rock hanging underneath
		for (int x = 0; x < 11; x++) {
			for (int y = 0; y < 11; y++) {
				double d = distance(x, y);
				if (d > 5.6) {
					continue;
				}
				boolean water = isWater(x, y);
				boolean sand = !water && (isWater(x - 1, y) || isWater(x + 1, y) || isWater(x, y - 1) || isWater(x, y + 1));
				boolean path = x == 4 && y >= 6 && y <= 9;
				Kind top = water ? Kind.WATER : sand ? Kind.SAND : path ? Kind.PATH : Kind.GRASS;
				add(out, x, y, 0, top);
				int depth = (int) Math.max(1, Math.round((5.8 - d) * (5.8 - d) * 0.28 + 1.0) + (hash(x, y, 3) % 3 == 0 ? 1 : 0));
				for (int z = 1; z <= depth; z++) {
					int roll = hash(x, y, z) % 13;
					Kind rock = z == 1 ? Kind.DIRT : roll == 0 ? Kind.COAL : roll == 1 ? Kind.IRON
						: roll == 2 && z > 2 ? Kind.GOLD : roll == 3 && z > 3 ? Kind.DIAMOND : Kind.STONE;
					add(out, x, y, -z, rock);
				}
			}
		}
		// the waterfall over the front edge of the pond
		for (int z = 0; z >= -6; z--) {
			add(out, 10, 6, z, Kind.FALL);
		}
		house(out, 2, 2);
		tree(out, 8, 1, 3);
		tree(out, 1, 8, 2);
		// a few bushes and rocks in the back
		add(out, 1, 1, 1, Kind.LEAVES);
		add(out, 5, 1, 1, Kind.COBBLE);
		// a sheep
		add(out, 6, 8, 1, Kind.WOOL);
		add(out, 7, 8, 1, Kind.HEAD);
		add(out, 3, 6, 1, Kind.TORCH);
		add(out, 3, 9, 1, Kind.FLOWER_RED);
		add(out, 5, 7, 1, Kind.FLOWER_YELLOW);
		add(out, 6, 2, 1, Kind.FLOWER_RED);
		add(out, 2, 5, 1, Kind.TUFT);
		add(out, 2, 6, 1, Kind.TUFT);
		add(out, 8, 8, 1, Kind.TUFT);
		add(out, 5, 9, 1, Kind.TUFT);
		add(out, 9, 3, 1, Kind.FLOWER_YELLOW);
		if (winter) {
			// no flowers under the snow, and a snowman on the grass
			out.removeIf(b -> b.kind() == Kind.FLOWER_RED || b.kind() == Kind.FLOWER_YELLOW);
			add(out, 9, 4, 1, Kind.SNOWMAN);
		}
		// back to front, bottom to top
		out.sort(Comparator.<Block>comparingInt(b -> b.x() + b.y() + b.z()).thenComparingInt(Block::z));
		return out;
	}

	private static void house(List<Block> out, int hx, int hy) {
		// 4 wide, 3 deep and two high; the door and windows look to the front
		for (int z = 1; z <= 2; z++) {
			for (int x = 0; x < 4; x++) {
				for (int y = 0; y < 3; y++) {
					Kind kind = (x == 0 || x == 3) && (y == 0 || y == 2) ? Kind.LOG : Kind.PLANKS;
					if (y == 2 && x == 2 && z == 1) {
						kind = Kind.DOOR;
					}
					if (z == 2 && (y == 2 && (x == 1 || x == 2) || x == 3 && y == 1)) {
						kind = Kind.WINDOW;
					}
					add(out, hx + x, hy + y, z, kind);
				}
			}
		}
		for (int x = 0; x < 4; x++) {
			for (int y = 0; y < 3; y++) {
				add(out, hx + x, hy + y, 3, Kind.ROOF);
			}
			add(out, hx + x, hy + 1, 4, Kind.ROOF);
		}
		add(out, hx, hy, 4, Kind.COBBLE);
		add(out, hx, hy, 5, Kind.COBBLE);
	}

	private static void tree(List<Block> out, int tx, int ty, int trunk) {
		for (int z = 1; z <= trunk; z++) {
			add(out, tx, ty, z, Kind.LOG);
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				add(out, tx + dx, ty + dy, trunk + 1, Kind.LEAVES);
				if (dx == 0 || dy == 0) {
					add(out, tx + dx, ty + dy, trunk + 2, Kind.LEAVES);
				}
			}
		}
		add(out, tx, ty, trunk + 3, Kind.LEAVES);
	}

	private static double distance(int x, int y) {
		double dx = Math.abs(x - 5), dy = Math.abs(y - 5);
		return Math.pow(dx * dx * dx + dy * dy * dy, 1.0 / 3.0);
	}

	private static boolean isWater(int x, int y) {
		return x >= 7 && x <= 10 && y >= 5 && y <= 6 || x >= 7 && x <= 8 && y == 4;
	}

	/** The order of building: from the middle outwards, and what stands higher comes later. */
	private static void add(List<Block> out, int x, int y, int z, Kind kind) {
		out.removeIf(b -> b.x() == x && b.y() == y && b.z() == z);
		float away = (float) distance(x, y) / 5.6f;
		float order = z <= 0 ? away * 0.4f + Math.max(0, -z - 2) * 0.02f : 0.4f + z * 0.065f + away * 0.08f;
		order += (hash(x, y, z) % 5) * 0.008f;
		out.add(new Block(x, y, z, kind, Math.min(0.85f, order)));
	}

	private static int hash(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1442695041;
		h = (h ^ (h >>> 13)) * 1274126177;
		return (h ^ (h >>> 16)) & 0x7FFFFFFF;
	}

	// ---- painting

	private void draw(Block b, int sx, int sy, float time, float alpha) {
		int x = sx, y = sy;
		switch (b.kind()) {
			case FLOWER_RED, FLOWER_YELLOW -> {
				int petal = b.kind() == Kind.FLOWER_RED ? 0xFFE0413B : 0xFFF7D038;
				fill(x + 5, y + 6, 1, 4, 0xFF3E8E2F, alpha);
				fill(x + 4, y + 4, 3, 3, petal, alpha);
				fill(x + 5, y + 5, 1, 1, 0xFFFFF4C0, alpha);
				return;
			}
			case SNOWMAN -> {
				snowman(x, y, alpha);
				return;
			}
			case TUFT -> {
				if (winter) {
					// a dead twig poking out of the snow
					fill(x + 5, y + 6, 1, 4, 0xFF6B4A2B, alpha);
					fill(x + 4, y + 5, 1, 2, 0xFF6B4A2B, alpha);
					fill(x + 7, y + 6, 1, 2, 0xFF6B4A2B, alpha);
					fill(x + 6, y + 7, 1, 1, 0xFF6B4A2B, alpha);
					return;
				}
				fill(x + 3, y + 7, 1, 3, 0xFF4C9A35, alpha);
				fill(x + 5, y + 5, 1, 5, 0xFF6DBB4B, alpha);
				fill(x + 7, y + 8, 1, 2, 0xFF4C9A35, alpha);
				fill(x + 8, y + 6, 1, 4, 0xFF5DAB40, alpha);
				return;
			}
			case TORCH -> {
				float glow = 0.24f + 0.06f * (float) Math.sin(time * 9f);
				fill(x + 2, y + 1, 7, 7, 0xFFFFB347, alpha * glow * 0.6f);
				fill(x + 3, y + 2, 5, 5, 0xFFFFB347, alpha * glow);
				fill(x + 5, y + 5, 2, 6, 0xFF7A5630, alpha);
				fill(x + 5, y + 3, 2, 2, 0xFFFFE08A, alpha);
				return;
			}
			case WOOL, HEAD -> {
				sheep(b.kind() == Kind.HEAD, x, y, alpha);
				return;
			}
			default -> {
			}
		}
		// water lies a little lower than the grass around it
		int sink = b.kind() == Kind.WATER ? 1 : 0;
		float fade = b.kind() == Kind.FALL ? alpha * clamp(0.92f + b.z() * 0.12f) : alpha;
		for (int px = 0; px < 12; px++) {
			int half = Math.min(px, 11 - px) / 2;
			boolean right = px >= 6;
			for (int py = 2 - half; py <= 3 + half; py++) {
				// the waterfall has no top of its own: it pours out of the pond
				if (b.kind() != Kind.FALL || b.z() < 0) {
					put(x + px, y + py + sink, shade(texel(b, 0, px, py, time), 1f), fade);
				}
			}
			for (int v = 0; v < 6; v++) {
				int color = texel(b, right ? 2 : 1, px % 6, v, time);
				put(x + px, y + 4 + half + v + sink, shade(color, right ? 0.62f : 0.8f), fade);
			}
		}
	}

	/** Colour of one pixel. Face 0 is the top, 1 the left side, 2 the right side; on the sides v counts downwards. */
	private int texel(Block b, int face, int u, int v, float time) {
		int noise = hash(b.x() * 13 + u, b.y() * 11 + v, b.z() * 7 + face);
		int n = noise % 4;
		if (winter) {
			int frozen = frozen(b.kind(), face, u, v, noise);
			if (frozen != 0) {
				return frozen;
			}
		}
		return switch (b.kind()) {
			case GRASS -> face == 0 || v < 1 + noise % 2 ? pick(n, 0xFF6CBF45, 0xFF63B23E, 0xFF77C94E, 0xFF5CA83A)
				: pick(n, 0xFF8A6040, 0xFF7B5437, 0xFF956A48, 0xFF83593B);
			case DIRT -> pick(n, 0xFF8A6040, 0xFF7B5437, 0xFF956A48, 0xFF6E4A30);
			case STONE -> pick(n, 0xFF8D8F94, 0xFF808287, 0xFF999BA0, 0xFF74767B);
			case COAL -> ore(noise, 0xFF26262A);
			case IRON -> ore(noise, 0xFFE3B08E);
			case GOLD -> ore(noise, 0xFFFFD93D);
			case DIAMOND -> ore(noise, 0xFF55EFE6);
			case SAND -> pick(n, 0xFFE6D6A0, 0xFFDECD95, 0xFFEDDFAE, 0xFFD6C38A);
			case PATH -> face == 0 || v < 1 ? pick(n, 0xFFB79B62, 0xFFAB8F58, 0xFFC2A66D, 0xFF9F8450)
				: pick(n, 0xFF8A6040, 0xFF7B5437, 0xFF956A48, 0xFF83593B);
			case WATER -> {
				double wave = Math.sin((b.x() * 6 + u) * 0.9 + (b.y() * 6 - v) * 0.5 + time * 3.0);
				yield wave > 0.75 ? 0xFF8CD4FF : wave > 0.1 ? 0xFF4A9BE8 : 0xFF3B84D6;
			}
			case FALL -> {
				int flow = Math.floorMod(v - (int) (time * 14f) - b.z() * 6 + u * 5, 9);
				yield flow < 2 ? 0xFFBFE8FF : flow < 5 ? 0xFF5FAEF0 : 0xFF3B84D6;
			}
			case LOG -> face == 0 ? pick(n, 0xFFC29A62, 0xFFB08850, 0xFFC29A62, 0xFF9C7843)
				: u % 2 == 0 ? 0xFF6B4A2B : n == 0 ? 0xFF4E3520 : 0xFF5C3F25;
			case LEAVES -> pick(noise % 7 == 0 ? 3 : n % 3, 0xFF3F8F3A, 0xFF357D32, 0xFF4CA144, 0xFF275F26);
			case PLANKS -> v % 3 == 2 ? 0xFF8F6B3D : pick(n, 0xFFC0945A, 0xFFB68A51, 0xFFC99E63, 0xFFBA8F55);
			case ROOF -> (face == 0 ? v : u + v) % 3 == 0 ? 0xFF8E2F2A : pick(n, 0xFFC0453C, 0xFFB23D35, 0xFFCC5046, 0xFFBA423A);
			case WINDOW -> face == 0 ? 0xFFB68A51
				: u == 0 || u == 5 || v == 0 || v == 5 || u == 3 || v == 3 ? 0xFF6B4A2B : 0xFFFFE39A;
			case DOOR -> face != 1 ? 0xFFB68A51
				: u == 0 || u == 5 ? 0xFF8F6B3D : u == 4 && v == 3 ? 0xFFF2D14C : v == 1 && u > 1 && u < 4 ? 0xFF3A2816
				: 0xFF4A2F18;
			case COBBLE -> pick(n, 0xFF9A9CA1, 0xFF6C6E73, 0xFF85878C, 0xFF55575C);
			default -> 0xFFFF00FF;
		};
	}

	/** The winter look of a pixel, or 0 where it looks the same as always. */
	private static int frozen(Kind kind, int face, int u, int v, int noise) {
		int snow = pick(noise % 4, 0xFFF4F8FF, 0xFFE8EFFC, 0xFFFFFFFF, 0xFFDDE7F8);
		// how far the snow hangs down over a side
		int hang = 1 + noise % 2;
		return switch (kind) {
			case GRASS, SAND -> face == 0 || v < hang ? snow : 0;
			case LEAVES, ROOF, COBBLE, LOG -> face == 0 && noise % 6 != 0 || face != 0 && v < hang - 1 ? snow : 0;
			case PATH -> face == 0 ? noise % 3 == 0 ? snow : 0xFFC9BFA8 : v < 1 ? snow : 0;
			case WATER -> (u * 2 + v) % 11 == 0 ? 0xFFEAF9FF : noise % 5 == 0 ? 0xFF9CCBEF : 0xFFB2DAF6;
			case FALL -> u % 3 == 0 ? 0xFFE6F7FF : u % 3 == 1 ? 0xFFB2DAF6 : 0xFF8FC0EA;
			default -> 0;
		};
	}

	private static int pick(int n, int a, int b, int c, int d) {
		return n == 0 ? a : n == 1 ? b : n == 2 ? c : d;
	}

	private static int ore(int noise, int color) {
		return noise % 4 == 0 ? color : pick(noise % 3, 0xFF8D8F94, 0xFF808287, 0xFF999BA0, 0xFF74767B);
	}

	private void sheep(boolean head, int x, int y, float alpha) {
		if (head) {
			fill(x + 1, y + 3, 6, 6, 0xFFF4F4F4, alpha);
			fill(x + 2, y + 5, 5, 5, 0xFFE3BFA6, alpha);
			fill(x + 3, y + 6, 1, 1, 0xFF22222A, alpha);
			fill(x + 5, y + 6, 1, 1, 0xFF22222A, alpha);
			return;
		}
		fill(x + 3, y + 9, 2, 3, 0xFF9A8474, alpha);
		fill(x + 9, y + 10, 2, 3, 0xFF9A8474, alpha);
		fill(x + 1, y + 3, 11, 6, 0xFFF4F4F4, alpha);
		fill(x + 2, y + 2, 9, 1, 0xFFFFFFFF, alpha);
		fill(x + 2, y + 9, 10, 1, 0xFFCFD2D8, alpha);
	}

	private void snowman(int x, int y, float alpha) {
		fill(x + 2, y + 5, 8, 6, 0xFFE8EFFC, alpha);
		fill(x + 3, y + 4, 6, 1, 0xFFFFFFFF, alpha);
		fill(x + 3, y, 6, 5, 0xFFF8FBFF, alpha);
		// scarf, eyes, carrot, buttons and hat
		fill(x + 3, y + 4, 6, 1, 0xFFD0433B, alpha);
		fill(x + 7, y + 5, 1, 2, 0xFFD0433B, alpha);
		fill(x + 4, y + 1, 1, 1, 0xFF22222A, alpha);
		fill(x + 7, y + 1, 1, 1, 0xFF22222A, alpha);
		fill(x + 6, y + 2, 3, 1, 0xFFFF8C2A, alpha);
		fill(x + 5, y + 7, 1, 1, 0xFF22222A, alpha);
		fill(x + 5, y + 9, 1, 1, 0xFF22222A, alpha);
		fill(x + 2, y - 1, 8, 1, 0xFF2A2A34, alpha);
		fill(x + 4, y - 4, 4, 3, 0xFF2A2A34, alpha);
	}

	private void snowfall(float time) {
		for (int i = 0; i < 46; i++) {
			int seed = hash(i, 5, 9);
			float fall = (time * (7f + seed % 7) + seed % H) % H;
			int x = Math.floorMod(seed / 7 + Math.round((float) Math.sin(time + i) * 3f), W);
			int size = seed % 5 == 0 ? 2 : 1;
			fill(x, (int) fall, size, size, 0xFFFFFFFF, 0.5f + seed % 5 * 0.1f);
		}
	}

	private void smoke(float time, int bob) {
		// above the chimney, which stands on block 2,2
		int sx = OX + (2 - 2) * 6 + 5;
		int sy = OY + (2 + 2) * 3 - 5 * 6 + bob;
		for (int i = 0; i < 4; i++) {
			float age = (time * 0.45f + i * 0.25f) % 1f;
			int size = 2 + (int) (age * 3f);
			fill(sx + Math.round((float) Math.sin(age * 5f + i) * 2f + age * 6f) - size / 2,
				sy - Math.round(age * 20f), size, size, 0xFFD9DCE6, 0.75f * (1f - age));
		}
	}

	private void cloud(float time, float speed, int start, int y, int w) {
		int x = (int) ((start + time * speed) % (W + w)) - w;
		fill(x, y, w, 5, 0xFFFFFFFF, 0.28f);
		fill(x + w / 5, y - 3, w / 2, 3, 0xFFFFFFFF, 0.28f);
		fill(x + w / 4, y + 5, w / 2, 2, 0xFFFFFFFF, 0.18f);
	}

	private static int shade(int color, float light) {
		int r = (int) ((color >> 16 & 0xFF) * light);
		int g = (int) ((color >> 8 & 0xFF) * light);
		int b = (int) ((color & 0xFF) * light);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static float clamp(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	private void fill(int x, int y, int w, int h, int color, float alpha) {
		for (int dy = 0; dy < h; dy++) {
			for (int dx = 0; dx < w; dx++) {
				put(x + dx, y + dy, color, alpha);
			}
		}
	}

	/** Blends one pixel over what is there. */
	private void put(int x, int y, int color, float alpha) {
		if (x < 0 || y < 0 || x >= W || y >= H || alpha <= 0f) {
			return;
		}
		int i = y * W + x;
		if (alpha >= 1f) {
			pixels[i] = color | 0xFF000000;
			return;
		}
		int under = pixels[i];
		float below = (under >>> 24) / 255f * (1f - alpha);
		float out = alpha + below;
		int r = (int) (((color >> 16 & 0xFF) * alpha + (under >> 16 & 0xFF) * below) / out);
		int g = (int) (((color >> 8 & 0xFF) * alpha + (under >> 8 & 0xFF) * below) / out);
		int b = (int) (((color & 0xFF) * alpha + (under & 0xFF) * below) / out);
		pixels[i] = (int) (out * 255f) << 24 | r << 16 | g << 8 | b;
	}
}
