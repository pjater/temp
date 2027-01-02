package dev.pane;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import org.joml.Matrix3x2fStack;
import dev.pane.mixin.SpriteContentsAccessor;

import java.io.InputStream;
import java.util.List;

/**
 * The background of the menus: the miniature village from {@link PaneWorld} (winter or not, see
 * {@link PaneSeason}), textured with the game's own
 * block textures. It is painted once on a background thread; every frame only draws that picture plus the
 * moving things (smoke, fire, lamp flicker, snow or pollen).
 */
public final class PaneScene {
	private static final Identifier TEXTURE = Identifier.of("pane", "scene/village");
	private static final Identifier SOFT = Identifier.of("pane", "scene/soft");
	/** Extra picture around the screen edges, so the cursor parallax never shows a border. */
	private static final float OVER = 9f;
	private static final int MAX_W = 2560;

	private static PaneWorld.Picture picture;
	private static int wantW, wantH;
	private static Sprite wantSprite;
	private static boolean wantWinter;
	/** The season of the picture that is shown now. */
	private static boolean winterShown;
	private static boolean baking;
	private static long shownAt;
	private static boolean softMade;

	/** Where the player's feet are (in the units given to {@link #draw}) and the size of one block. */
	public static float playerX, playerY, block;
	public static boolean ready;

	private PaneScene() {
	}

	private static Sprite sprite(BlockState state, Direction side) {
		List<BlockModelPart> parts;
		try {
			parts = MinecraftClient.getInstance().getBlockRenderManager().getModel(state).getParts(Random.create(42L));
		} catch (NullPointerException notLoadedYet) {
			return null; // block models do not exist yet during the first resource load
		}
		for (BlockModelPart p : parts) {
			List<BakedQuad> quads = p.getQuads(side);
			if (!quads.isEmpty()) {
				return quads.get(0).sprite();
			}
		}
		return null;
	}

	/** One 16x16 texture, pixel for pixel as the game (or the active resource pack) has it. */
	private static int[] texture(BlockState state, Direction side, int tint) {
		int[] out = new int[256];
		Sprite s = sprite(state, side);
		if (s == null) {
			java.util.Arrays.fill(out, 0xFF808080);
			return out;
		}
		NativeImage img = ((SpriteContentsAccessor) (Object) s.getContents()).pane$getImage();
		int size = img.getWidth(); // the first frame of animated textures is size x size
		for (int i = 0; i < 256; i++) {
			out[i] = tint(img.getColorArgb((i % 16) * size / 16, (i / 16) * size / 16), tint);
		}
		return out;
	}

	/**
	 * A 16x16 texture straight from its file, for water, flowers and grass: they have no flat block faces to take
	 * it from. Animated ones give their first frame.
	 */
	private static int[] file(String name, int tint) {
		int[] out = new int[256];
		try (InputStream in = MinecraftClient.getInstance().getResourceManager()
				.getResource(Identifier.of("minecraft", "textures/block/" + name + ".png")).orElseThrow().getInputStream();
				NativeImage img = NativeImage.read(in)) {
			int size = img.getWidth();
			for (int i = 0; i < 256; i++) {
				out[i] = tint(img.getColorArgb((i % 16) * size / 16, (i / 16) * size / 16), tint);
			}
		} catch (Exception e) {
			System.err.println("[Pane] Could not load the texture " + name + ": " + e);
		}
		return out;
	}

	private static int tint(int t, int tint) {
		int r = ((t >> 16) & 255) * ((tint >> 16) & 255) / 255;
		int g = ((t >> 8) & 255) * ((tint >> 8) & 255) / 255;
		int b = (t & 255) * (tint & 255) / 255;
		return (t & 0xFF000000) | (r << 16) | (g << 8) | b;
	}

	/** Water is see-through in the game; in the picture it is solid. */
	private static int[] opaque(int[] t) {
		for (int i = 0; i < t.length; i++) {
			t[i] |= 0xFF000000;
		}
		return t;
	}

	/** Leaves look like "fast graphics": the holes are dark instead of see-through. */
	private static int[] solid(int[] t) {
		for (int i = 0; i < t.length; i++) {
			if ((t[i] >>> 24) < 26) {
				t[i] = 0xFF17261A;
			}
		}
		return t;
	}

	/** A lit window: glass panes in front of glowstone. */
	private static int[] window(int[] light, int[] glass) {
		for (int i = 0; i < 256; i++) {
			if ((glass[i] >>> 24) >= 26) {
				light[i] = glass[i];
			}
		}
		return light;
	}

	private static int[][] textures(boolean winter) {
		int[][] t = new int[PaneWorld.MATERIALS][];
		t[PaneWorld.SNOW] = texture(Blocks.SNOW_BLOCK.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.STONE] = texture(Blocks.STONE.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.COBBLE] = texture(Blocks.COBBLESTONE.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.BRICK] = texture(Blocks.STONE_BRICKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.PLANKS] = texture(Blocks.SPRUCE_PLANKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.DARK] = texture(Blocks.DARK_OAK_PLANKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.LOG] = texture(Blocks.SPRUCE_LOG.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.LOG_TOP] = texture(Blocks.SPRUCE_LOG.getDefaultState(), Direction.UP, 0xFFFFFF);
		// vanilla spruce foliage colour (0x619961) in winter, plains oak the rest of the year
		t[PaneWorld.LEAVES] = winter ? solid(texture(Blocks.SPRUCE_LEAVES.getDefaultState(), Direction.UP, 0x619961))
			: solid(texture(Blocks.OAK_LEAVES.getDefaultState(), Direction.UP, 0x77AB2F));
		// grass and water are grey in the game and get the plains colours
		t[PaneWorld.GRASS] = texture(Blocks.GRASS_BLOCK.getDefaultState(), Direction.UP, 0x91BD59);
		t[PaneWorld.GRASS_SIDE] = texture(Blocks.GRASS_BLOCK.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.DIRT] = texture(Blocks.DIRT.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.WATER] = opaque(file("water_still", 0x3F76E4));
		t[PaneWorld.POPPY] = file("poppy", 0xFFFFFF);
		t[PaneWorld.DANDELION] = file("dandelion", 0xFFFFFF);
		t[PaneWorld.TUFT] = file("short_grass", 0x91BD59);
		t[PaneWorld.WINDOW] = window(texture(Blocks.GLOWSTONE.getDefaultState(), Direction.NORTH, 0xFFFFFF),
			texture(Blocks.GLASS.getDefaultState(), Direction.NORTH, 0xFFFFFF));
		BlockState door = Blocks.SPRUCE_DOOR.getDefaultState();
		t[PaneWorld.DOOR] = texture(door, Direction.DOWN, 0xFFFFFF);
		t[PaneWorld.DOOR_TOP] = texture(door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Direction.UP, 0xFFFFFF);
		t[PaneWorld.LANTERN] = texture(Blocks.LANTERN.getDefaultState(), Direction.DOWN, 0xFFFFFF);
		t[PaneWorld.ICE] = texture(Blocks.PACKED_ICE.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.GLOW] = texture(Blocks.GLOWSTONE.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.HAY] = texture(Blocks.HAY_BLOCK.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.BRICKS] = texture(Blocks.BRICKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[PaneWorld.PUMPKIN] = texture(Blocks.PUMPKIN.getDefaultState(), Direction.SOUTH, 0xFFFFFF);
		t[PaneWorld.PUMPKIN_TOP] = texture(Blocks.PUMPKIN.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.WOOL] = texture(Blocks.RED_WOOL.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[PaneWorld.OAK] = texture(Blocks.OAK_PLANKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		return t;
	}

	private static void bake() {
		MinecraftClient mc = MinecraftClient.getInstance();
		int w = mc.getWindow().getFramebufferWidth(), h = mc.getWindow().getFramebufferHeight();
		if (w <= 0 || h <= 0 || baking) {
			return;
		}
		if (w > MAX_W) {
			h = Math.max(1, Math.round(h * (float) MAX_W / w));
			w = MAX_W;
		}
		Sprite probe = sprite(Blocks.STONE.getDefaultState(), Direction.UP);
		boolean winter = PaneSeason.winter();
		if (probe == null || (w == wantW && h == wantH && probe == wantSprite && winter == wantWinter)) {
			return;
		}
		wantW = w;
		wantH = h;
		wantSprite = probe; // changes after a resource reload, which triggers a new bake
		wantWinter = winter;
		int[][] tex = textures(winter);
		PaneCampfire.load();
		baking = true;
		int iw = w, ih = h;
		Thread t = new Thread(() -> {
			PaneWorld.Picture made = null;
			try {
				made = PaneWorld.render(iw, ih, tex, winter);
			} catch (Throwable e) {
				System.err.println("[Pane] Could not paint the background: " + e);
			}
			PaneWorld.Picture result = made;
			mc.execute(() -> {
				baking = false;
				if (result != null) {
					winterShown = winter;
					upload(result);
				}
			});
		}, "Pane scene");
		t.setDaemon(true);
		t.start();
	}

	private static void upload(PaneWorld.Picture p) {
		NativeImage img = new NativeImage(p.width(), p.height(), true);
		int[] px = p.pixels();
		for (int y = 0; y < p.height(); y++) {
			for (int x = 0; x < p.width(); x++) {
				img.setColorArgb(x, y, px[y * p.width() + x]);
			}
		}
		// registering under the same id also frees the previous image
		MinecraftClient.getInstance().getTextureManager()
			.registerTexture(TEXTURE, new NativeImageBackedTexture(TEXTURE::toString, img));
		if (picture == null) {
			shownAt = System.currentTimeMillis();
		}
		picture = p;
	}

	public static void draw(DrawContext c, float vw, float vh, float parX, float parY) {
		int w = (int) Math.ceil(vw), h = (int) Math.ceil(vh);
		boolean winter = PaneSeason.winter();
		c.fillGradient(0, 0, w, h, winter ? 0xFF1B2142 : 0xFF5C97DD, winter ? 0xFF4A4670 : 0xFFBCDCF8);
		bake();
		PaneWorld.Picture p = picture;
		ready = p != null;
		if (p == null) {
			return;
		}
		float px = Float.isNaN(parX) ? 0f : parX;
		float py = Float.isNaN(parY) ? 0f : parY;
		float s = Math.max((vw + 2 * OVER) / p.width(), (vh + 2 * OVER) / p.height());
		float ox = (vw - p.width() * s) / 2f - px * 6f;
		float oy = (vh - p.height() * s) / 2f - py * 3.5f;
		float fade = PaneAnim.enabled() ? PaneAnim.clamp01((System.currentTimeMillis() - shownAt) / 500f) : 1f;
		int tint = ((int) (255 * fade) << 24) | 0xFFFFFF;

		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		m.translate(ox, oy);
		m.scale(s, s);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0f, 0f, p.width(), p.height(), p.width(), p.height(),
			tint);
		m.popMatrix();

		playerX = ox + p.playerX() * s;
		playerY = oy + p.playerY() * s;
		block = p.block() * s;
		effects(c, p, ox, oy, s);
	}

	private static void effects(DrawContext c, PaneWorld.Picture p, float ox, float oy, float s) {
		boolean anim = PaneAnim.enabled();
		float t = anim ? (System.currentTimeMillis() % 3_600_000L) / 1000f : 0f;
		int i = 0;
		// by day the lamps and the fire light up much less around them
		float glow = winterShown ? 1f : 0.3f;
		for (PaneWorld.Effect e : p.effects()) {
			float x = ox + e.x() * s, y = oy + e.y() * s, size = e.size() * s;
			i++;
			if (e.kind() == PaneWorld.LAMP) {
				float f = 0.85f + 0.15f * (float) Math.sin(t * 3.1 + i * 2.3);
				soft(c, x, y, size * 1.5f, alpha(0xFFB45A, 0.20f * f * glow));
				soft(c, x, y, size * 0.6f, alpha(0xFFE0A0, 0.35f * f * glow));
			} else if (e.kind() == PaneWorld.FIRE) {
				float f = (float) Math.sin(t * 11.0) * 0.5f + (float) Math.sin(t * 17.0 + 1.3) * 0.5f;
				soft(c, x, y - size * 0.3f, size * (2.4f + 0.18f * f), alpha(0xFF8A2A, 0.22f * glow));
				PaneCampfire.draw(c, x, y, size);
			} else {
				for (int k = 0; k < 5; k++) {
					float ph = (t * 0.16f + k * 0.2f + i * 0.13f) % 1f;
					float drift = (float) Math.sin(t * 0.7 + k + i) * size * 0.35f + ph * size * 1.6f;
					soft(c, x + drift, y - ph * size * 5.5f, size * (0.7f + 1.5f * ph),
						alpha(0xC9CCE0, 0.30f * (float) Math.sin(ph * Math.PI)));
				}
			}
		}
	}

	/** What drifts through the air: snow in winter, otherwise a little pollen in the sun. */
	public static void weather(DrawContext c, float vw, float vh) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.particles || !cfg.animations) {
			return;
		}
		double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
		if (!PaneSeason.winter()) {
			pollen(c, vw, vh, t);
			return;
		}
		for (int i = 0; i < 90; i++) {
			float depth = 0.4f + hash(i * 3 + 1) * 0.6f;
			double ph = t * 0.045 * depth + hash(i * 3 + 2);
			float y = (float) (ph - Math.floor(ph)) * (vh + 10f) - 5f;
			float x = hash(i * 3 + 3) * vw + (float) Math.sin(t * 0.8 + i) * 6f * depth;
			soft(c, x, y, 1.1f + 1.6f * depth, alpha(0xFFFFFF, 0.35f + 0.4f * depth));
		}
	}

	private static void pollen(DrawContext c, float vw, float vh, double t) {
		for (int i = 0; i < 28; i++) {
			float depth = 0.4f + hash(i * 3 + 1) * 0.6f;
			// rises slowly and swirls
			double ph = t * 0.012 * depth + hash(i * 3 + 2);
			float up = (float) (ph - Math.floor(ph));
			float x = hash(i * 3 + 3) * vw + (float) Math.sin(t * 0.5 + i * 1.7) * 14f * depth;
			float y = vh * (1f - up) + (float) Math.sin(t * 0.9 + i) * 5f;
			soft(c, x, y, 0.8f + 1.2f * depth, alpha(0xFFF3B0, (0.3f + 0.4f * depth) * (float) Math.sin(up * Math.PI)));
		}
	}

	public static void soft(DrawContext c, float cx, float cy, float radius, int color) {
		if ((color >>> 24) < 3 || radius <= 0f) {
			return;
		}
		if (!softMade) {
			NativeImage img = new NativeImage(64, 64, true);
			for (int y = 0; y < 64; y++) {
				for (int x = 0; x < 64; x++) {
					float d = (float) Math.hypot(x - 31.5f, y - 31.5f) / 31.5f;
					float a = Math.max(0f, 1f - d);
					img.setColorArgb(x, y, ((int) (255 * Math.min(1f, a * 1.6f)) << 24) | 0xFFFFFF);
				}
			}
			MinecraftClient.getInstance().getTextureManager()
				.registerTexture(SOFT, new NativeImageBackedTexture(SOFT::toString, img));
			softMade = true;
		}
		Matrix3x2fStack m = c.getMatrices();
		m.pushMatrix();
		m.translate(cx - radius, cy - radius);
		m.scale(radius / 32f, radius / 32f);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, SOFT, 0, 0, 0f, 0f, 64, 64, 64, 64, color);
		m.popMatrix();
	}

	private static int alpha(int rgb, float a) {
		return (Math.round(255 * PaneAnim.clamp01(a)) << 24) | rgb;
	}

	private static float hash(int n) {
		long x = n * 0x9E3779B97F4A7C15L;
		x ^= x >>> 29;
		x *= 0xBF58476D1CE4E5B9L;
		x ^= x >>> 32;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}
}
