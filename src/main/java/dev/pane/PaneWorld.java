package dev.pane;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The miniature world behind the menu: a village that runs past every edge of the screen, snowy at dusk in winter
 * and green in the afternoon sun the rest of the year.
 * Pure Java (no Minecraft classes). It builds a voxel world and paints it once into an ARGB image with a
 * depth buffer, soft shadows, ambient occlusion, lamp light and a tilt-shift blur.
 *
 * Positions are given in view coordinates: {@code a} = blocks to the right of the player,
 * {@code d} = blocks towards the camera. The player stands at (0, 0).
 */
public final class PaneWorld {
	/** Block materials; PaneScene fills the 16x16 textures from the real block models. */
	public static final int SNOW = 0, STONE = 1, COBBLE = 2, BRICK = 3, PLANKS = 4, DARK = 5, LOG = 6, LOG_TOP = 7,
		LEAVES = 8, WINDOW = 9, ICE = 10, GLOW = 11, HAY = 12, BRICKS = 13, PUMPKIN = 14, PUMPKIN_TOP = 15,
		WOOL = 16, OAK = 17, DOOR = 18, DOOR_TOP = 19, LANTERN = 20, GRASS = 21, GRASS_SIDE = 22, DIRT = 23,
		WATER = 24, POPPY = 25, DANDELION = 26, TUFT = 27, MATERIALS = 28;
	/** Roof stairs: STAIRS + rising side (0 +x, 1 -x, 2 +z, 3 -z), + 4 for snowy ones. */
	private static final int STAIRS = 32;

	/** Kinds of animated effects that the screen draws on top of the picture. */
	public static final int SMOKE = 0, FIRE = 1, LAMP = 2;

	public record Effect(int kind, float x, float y, float size) {
	}

	/** The finished picture; (playerX, playerY) is where the player's feet are, block = pixels per block. */
	public record Picture(int[] pixels, int width, int height, float playerX, float playerY, float block,
			List<Effect> effects) {
	}

	private static final int W = 112;
	private static final int H = 28;
	private static final int GROUND = 4;
	private static final float YAW = (float) Math.toRadians(40);
	private static final float PITCH = (float) Math.toRadians(32);
	private static final float RX = (float) Math.cos(YAW), RZ = (float) Math.sin(YAW);
	private static final float NX = -RZ, NZ = RX;
	private static final float COSP = (float) Math.cos(PITCH), SINP = (float) Math.sin(PITCH);
	private static final float[] SUN = normal(-0.55f, 0.72f, 0.42f);
	private static final int LIGHTMAP = 4;

	private final byte[] grid = new byte[W * H * W]; // material + 1, 0 = air
	private final int[] heights = new int[W * W];
	private final List<float[]> lights = new ArrayList<>(); // x, y, z, radius, strength
	private final List<float[]> boxes = new ArrayList<>(); // x0, y0, z0, x1, y1, z1, material
	private final List<float[]> effects = new ArrayList<>(); // kind, x, y, z, size
	private final Random random = new Random(20261223L);
	private final boolean winter;
	/** What lies on top of the land: snow, or grass. */
	private final int cover;

	// ---- render state
	private int[][] textures;
	private int iw, ih;
	private float scale, originX, originY;
	private int[] color;
	private float[] depth;

	private PaneWorld(boolean winter) {
		this.winter = winter;
		this.cover = winter ? SNOW : GRASS;
		build();
	}

	public static Picture render(int width, int height, int[][] textures, boolean winter) {
		return new PaneWorld(winter).paint(width, height, textures);
	}

	private static float[] normal(float x, float y, float z) {
		float l = (float) Math.sqrt(x * x + y * y + z * z);
		return new float[] {x / l, y / l, z / l};
	}

	private static float worldX(float a, float d) {
		return W / 2f + a * RX + d * NX;
	}

	private static float worldZ(float a, float d) {
		return W / 2f + a * RZ + d * NZ;
	}

	private static float viewA(float x, float z) {
		return (x - W / 2f) * RX + (z - W / 2f) * RZ;
	}

	private static float viewD(float x, float z) {
		return (x - W / 2f) * NX + (z - W / 2f) * NZ;
	}

	private boolean inside(int x, int y, int z) {
		return x >= 0 && y >= 0 && z >= 0 && x < W && y < H && z < W;
	}

	private int get(int x, int y, int z) {
		return inside(x, y, z) ? grid[(x * W + z) * H + y] - 1 : -1;
	}

	private void set(int x, int y, int z, int material) {
		if (inside(x, y, z)) {
			grid[(x * W + z) * H + y] = (byte) (material + 1);
		}
	}

	private static float hash(int x, int z) {
		int n = x * 374761393 + z * 668265263;
		n = (n ^ (n >>> 13)) * 1274126177;
		return ((n ^ (n >>> 16)) & 0xFFFF) / 65536f;
	}

	private static float noise(float x, float z) {
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		float fx = x - ix, fz = z - iz;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		float a = hash(ix, iz) + (hash(ix + 1, iz) - hash(ix, iz)) * fx;
		float b = hash(ix, iz + 1) + (hash(ix + 1, iz + 1) - hash(ix, iz + 1)) * fx;
		return a + (b - a) * fz;
	}

	private static float river(float a) {
		return -9.5f + 2.2f * (float) Math.sin(a / 6.5f);
	}

	private static boolean path(float a, float d) {
		if (Math.abs(a + 0.8f * Math.sin(d / 4f)) < 1.3f && d < 0) {
			return true; // main street, over the bridge
		}
		return Math.abs(d - 0.5f - 1.2f * Math.sin(a / 5f)) < 1.1f; // cross street
	}

	private void build() {
		terrain();
		// village: a, d, size x, size z, wall height, wall material
		house(-10.5f, -3.5f, 6, 5, 3, PLANKS);
		house(9.5f, -4.5f, 5, 6, 3, BRICKS);
		house(-15.5f, 5.5f, 5, 5, 3, OAK);
		house(13.5f, 5f, 6, 5, 3, PLANKS);
		house(-6.5f, -15f, 5, 5, 3, BRICKS);
		house(8f, -15.5f, 6, 5, 4, OAK);
		house(-17f, -9f, 5, 5, 3, PLANKS);
		house(18f, -11f, 5, 5, 3, BRICKS);
		tower(1.5f, -20f);

		for (float[] p : new float[][] {{-4.6f, -2.6f}, {4.8f, -2.8f}, {-5.4f, 3.4f}, {6f, 3.2f},
				{-2.4f, -6.4f}, {2.4f, -12.8f}, {-12f, 1.8f}, {13f, 0.2f}, {-2.6f, -17f}}) {
			lampPost(p[0], p[1]);
		}
		campfire(2.7f, -0.9f);
		stall(-7.2f, 1.6f);
		for (float[] p : new float[][] {{-4.4f, -4.6f, PUMPKIN}, {-3.6f, -4.9f, PUMPKIN}, {6.4f, -1.4f, HAY},
				{6.4f, -0.4f, HAY}, {7.2f, -1.2f, HAY}, {-9f, 4.6f, HAY}}) {
			solid(p[0], p[1], (int) p[2]);
		}
		forest();
		if (!winter) {
			meadow();
		}
	}

	/** Flowers and long grass: two thin upright planes each. */
	private void meadow() {
		Random scatter = new Random(7L);
		for (int x = 1; x < W - 1; x++) {
			for (int z = 1; z < W - 1; z++) {
				float roll = scatter.nextFloat();
				int g = groundAt(x, z);
				float a = viewA(x + 0.5f, z + 0.5f), d = viewD(x + 0.5f, z + 0.5f);
				if (roll > 0.13f || g >= 99 || get(x, g - 1, z) != GRASS || get(x, g, z) >= 0
						|| Math.hypot(a, d) < 3.6f) {
					continue;
				}
				int plant = roll < 0.018f ? POPPY : roll < 0.036f ? DANDELION : TUFT;
				box(x, g, z + 0.5f, x + 1, g + 1, z + 0.5f, plant);
				box(x + 0.5f, g, z, x + 0.5f, g + 1, z + 1, plant);
			}
		}
	}

	private void terrain() {
		for (int x = 0; x < W; x++) {
			for (int z = 0; z < W; z++) {
				float a = viewA(x + 0.5f, z + 0.5f), d = viewD(x + 0.5f, z + 0.5f);
				int h = GROUND;
				// hills in the distance and at the far sides
				float far = Math.max(0f, -d - 22f) * 0.55f + Math.max(0f, Math.abs(a) - 22f) * 0.3f;
				if (far > 0f) {
					h += (int) Math.min(H - 12, far * (0.45f + noise(x / 7f, z / 7f)));
				}
				float rd = Math.abs(d - river(a));
				boolean water = rd < 1.9f && h < GROUND + 2;
				if (water) {
					h = GROUND - 1;
				}
				heights[x * W + z] = h;
				for (int y = 0; y < h; y++) {
					set(x, y, z, y >= h - 1 ? cover : !winter && y == h - 2 ? DIRT : STONE);
				}
				if (water) {
					set(x, h - 1, z, winter ? ICE : WATER);
				} else if (h == GROUND) {
					float r = (float) Math.hypot(a, d * 1.15f);
					if (r < 3.6f) {
						set(x, h - 1, z, r < 2.2f ? BRICK : COBBLE);
					} else if (path(a, d)) {
						set(x, h - 1, z, COBBLE);
					}
				} else if (h > GROUND + 3 && noise(x / 3f + 40, z / 3f) > 0.62f) {
					set(x, h - 1, z, STONE);
				}
				if (water && Math.abs(a + 0.8f * Math.sin(d / 4f)) < 1.5f) {
					set(x, GROUND - 1, z, PLANKS);
				}
			}
		}
	}

	private int groundAt(int x, int z) {
		return x >= 0 && z >= 0 && x < W && z < W ? heights[x * W + z] : GROUND;
	}

	private void solid(float a, float d, int material) {
		int x = (int) worldX(a, d), z = (int) worldZ(a, d);
		set(x, groundAt(x, z), z, material);
	}

	private void house(float a, float d, int sx, int sz, int wall, int material) {
		int x0 = Math.round(worldX(a, d) - sx / 2f), z0 = Math.round(worldZ(a, d) - sz / 2f);
		int x1 = x0 + sx - 1, z1 = z0 + sz - 1;
		int y0 = GROUND;
		for (int x = x0 - 1; x <= x1 + 1; x++) {
			for (int z = z0 - 1; z <= z1 + 1; z++) {
				for (int y = GROUND - 1; y < H; y++) {
					set(x, y, z, y == GROUND - 1 ? cover : -1);
				}
				if (inside(x, 0, z)) {
					heights[x * W + z] = 99; // reserved: no trees here
				}
			}
		}
		for (int y = y0; y < y0 + wall; y++) {
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
					set(x, y, z, corner ? LOG : (y == y0 ? COBBLE : material));
				}
			}
		}
		// warm windows and a door on the two faces the camera sees (west = x0, south = z1)
		for (int z = z0 + 1; z < z1; z += 2) {
			set(x0, y0 + 1, z, WINDOW);
		}
		for (int x = x0 + 1; x < x1; x += 2) {
			set(x, y0 + 1, z1, WINDOW);
		}
		int door = x0 + sx / 2;
		set(door, y0, z1, DOOR);
		set(door, y0 + 1, z1, DOOR_TOP);
		lights.add(new float[] {x0 - 0.8f, y0 + 1.6f, (z0 + z1 + 1) / 2f, 4.5f, 0.75f});
		lights.add(new float[] {(x0 + x1 + 1) / 2f, y0 + 1.6f, z1 + 1.8f, 4.5f, 0.75f});
		// gable roof with an overhang, snow on top in winter
		boolean alongX = sx >= sz;
		int span = (alongX ? sz : sx) + 2;
		for (int step = 0; step * 2 < span; step++) {
			int lo = step - 1, hi = (alongX ? sz : sx) - step;
			int y = y0 + wall + step;
			for (int i = -1; i <= (alongX ? sx : sz); i++) {
				for (int j = lo; j <= hi; j++) {
					boolean edge = j == lo || j == hi;
					boolean gable = i == 0 || i == (alongX ? sx : sz) - 1;
					if (!edge && !(gable && i >= 0)) {
						continue;
					}
					int x = alongX ? x0 + i : x0 + j, z = alongX ? z0 + j : z0 + i;
					if (edge) {
						int side = j == lo ? (alongX ? 2 : 0) : (alongX ? 3 : 1);
						set(x, y, z, STAIRS + side + (winter && step >= (span - 1) / 2 - 1 ? 4 : 0));
					} else {
						set(x, y, z, material);
					}
				}
			}
		}
		// chimney with smoke
		int cx = x1 - 1, cz = z0 + 1;
		int top = y0 + wall + span / 2 + 1;
		for (int y = y0 + wall; y <= top; y++) {
			set(cx, y, cz, BRICKS);
		}
		effects.add(new float[] {SMOKE, cx + 0.5f, top + 1f, cz + 0.5f, 0.5f});
	}

	private void tower(float a, float d) {
		int x0 = Math.round(worldX(a, d)) - 2, z0 = Math.round(worldZ(a, d)) - 2;
		for (int x = x0 - 1; x <= x0 + 4; x++) {
			for (int z = z0 - 1; z <= z0 + 4; z++) {
				int ground = groundAt(x, z);
				if (inside(x, 0, z)) {
					heights[x * W + z] = 99;
				}
				for (int y = Math.min(ground, GROUND); y < H; y++) {
					set(x, y, z, -1);
				}
				set(x, GROUND - 1, z, cover);
			}
		}
		for (int y = GROUND; y < GROUND + 8; y++) {
			for (int x = x0; x < x0 + 4; x++) {
				for (int z = z0; z < z0 + 4; z++) {
					set(x, y, z, y == GROUND + 6 && (x == x0 + 1 || x == x0 + 2 || z == z0 + 1 || z == z0 + 2) ? WINDOW : BRICK);
				}
			}
		}
		for (int i = 0; i < 3; i++) {
			for (int x = x0 - 1 + i; x <= x0 + 4 - i; x++) {
				for (int z = z0 - 1 + i; z <= z0 + 4 - i; z++) {
					set(x, GROUND + 8 + i, z, i == 2 && winter ? SNOW : DARK);
				}
			}
		}
		lights.add(new float[] {x0 - 1f, GROUND + 6.5f, z0 + 5f, 5f, 0.8f});
	}

	private void box(float x0, float y0, float z0, float x1, float y1, float z1, int material) {
		boxes.add(new float[] {x0, y0, z0, x1, y1, z1, material});
	}

	private void lampPost(float a, float d) {
		float x = worldX(a, d), z = worldZ(a, d);
		float g = GROUND;
		box(x - 0.125f, g, z - 0.125f, x + 0.125f, g + 2f, z + 0.125f, PLANKS); // fence post
		box(x - 0.1875f, g + 2f, z - 0.1875f, x + 0.1875f, g + 2.4375f, z + 0.1875f, LANTERN);
		box(x - 0.125f, g + 2.4375f, z - 0.125f, x + 0.125f, g + 2.5625f, z + 0.125f, LANTERN);
		lights.add(new float[] {x, g + 2.4f, z, 6f, 1f});
		effects.add(new float[] {LAMP, x, g + 2.35f, z, 1.5f});
	}

	private void campfire(float a, float d) {
		float x = worldX(a, d), z = worldZ(a, d);
		float g = GROUND;
		lights.add(new float[] {x, g + 1f, z, 6.5f, 1.1f});
		// the campfire itself is animated, so PaneScene draws it every frame
		effects.add(new float[] {FIRE, x, g, z, 1f});
	}

	private void stall(float a, float d) {
		float x = worldX(a, d), z = worldZ(a, d);
		float g = GROUND;
		for (float ox : new float[] {-1.2f, 1.1f}) {
			for (float oz : new float[] {-0.8f, 0.7f}) {
				box(x + ox, g, z + oz, x + ox + 0.1f, g + 1.9f, z + oz + 0.1f, LOG);
			}
		}
		box(x - 1.15f, g, z - 0.4f, x + 1.15f, g + 0.8f, z + 0.4f, OAK);
		for (int i = 0; i < 5; i++) {
			float sx = x - 1.35f + i * 0.54f;
			box(sx, g + 1.9f, z - 0.95f, sx + 0.54f, g + 2.1f, z + 0.95f, i % 2 == 0 ? WOOL : SNOW);
		}
		lights.add(new float[] {x, g + 1.5f, z + 0.3f, 3.5f, 0.8f});
	}

	private void forest() {
		for (int gx = 2; gx < W - 2; gx += 3) {
			for (int gz = 2; gz < W - 2; gz += 3) {
				int x = gx + random.nextInt(3) - 1, z = gz + random.nextInt(3) - 1;
				float a = viewA(x + 0.5f, z + 0.5f), d = viewD(x + 0.5f, z + 0.5f);
				float chance = d < -18 || Math.abs(a) > 19 ? 0.75f : 0.24f;
				boolean clear = Math.abs(a) < 6.5f && d > -7f && d < 14f; // nothing may stand in front of the player
				int g = groundAt(x, z);
				if (random.nextFloat() > chance || clear || g >= 99 || path(a, d) || Math.abs(d - river(a)) < 3f
						|| nearHouse(x, z)) {
					continue;
				}
				tree(x, g, z, d > 2 ? 3 : 3 + random.nextInt(3));
			}
		}
	}

	private boolean nearHouse(int x, int z) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (groundAt(x + dx, z + dz) == 99) {
					return true;
				}
			}
		}
		return false;
	}

	private void tree(int x, int g, int z, int height) {
		for (int y = g; y < g + height; y++) {
			set(x, y, z, LOG);
		}
		for (int i = 0; i <= height; i++) {
			int y = g + 1 + i;
			// pointed firs in winter, round leafy crowns the rest of the year
			int r = winter ? i >= height ? 0 : (i >= height - 2 ? 1 : (i % 2 == 0 ? 2 : 1))
				: i >= height - 1 ? 1 : i == 0 ? 1 : 2;
			if (!winter && i == height) {
				r = 0;
			}
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) {
						continue;
					}
					if (get(x + dx, y, z + dz) < 0) {
						set(x + dx, y, z + dz, LEAVES);
					}
				}
			}
		}
		if (winter) {
			box(x, g + height + 2, z, x + 1, g + height + 2.125f, z + 1, SNOW);
		}
	}

	/** Screen offset {x, y, towards the camera} of a step of (dx, dy, dz) blocks, in block units. */
	static float[] project(float dx, float dy, float dz) {
		float d = dx * NX + dz * NZ;
		return new float[] {dx * RX + dz * RZ, -dy * COSP + d * SINP, d * COSP + dy * SINP};
	}

	// ================================================================== painting
	private float projX(float x, float z) {
		return originX + viewA(x, z) * scale;
	}

	private float projY(float x, float y, float z) {
		return originY + (-(y - GROUND) * COSP + viewD(x, z) * SINP) * scale;
	}

	private static float depthOf(float x, float y, float z) {
		return viewD(x, z) * COSP + y * SINP;
	}

	private Picture paint(int width, int height, int[][] tex) {
		this.textures = tex;
		int ss = (long) width * height <= 4_300_000L ? 2 : 1;
		iw = width * ss;
		ih = height * ss;
		// the same framing on every screen shape, never wider than the built world
		scale = Math.max(iw / 42f, ih / 24f);
		originX = iw * 0.5f;
		originY = ih * 0.66f;
		color = new int[iw * ih];
		depth = new float[iw * ih];
		java.util.Arrays.fill(color, winter ? 0xFF232B4A : 0xFF8FB8E8);
		java.util.Arrays.fill(depth, -1e9f);

		float margin = scale * 2f;
		for (int x = 0; x < W; x++) {
			for (int z = 0; z < W; z++) {
				float sx = projX(x + 0.5f, z + 0.5f);
				if (sx < -margin || sx > iw + margin) {
					continue;
				}
				for (int y = 0; y < H; y++) {
					int m = get(x, y, z);
					if (m < 0) {
						continue;
					}
					float sy = projY(x + 0.5f, y + 0.5f, z + 0.5f);
					if (sy < -margin || sy > ih + margin) {
						continue;
					}
					if (m >= STAIRS) {
						continue; // drawn as boxes below
					}
					if (open(x, y + 1, z)) {
						face(m == LOG ? LOG_TOP : (m == PUMPKIN ? PUMPKIN_TOP : m), x, y + 1, z, 1, 0, 0, 0, 0, 1,
							0, 1, 0, x, y, z, FULL);
					}
					if (open(x - 1, y, z)) {
						face(m == GRASS ? GRASS_SIDE : m, x, y + 1, z, 0, 0, 1, 0, -1, 0, -1, 0, 0, x, y, z, FULL);
					}
					if (open(x, y, z + 1)) {
						face(m == GRASS ? GRASS_SIDE : m, x, y + 1, z + 1, 1, 0, 0, 0, -1, 0, 0, 0, 1, x, y, z, FULL);
					}
				}
			}
		}
		stairs();
		for (float[] b : boxes) {
			int m = (int) b[6];
			float dx = b[3] - b[0], dy = b[4] - b[1], dz = b[5] - b[2];
			float u = frac(b[0]), w = frac(b[2]), t = (float) Math.ceil(b[4]) - b[4];
			float[] top = {u, w, dx, dz}, west = {w, t, dz, dy}, south = {u, t, dx, dy};
			if (m == POPPY || m == DANDELION || m == TUFT) {
				west = south = FULL;
				top = FULL;
			}
			if (m == LANTERN) { // the lantern texture is a sheet, not a full tile
				top = new float[] {0, 9 / 16f, 6 / 16f, 6 / 16f};
				west = south = new float[] {0, 2 / 16f, 6 / 16f, 7 / 16f};
			}
			face(m, b[0], b[4], b[2], dx, 0, 0, 0, 0, dz, 0, 1, 0, Integer.MIN_VALUE, 0, 0, top);
			face(m, b[0], b[4], b[2], 0, 0, dz, 0, -dy, 0, -1, 0, 0, Integer.MIN_VALUE, 0, 0, west);
			face(m, b[0], b[4], b[5], dx, 0, 0, 0, -dy, 0, 0, 0, 1, Integer.MIN_VALUE, 0, 0, south);
		}

		int[] out = downsample(ss, width, height);
		tiltShift(out, width, height);

		float s = scale / ss;
		List<Effect> list = new ArrayList<>();
		for (float[] e : effects) {
			float ex = projX(e[1], e[3]) / ss, ey = projY(e[1], e[2], e[3]) / ss;
			if (ex > -s && ex < width + s && ey > -s && ey < height + s * 3) {
				list.add(new Effect((int) e[0], ex, ey, e[4] * s));
			}
		}
		float px = originX / ss;
		float py = projY(W / 2f, GROUND, W / 2f) / ss;
		return new Picture(out, width, height, px, py, s, list);
	}

	private static final float[] FULL = {0, 0, 1, 1};

	private static float frac(float f) {
		return f - (float) Math.floor(f);
	}

	private boolean open(int x, int y, int z) {
		int m = get(x, y, z);
		return m < 0 || m >= STAIRS;
	}

	/** Turns every roof block into a real stair shape: a bottom slab plus a half step. */
	private void stairs() {
		for (int x = 0; x < W; x++) {
			for (int z = 0; z < W; z++) {
				for (int y = 0; y < H; y++) {
					int m = get(x, y, z) - STAIRS;
					if (m < 0) {
						continue;
					}
					int side = m & 3, mat = m >= 4 ? SNOW : winter ? DARK : PLANKS;
					box(x, y, z, x + 1, y + 0.5f, z + 1, mat);
					box(x + (side == 0 ? 0.5f : 0), y + 0.5f, z + (side == 2 ? 0.5f : 0),
						x + (side == 1 ? 0.5f : 1), y + 1, z + (side == 3 ? 0.5f : 1), mat);
				}
			}
		}
	}

	private boolean blocked(float x, float y, float z) {
		float px = x, py = y, pz = z;
		for (int i = 0; i < 28; i++) {
			px += SUN[0] * 0.45f;
			py += SUN[1] * 0.45f;
			pz += SUN[2] * 0.45f;
			if (py >= H) {
				return false;
			}
			if (get((int) Math.floor(px), (int) Math.floor(py), (int) Math.floor(pz)) >= 0) {
				return true;
			}
		}
		return false;
	}

	/** Ambient occlusion of one corner of a block face (1 = open). */
	private float corner(int bx, int by, int bz, int nx, int ny, int nz, float cx, float cy, float cz) {
		int ox = bx + nx, oy = by + ny, oz = bz + nz;
		int sx = cx > bx + 0.5f ? 1 : -1, sy = cy > by + 0.5f ? 1 : -1, sz = cz > bz + 0.5f ? 1 : -1;
		int side1, side2, diagonal;
		if (ny != 0) {
			side1 = get(ox + sx, oy, oz);
			side2 = get(ox, oy, oz + sz);
			diagonal = get(ox + sx, oy, oz + sz);
		} else if (nx != 0) {
			side1 = get(ox, oy + sy, oz);
			side2 = get(ox, oy, oz + sz);
			diagonal = get(ox, oy + sy, oz + sz);
		} else {
			side1 = get(ox + sx, oy, oz);
			side2 = get(ox, oy + sy, oz);
			diagonal = get(ox + sx, oy + sy, oz);
		}
		int n = (side1 >= 0 ? 1 : 0) + (side2 >= 0 ? 1 : 0) + (diagonal >= 0 ? 1 : 0);
		return 1f - 0.17f * n;
	}

	/** One rectangle: the texture is mapped onto origin P with edges U and V, normal N. */
	private void face(int material, float ox, float oy, float oz, float ux, float uy, float uz,
			float vx, float vy, float vz, int nx, int ny, int nz, int bx, int by, int bz, float[] uv) {
		float x0 = projX(ox, oz), y0 = projY(ox, oy, oz);
		float ax = projX(ox + ux, oz + uz) - x0, ay = projY(ox + ux, oy + uy, oz + uz) - y0;
		float cx = projX(ox + vx, oz + vz) - x0, cy = projY(ox + vx, oy + vy, oz + vz) - y0;
		float det = ax * cy - ay * cx;
		if (Math.abs(det) < 1e-4f) {
			return;
		}
		int minX = Math.max(0, (int) Math.floor(x0 + Math.min(0, ax) + Math.min(0, cx)));
		int maxX = Math.min(iw, (int) Math.ceil(x0 + Math.max(0, ax) + Math.max(0, cx)));
		int minY = Math.max(0, (int) Math.floor(y0 + Math.min(0, ay) + Math.min(0, cy)));
		int maxY = Math.min(ih, (int) Math.ceil(y0 + Math.max(0, ay) + Math.max(0, cy)));
		if (minX >= maxX || minY >= maxY) {
			return;
		}

		boolean emissive = material == WINDOW || material == GLOW;
		int n = LIGHTMAP;
		float[] lr = new float[n * n], lg = new float[n * n], lb = new float[n * n];
		float facing = Math.max(0f, nx * SUN[0] + ny * SUN[1] + nz * SUN[2]);
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				float u = i / (n - 1f), v = j / (n - 1f);
				// sample just inside the face and just outside the block
				float su = 0.04f + 0.92f * u, sv = 0.04f + 0.92f * v;
				float px = ox + ux * su + vx * sv + nx * 0.05f;
				float py = oy + uy * su + vy * sv + ny * 0.05f;
				float pz = oz + uz * su + vz * sv + nz * 0.05f;
				float sun = facing > 0 && !blocked(px, py, pz) ? facing : 0f;
				float ao = 1f;
				if (bx != Integer.MIN_VALUE) {
					ao = corner(bx, by, bz, nx, ny, nz, ox + ux * u + vx * v, oy + uy * u + vy * v,
						oz + uz * u + vz * v);
				}
				float warm = 0f;
				for (float[] l : lights) {
					float dx = l[0] - px, dy = l[1] - py, dz = l[2] - pz;
					float d2 = dx * dx + dy * dy + dz * dz;
					if (d2 < l[3] * l[3]) {
						float f = 1f - (float) Math.sqrt(d2) / l[3];
						float lambert = Math.max(0.25f, (dx * nx + dy * ny + dz * nz) / (float) Math.sqrt(d2 + 0.01f));
						warm += f * f * l[4] * (0.45f + 0.75f * lambert);
					}
				}
				warm = Math.min(1.25f, warm);
				if (winter) {
					// cool evening sky light + low pink sun + warm lamps
					lr[j * n + i] = (0.36f + 0.50f * sun) * ao + 1.15f * warm;
					lg[j * n + i] = (0.43f + 0.33f * sun) * ao + 0.70f * warm;
					lb[j * n + i] = (0.70f + 0.24f * sun) * ao + 0.30f * warm;
				} else {
					// bright sky light + golden sun; lamps hardly show by day
					lr[j * n + i] = (0.58f + 0.56f * sun) * ao + 0.35f * warm;
					lg[j * n + i] = (0.62f + 0.46f * sun) * ao + 0.22f * warm;
					lb[j * n + i] = (0.70f + 0.26f * sun) * ao + 0.08f * warm;
				}
			}
		}

		float d0 = depthOf(ox, oy, oz);
		float du = depthOf(ox + ux, oy + uy, oz + uz) - d0;
		float dv = depthOf(ox + vx, oy + vy, oz + vz) - d0;
		float fog = Math.max(0f, Math.min(winter ? 0.62f : 0.5f, (-viewD(ox, oz) - 8f) / (winter ? 34f : 42f)));
		int[] tex = textures[material];
		for (int y = minY; y < maxY; y++) {
			float dy = y + 0.5f - y0;
			for (int x = minX; x < maxX; x++) {
				float dx = x + 0.5f - x0;
				float u = (dx * cy - dy * cx) / det;
				float v = (dy * ax - dx * ay) / det;
				if (u < -0.001f || v < -0.001f || u > 1.001f || v > 1.001f) {
					continue;
				}
				float z = d0 + du * u + dv * v;
				int at = y * iw + x;
				if (z <= depth[at]) {
					continue;
				}
				int t = sample(tex, uv[0] + u * uv[2], uv[1] + v * uv[3]);
				if ((t >>> 24) < 26) {
					continue; // see-through pixel of the texture
				}
				depth[at] = z;
				float r = (t >> 16) & 255, g = (t >> 8) & 255, b = t & 255;
				if (emissive) {
					r *= 1.25f;
					g *= 1.12f;
					b *= 0.9f;
				} else {
					float fu = Math.max(0f, Math.min(0.999f, u)) * (n - 1), fv = Math.max(0f, Math.min(0.999f, v)) * (n - 1);
					int i = (int) fu, j = (int) fv;
					float ku = fu - i, kv = fv - j;
					int p = j * n + i;
					r *= bilinear(lr, p, n, ku, kv);
					g *= bilinear(lg, p, n, ku, kv);
					b *= bilinear(lb, p, n, ku, kv);
				}
				float f = emissive ? fog * 0.4f : fog;
				r += ((winter ? 86 : 156) - r) * f;
				g += ((winter ? 88 : 192) - g) * f;
				b += ((winter ? 140 : 232) - b) * f;
				color[at] = 0xFF000000 | (Math.min(255, (int) r) << 16) | (Math.min(255, (int) g) << 8)
					| Math.min(255, (int) b);
			}
		}
	}

	private static float bilinear(float[] m, int p, int n, float u, float v) {
		float a = m[p] + (m[p + 1] - m[p]) * u;
		float b = m[p + n] + (m[p + n + 1] - m[p + n]) * u;
		return a + (b - a) * v;
	}

	/** Nearest pixel, exactly like the game draws its blocks. */
	private static int sample(int[] tex, float u, float v) {
		int x = Math.max(0, Math.min(15, (int) (u * 16f))), y = Math.max(0, Math.min(15, (int) (v * 16f)));
		return tex[y * 16 + x];
	}

	private int[] downsample(int ss, int width, int height) {
		if (ss == 1) {
			return color;
		}
		int[] out = new int[width * height];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				int i = y * 2 * iw + x * 2;
				int a = color[i], b = color[i + 1], c = color[i + iw], d = color[i + iw + 1];
				int r = (((a >> 16) & 255) + ((b >> 16) & 255) + ((c >> 16) & 255) + ((d >> 16) & 255)) >> 2;
				int g = (((a >> 8) & 255) + ((b >> 8) & 255) + ((c >> 8) & 255) + ((d >> 8) & 255)) >> 2;
				int bl = ((a & 255) + (b & 255) + (c & 255) + (d & 255)) >> 2;
				out[y * width + x] = 0xFF000000 | (r << 16) | (g << 8) | bl;
			}
		}
		return out;
	}

	/** Miniature-photo look: sharp around the player, softer towards the top and bottom. */
	private static void tiltShift(int[] p, int w, int h) {
		int max = Math.max(1, h / 480);
		int[] copy = p.clone();
		for (int pass = 0; pass < 2; pass++) {
			for (int y = 0; y < h; y++) {
				float off = Math.max(0f, Math.abs(y / (float) h - 0.6f) - 0.2f) / 0.4f;
				int r = Math.round(Math.min(1f, off) * max);
				if (r == 0) {
					continue;
				}
				// horizontal pass reads p, vertical pass reads the result of the horizontal one
				for (int x = 0; x < w; x++) {
					int cr = 0, cg = 0, cb = 0, n = 0;
					for (int k = -r; k <= r; k++) {
						int xx = pass == 0 ? x + k : x;
						int yy = pass == 0 ? y : y + k;
						if (xx < 0 || xx >= w || yy < 0 || yy >= h) {
							continue;
						}
						int v = (pass == 0 ? p : copy)[yy * w + xx];
						cr += (v >> 16) & 255;
						cg += (v >> 8) & 255;
						cb += v & 255;
						n++;
					}
					int v = 0xFF000000 | ((cr / n) << 16) | ((cg / n) << 8) | (cb / n);
					(pass == 0 ? copy : p)[y * w + x] = v;
				}
			}
		}
	}
}
