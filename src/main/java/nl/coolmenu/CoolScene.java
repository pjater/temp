package nl.coolmenu;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import org.joml.Matrix3x2fStack;
import nl.coolmenu.mixin.SpriteContentsAccessor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 3: miniature snowy village at dusk. Every block is a REAL vanilla block: its face textures are taken from
 * the game's own block models (block atlas), nothing is drawn or recoloured by hand except lighting tint.
 *
 * Projection is orthographic, so every cube face is an affine image of its texture. The village is painted
 * once into a single texture; each frame only draws that picture, the lantern items and the sky.
 */
public final class CoolScene {
	private static final int W = 15;
	private static final int Y0 = 2; // grid y offset (y = -2 .. 9)
	private static final int H = 12;
	private static final float PITCH = (float) Math.toRadians(28);

	private static final class Entry {
		int x, y, z;
		BlockState state; // null = lantern
		float r = 1, g = 1, b = 1; // baked light tint
		boolean leaves;
		float key;
	}

	private static BlockState[][][] grid;
	private static final List<Entry> entries = new ArrayList<>();
	private static final List<float[]> lights = new ArrayList<>(); // x,y,z,radius
	private static final Map<BlockState, Sprite[]> sprites = new HashMap<>();
	private static ItemStack lantern;

	private CoolScene() {
	}

	// ------------------------------------------------------------------ build
	private static void set(int x, int y, int z, Block b) {
		set(x, y, z, b.getDefaultState());
	}

	private static void set(int x, int y, int z, BlockState s) {
		if (x >= 0 && x < W && z >= 0 && z < W && y + Y0 >= 0 && y + Y0 < H) {
			grid[x][y + Y0][z] = s;
		}
	}

	private static void box(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					set(x, y, z, b);
				}
			}
		}
	}

	private static void house(int x0, int z0, int wx, int wz, int doorX, int doorZ, int lampA, int lampB) {
		BlockState lamp = Blocks.REDSTONE_LAMP.getDefaultState().with(Properties.LIT, true);
		box(x0, 1, z0, x0 + wx - 1, 3, z0 + wz - 1, Blocks.SPRUCE_PLANKS);
		box(x0, 1, z0, x0 + wx - 1, 1, z0 + wz - 1, Blocks.COBBLESTONE);
		for (int dx : new int[] {0, wx - 1}) {
			for (int dz : new int[] {0, wz - 1}) {
				box(x0 + dx, 1, z0 + dz, x0 + dx, 3, z0 + dz, Blocks.SPRUCE_LOG);
			}
		}
		set(doorX, 2, doorZ, Blocks.DARK_OAK_PLANKS);
		set(doorX, 3, doorZ, Blocks.DARK_OAK_PLANKS);
		set(lampA >> 8, 2, lampA & 0xFF, lamp);
		set(lampB >> 8, 2, lampB & 0xFF, lamp);
		lights.add(new float[] {(lampA >> 8) + .5f, 2.5f, (lampA & 0xFF) + .5f, 3.5f});
		lights.add(new float[] {(lampB >> 8) + .5f, 2.5f, (lampB & 0xFF) + .5f, 3.5f});
		// stepped hip roof, snow on the highest layers
		int ix0 = x0 - 0, iz0 = z0, ix1 = x0 + wx - 1, iz1 = z0 + wz - 1, y = 4;
		while (ix0 <= ix1 && iz0 <= iz1) {
			box(ix0, y, iz0, ix1, y, iz1, Blocks.DARK_OAK_PLANKS);
			ix0++;
			iz0++;
			ix1--;
			iz1--;
			y++;
		}
		for (int x = x0 + 1; x < x0 + wx - 1; x++) {
			for (int z = z0 + 1; z < z0 + wz - 1; z++) {
				for (int yy = 9; yy >= 4; yy--) {
					if (grid[x][yy + Y0][z] != null) {
						set(x, yy + 1, z, Blocks.SNOW_BLOCK);
						break;
					}
				}
			}
		}
	}

	private static void tree(int x, int z, int h) {
		box(x, 1, z, x, h, z, Blocks.SPRUCE_LOG);
		for (int ly = 2; ly <= h + 2; ly++) {
			int r = Math.max(0, Math.min(2, (h + 3 - ly) / 2));
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) {
						continue;
					}
					if (dx == 0 && dz == 0 && ly <= h) {
						continue;
					}
					set(x + dx, ly, z + dz, Blocks.SPRUCE_LEAVES);
				}
			}
		}
		set(x, h + 3, z, Blocks.SNOW_BLOCK);
	}

	private static void lamp(int x, int z) {
		set(x, 1, z, Blocks.STONE_BRICKS);
		lights.add(new float[] {x + .5f, 2.4f, z + .5f, 6f});
		Entry e = new Entry();
		e.x = x;
		e.y = 2;
		e.z = z;
		entries.add(e); // lantern entry (state == null)
	}

	private static void build() {
		grid = new BlockState[W][H][W];
		for (int x = 0; x < W; x++) {
			for (int z = 0; z < W; z++) {
				set(x, -2, z, Blocks.STONE);
				set(x, -1, z, Blocks.DIRT);
				set(x, 0, z, Blocks.SNOW_BLOCK);
			}
		}
		// plaza + cross paths
		box(5, 0, 5, 9, 0, 9, Blocks.STONE_BRICKS);
		for (int i = 0; i < W; i++) {
			if (i < 5 || i > 9) {
				set(i, 0, 7, Blocks.COBBLESTONE);
				set(7, 0, i, Blocks.COBBLESTONE);
			}
		}
		lamp(4, 4);
		lamp(10, 4);
		lamp(4, 10);
		lamp(10, 10);
		// houses (door faces the plaza); lamp coords packed as x<<8|z
		house(1, 0, 5, 4, 3, 3, (1 << 8) | 3, (5 << 8) | 2);
		house(9, 0, 5, 4, 11, 3, (13 << 8) | 2, (9 << 8) | 1);
		house(1, 10, 4, 4, 2, 10, (1 << 8) | 12, (4 << 8) | 11);
		house(10, 11, 4, 4, 11, 11, (13 << 8) | 12, (10 << 8) | 13);
		tree(13, 7, 3);
		tree(0, 7, 4);
		tree(7, 14, 3);
		tree(6, 0, 4);
		tree(14, 14, 3);

		// collect exposed blocks + bake warm lantern light
		for (int x = 0; x < W; x++) {
			for (int y = 0; y < H; y++) {
				for (int z = 0; z < W; z++) {
					BlockState s = grid[x][y][z];
					if (s == null || !exposed(x, y, z)) {
						continue;
					}
					Entry e = new Entry();
					e.x = x;
					e.y = y - Y0;
					e.z = z;
					e.state = s;
					e.leaves = s.getBlock() instanceof LeavesBlock;
					entries.add(e);
				}
			}
		}
		for (Entry e : entries) {
			bake(e);
		}
	}

	private static boolean occluder(int x, int y, int z) {
		if (x < 0 || z < 0 || x >= W || z >= W || y < 0 || y >= H) {
			return false;
		}
		BlockState s = grid[x][y][z];
		return s != null && !(s.getBlock() instanceof LeavesBlock);
	}

	private static boolean exposed(int x, int y, int z) {
		return !occluder(x, y + 1, z) || !occluder(x + 1, y, z) || !occluder(x - 1, y, z)
			|| !occluder(x, y, z + 1) || !occluder(x, y, z - 1);
	}

	/** Dusk blue ambient, blended towards warm orange near lanterns / lit lamps. */
	private static void bake(Entry e) {
		if (e.state == null) {
			return;
		}
		float w = 0f;
		for (float[] l : lights) {
			float dx = e.x + .5f - l[0], dy = e.y + .5f - l[1], dz = e.z + .5f - l[2];
			float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / l[3];
			if (d < 1f) {
				w = Math.max(w, (1f - d) * (1f - d));
			}
		}
		float r = lerp(0.46f, 1.00f, w), g = lerp(0.54f, 0.74f, w), b = lerp(0.80f, 0.42f, w);
		if (e.state.isOf(Blocks.REDSTONE_LAMP)) {
			r = g = b = 1f; // lit lamps glow at full brightness
		}
		if (e.leaves) {
			r *= 0.38f * 1.4f;
			g *= 0.60f * 1.4f; // vanilla spruce foliage tint (0x619961)
			b *= 0.38f * 1.4f;
		}
		e.r = r;
		e.g = g;
		e.b = b;
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	// ------------------------------------------------------------------ textures (from the real block models)
	private static Sprite[] spritesOf(BlockState state) {
		return sprites.computeIfAbsent(state, s -> {
			Sprite[] out = new Sprite[6];
			MinecraftClient mc = MinecraftClient.getInstance();
			// If this line fails to compile on your mappings, swap getParts(...) for addParts(random, list).
			List<BlockModelPart> parts;
			try {
				parts = mc.getBlockRenderManager().getModel(s).getParts(Random.create(42L));
			} catch (NullPointerException notLoadedYet) {
				// block models do not exist yet during the first resource load; null is not cached, so we retry
				return null;
			}
			for (Direction d : Direction.values()) {
				for (BlockModelPart p : parts) {
					List<BakedQuad> quads = p.getQuads(d);
					if (!quads.isEmpty()) {
						out[d.ordinal()] = quads.get(0).sprite();
						break;
					}
				}
			}
			return out;
		});
	}

	// ------------------------------------------------------------------ draw
	private static final int[][] SIDES = { // dir ordinal, nx, nz, origin dx, origin dz, ux, uz
		{Direction.NORTH.ordinal(), 0, -1, 1, 0, -1, 0},
		{Direction.SOUTH.ordinal(), 0, 1, 0, 1, 1, 0},
		{Direction.WEST.ordinal(), -1, 0, 0, 0, 0, 1},
		{Direction.EAST.ordinal(), 1, 0, 1, 1, 0, -1},
	};

	// projection state for the current frame
	private static float S, OX, OY, RX, RZ, NX, NZ, COSP, SINP;

	private static float projX(float x, float z) {
		return OX + ((x - W / 2f) * RX + (z - W / 2f) * RZ) * S;
	}

	private static float projY(float x, float y, float z) {
		float d = (x - W / 2f) * NX + (z - W / 2f) * NZ;
		return OY + (-y * COSP + d * SINP) * S;
	}

	// ------------------------------------------------------------------ baked village image
	private static final Identifier TEXTURE = Identifier.of("coolmenu", "scene/village");
	/** Upper limit for the baked image width; it is pixel art, so more adds cost but no detail. */
	private static final int MAX_IMAGE_W = 1280;
	private static final List<float[]> lanterns = new ArrayList<>(); // x, y, scale in image pixels
	private static int[] pixels;
	private static int imgW, imgH;
	private static Sprite bakedFrom; // changes after a resource reload, which triggers a new bake

	/** Draws sky + village in virtual units; (vw, vh) is the full screen. */
	public static void draw(DrawContext c, float vw, float vh, float parX, float parY) {
		if (grid == null) {
			build();
			lantern = new ItemStack(Items.LANTERN);
		}
		int w = (int) Math.ceil(vw), h = (int) Math.ceil(vh);
		sky(c, w, h, vw, vh);
		sprites.remove(Blocks.STONE.getDefaultState());
		Sprite[] probe = spritesOf(Blocks.STONE.getDefaultState());
		if (probe == null) {
			return; // still loading (mods like rrls show the menu early): only the sky for now
		}

		float res = Math.min(CoolUi.px, MAX_IMAGE_W / vw);
		int iw = Math.max(1, Math.round(vw * res)), ih = Math.max(1, Math.round(vh * res));
		Sprite stone = probe[Direction.UP.ordinal()];
		if (iw != imgW || ih != imgH || stone != bakedFrom) {
			bakeImage(iw, ih, res, vw, vh);
			bakedFrom = stone;
		}

		// cursor parallax: slide the finished picture instead of re-projecting every block
		float px = Float.isNaN(parX) ? 0f : parX;
		float py = Float.isNaN(parY) ? 0f : parY;
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		m.translate(-px * 6f, py * 3f);
		m.scale(1f / res, 1f / res);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0f, 0f, iw, ih, iw, ih);
		for (float[] l : lanterns) {
			float k = l[2];
			m.pushMatrix();
			m.translate(l[0] - 8f * k, l[1] - 8f * k);
			m.scale(k, k);
			c.drawItem(lantern, 0, 0);
			m.popMatrix();
		}
		m.popMatrix();

		// soft dark gradients so the HUD stays readable
		c.fillGradient(0, 0, w, (int) (vh * 0.22f), 0xB0070918, 0x00070918);
		c.fillGradient(0, (int) (vh * 0.70f), w, h, 0x00070918, 0xC0070918);
	}

	/** Paints the whole village once on the CPU, back to front. */
	private static void bakeImage(int iw, int ih, float res, float vw, float vh) {
		sprites.clear();
		lanterns.clear();
		imgW = iw;
		imgH = ih;
		pixels = new int[iw * ih];

		float yaw = (float) Math.toRadians(40.0);
		S = Math.min(vw * 0.88f / 21.3f, vh * 0.95f / 17f) * res;
		RX = (float) Math.cos(yaw);
		RZ = (float) Math.sin(yaw);
		NX = -RZ;
		NZ = RX;
		COSP = (float) Math.cos(PITCH);
		SINP = (float) Math.sin(PITCH);
		OX = iw / 2f;
		OY = ih * 0.60f;

		float kmin = Float.MAX_VALUE, kmax = -Float.MAX_VALUE;
		for (Entry e : entries) {
			float d = (e.x + .5f - W / 2f) * NX + (e.z + .5f - W / 2f) * NZ;
			e.key = d * COSP + (e.y + .5f) * SINP; // larger = closer to the camera
			kmin = Math.min(kmin, e.key);
			kmax = Math.max(kmax, e.key);
		}
		entries.sort(Comparator.comparingDouble(e -> e.key));

		for (Entry e : entries) {
			float fog = (1f - (e.key - kmin) / Math.max(0.001f, kmax - kmin)) * 0.38f; // depth fog towards the back
			if (e.state == null) {
				float cx = projX(e.x + .5f, e.z + .5f), cy = projY(e.x + .5f, e.y + .5f, e.z + .5f);
				glow(cx, cy, S * 2.4f, 0x0CFFB45A);
				glow(cx, cy, S * 1.6f, 0x14FFB45A);
				glow(cx, cy, S * 0.95f, 0x26FFC878);
				lanterns.add(new float[] {cx, cy, S * 1.15f / 16f});
				continue;
			}
			Sprite[] sp = spritesOf(e.state);
			int gy = e.y + Y0;
			Sprite top = sp[Direction.UP.ordinal()];
			if (top != null && !occluder(e.x, gy + 1, e.z)) {
				face(top, e, 1.00f, fog, e.x, e.y + 1, e.z, 1, 0, 0, 0, 0, 1);
			}
			for (int[] sd : SIDES) {
				Sprite spr = sp[sd[0]];
				if (spr == null || sd[1] * NX + sd[2] * NZ <= 0 || occluder(e.x + sd[1], gy, e.z + sd[2])) {
					continue;
				}
				face(spr, e, sd[1] == 0 ? 0.82f : 0.64f, fog, e.x + sd[3], e.y + 1, e.z + sd[4],
					sd[5], 0, sd[6], 0, -1, 0);
			}
		}

		NativeImage img = new NativeImage(iw, ih, true);
		for (int y = 0; y < ih; y++) {
			for (int x = 0; x < iw; x++) {
				img.setColorArgb(x, y, pixels[y * iw + x]);
			}
		}
		// registering under the same id also frees the previous image
		MinecraftClient.getInstance().getTextureManager()
			.registerTexture(TEXTURE, new NativeImageBackedTexture(TEXTURE::toString, img));
		pixels = null;
	}

	/** One cube face: the texture is mapped onto the parallelogram given by origin P and edges U, V. */
	private static void face(Sprite spr, Entry e, float shade, float fog,
			float ox, float oy, float oz, float ux, float uy, float uz, float vx, float vy, float vz) {
		float x0 = projX(ox, oz), y0 = projY(ox, oy, oz);
		float ax = projX(ox + ux, oz + uz) - x0, ay = projY(ox + ux, oy + uy, oz + uz) - y0;
		float bx = projX(ox + vx, oz + vz) - x0, by = projY(ox + vx, oy + vy, oz + vz) - y0;
		float det = ax * by - ay * bx;
		if (Math.abs(det) < 1e-4f) {
			return;
		}
		float r = e.r * shade, g = e.g * shade, b = e.b * shade;
		r = lerp(r, 0.16f, fog);
		g = lerp(g, 0.20f, fog);
		b = lerp(b, 0.40f, fog);
		int mr = clamp(r), mg = clamp(g), mb = clamp(b);

		NativeImage tex = ((SpriteContentsAccessor) (Object) spr.getContents()).coolmenu$getImage();
		int size = tex.getWidth(); // first frame of animated textures is size x size

		int minX = Math.max(0, (int) Math.floor(x0 + Math.min(0, ax) + Math.min(0, bx)));
		int maxX = Math.min(imgW, (int) Math.ceil(x0 + Math.max(0, ax) + Math.max(0, bx)));
		int minY = Math.max(0, (int) Math.floor(y0 + Math.min(0, ay) + Math.min(0, by)));
		int maxY = Math.min(imgH, (int) Math.ceil(y0 + Math.max(0, ay) + Math.max(0, by)));
		for (int y = minY; y < maxY; y++) {
			float dy = y + 0.5f - y0;
			for (int x = minX; x < maxX; x++) {
				float dx = x + 0.5f - x0;
				float u = (dx * by - dy * bx) / det;
				float v = (dy * ax - dx * ay) / det;
				if (u < -0.002f || v < -0.002f || u > 1.002f || v > 1.002f) {
					continue;
				}
				int tx = Math.max(0, Math.min(size - 1, (int) (u * size)));
				int ty = Math.max(0, Math.min(size - 1, (int) (v * size)));
				int t = tex.getColorArgb(tx, ty);
				if ((t >>> 24) < 26) {
					continue; // holes in leaves
				}
				pixels[y * imgW + x] = 0xFF000000
					| ((((t >> 16) & 255) * mr / 255) << 16)
					| ((((t >> 8) & 255) * mg / 255) << 8)
					| ((t & 255) * mb / 255);
			}
		}
	}

	private static int clamp(float v) {
		return Math.max(0, Math.min(255, (int) (v * 255f)));
	}

	/** Warm lantern glow, painted into the image in depth order. */
	private static void glow(float cx, float cy, float r, int color) {
		float sa = (color >>> 24) / 255f;
		for (int y = Math.max(0, (int) (cy - r)); y < Math.min(imgH, (int) (cy + r) + 1); y++) {
			for (int x = Math.max(0, (int) (cx - r)); x < Math.min(imgW, (int) (cx + r) + 1); x++) {
				float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
				if (dx * dx + dy * dy > r * r) {
					continue;
				}
				int d = pixels[y * imgW + x];
				float da = (d >>> 24) / 255f;
				float oa = sa + da * (1f - sa);
				int out = Math.round(oa * 255f) << 24;
				for (int shift = 0; shift <= 16; shift += 8) {
					float col = (((color >> shift) & 255) * sa + ((d >> shift) & 255) * da * (1f - sa)) / oa;
					out |= Math.round(col) << shift;
				}
				pixels[y * imgW + x] = out;
			}
		}
	}

	/** Dusk sky: vertical gradient, a few twinkling stars. Pure colour, no textures. */
	private static void sky(DrawContext c, int w, int h, float vw, float vh) {
		int mid = (int) (vh * 0.55f);
		c.fillGradient(0, 0, w, mid, 0xFF0A0D26, 0xFF3A3166);
		c.fillGradient(0, mid, w, h, 0xFF3A3166, 0xFFB5687A);
		long t = System.currentTimeMillis();
		for (int i = 0; i < 48; i++) {
			float sx = hash(i * 2 + 1) * vw, sy = hash(i * 2 + 2) * vh * 0.4f;
			float tw = 0.55f + 0.45f * (float) Math.sin(t / 700.0 + i * 1.7);
			int a = (int) (200 * tw) << 24;
			c.fill((int) sx, (int) sy, (int) sx + 1, (int) sy + 1, a | 0xFFFFFF);
		}
	}

	private static float hash(int n) {
		long x = n * 0x9E3779B97F4A7C15L;
		x ^= x >>> 29;
		x *= 0xBF58476D1CE4E5B9L;
		x ^= x >>> 32;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}
}
