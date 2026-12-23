package nl.coolmenu;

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
import nl.coolmenu.mixin.SpriteContentsAccessor;

import java.util.List;

/**
 * The background of the menus: the miniature village from {@link CoolWorld}, textured with the game's own
 * block textures. It is painted once on a background thread; every frame only draws that picture plus the
 * moving things (smoke, fire, lamp flicker, snow).
 */
public final class CoolScene {
	private static final Identifier TEXTURE = Identifier.of("coolmenu", "scene/village");
	private static final Identifier SOFT = Identifier.of("coolmenu", "scene/soft");
	/** Extra picture around the screen edges, so the cursor parallax never shows a border. */
	private static final float OVER = 9f;
	private static final int MAX_W = 2560;

	private static CoolWorld.Picture picture;
	private static int wantW, wantH;
	private static Sprite wantSprite;
	private static boolean baking;
	private static long shownAt;
	private static boolean softMade;

	/** Where the player's feet are (in the units given to {@link #draw}) and the size of one block. */
	public static float playerX, playerY, block;
	public static boolean ready;

	private CoolScene() {
	}

	// ------------------------------------------------------------------ textures (from the real block models)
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
		NativeImage img = ((SpriteContentsAccessor) (Object) s.getContents()).coolmenu$getImage();
		int size = img.getWidth(); // the first frame of animated textures is size x size
		for (int i = 0; i < 256; i++) {
			int t = img.getColorArgb((i % 16) * size / 16, (i / 16) * size / 16);
			int r = ((t >> 16) & 255) * ((tint >> 16) & 255) / 255;
			int g = ((t >> 8) & 255) * ((tint >> 8) & 255) / 255;
			int b = (t & 255) * (tint & 255) / 255;
			out[i] = (t & 0xFF000000) | (r << 16) | (g << 8) | b;
		}
		return out;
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

	private static int[][] textures() {
		int[][] t = new int[CoolWorld.MATERIALS][];
		t[CoolWorld.SNOW] = texture(Blocks.SNOW_BLOCK.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[CoolWorld.STONE] = texture(Blocks.STONE.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[CoolWorld.COBBLE] = texture(Blocks.COBBLESTONE.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[CoolWorld.BRICK] = texture(Blocks.STONE_BRICKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.PLANKS] = texture(Blocks.SPRUCE_PLANKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.DARK] = texture(Blocks.DARK_OAK_PLANKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.LOG] = texture(Blocks.SPRUCE_LOG.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.LOG_TOP] = texture(Blocks.SPRUCE_LOG.getDefaultState(), Direction.UP, 0xFFFFFF);
		// vanilla spruce foliage colour (0x619961), a little brighter
		t[CoolWorld.LEAVES] = solid(texture(Blocks.SPRUCE_LEAVES.getDefaultState(), Direction.UP, 0x619961));
		t[CoolWorld.WINDOW] = window(texture(Blocks.GLOWSTONE.getDefaultState(), Direction.NORTH, 0xFFFFFF),
			texture(Blocks.GLASS.getDefaultState(), Direction.NORTH, 0xFFFFFF));
		BlockState door = Blocks.SPRUCE_DOOR.getDefaultState();
		t[CoolWorld.DOOR] = texture(door, Direction.DOWN, 0xFFFFFF);
		t[CoolWorld.DOOR_TOP] = texture(door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Direction.UP, 0xFFFFFF);
		t[CoolWorld.LANTERN] = texture(Blocks.LANTERN.getDefaultState(), Direction.DOWN, 0xFFFFFF);
		t[CoolWorld.ICE] = texture(Blocks.PACKED_ICE.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[CoolWorld.GLOW] = texture(Blocks.GLOWSTONE.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.HAY] = texture(Blocks.HAY_BLOCK.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.BRICKS] = texture(Blocks.BRICKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		t[CoolWorld.PUMPKIN] = texture(Blocks.PUMPKIN.getDefaultState(), Direction.SOUTH, 0xFFFFFF);
		t[CoolWorld.PUMPKIN_TOP] = texture(Blocks.PUMPKIN.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[CoolWorld.WOOL] = texture(Blocks.RED_WOOL.getDefaultState(), Direction.UP, 0xFFFFFF);
		t[CoolWorld.OAK] = texture(Blocks.OAK_PLANKS.getDefaultState(), Direction.NORTH, 0xFFFFFF);
		return t;
	}

	// ------------------------------------------------------------------ baking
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
		if (probe == null || (w == wantW && h == wantH && probe == wantSprite)) {
			return;
		}
		wantW = w;
		wantH = h;
		wantSprite = probe; // changes after a resource reload, which triggers a new bake
		int[][] tex = textures();
		baking = true;
		int iw = w, ih = h;
		Thread t = new Thread(() -> {
			CoolWorld.Picture made = null;
			try {
				made = CoolWorld.render(iw, ih, tex);
			} catch (Throwable e) {
				System.err.println("[CoolMenu] Could not paint the background: " + e);
			}
			CoolWorld.Picture result = made;
			mc.execute(() -> {
				baking = false;
				if (result != null) {
					upload(result);
				}
			});
		}, "CoolMenu scene");
		t.setDaemon(true);
		t.start();
	}

	private static void upload(CoolWorld.Picture p) {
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

	// ------------------------------------------------------------------ drawing
	/** Draws the world over the whole screen; (vw, vh) is the screen size in the current drawing units. */
	public static void draw(DrawContext c, float vw, float vh, float parX, float parY) {
		int w = (int) Math.ceil(vw), h = (int) Math.ceil(vh);
		c.fillGradient(0, 0, w, h, 0xFF1B2142, 0xFF4A4670);
		bake();
		CoolWorld.Picture p = picture;
		ready = p != null;
		if (p == null) {
			return;
		}
		float px = Float.isNaN(parX) ? 0f : parX;
		float py = Float.isNaN(parY) ? 0f : parY;
		float s = Math.max((vw + 2 * OVER) / p.width(), (vh + 2 * OVER) / p.height());
		float ox = (vw - p.width() * s) / 2f - px * 6f;
		float oy = (vh - p.height() * s) / 2f - py * 3.5f;
		float fade = CoolAnim.enabled() ? CoolAnim.clamp01((System.currentTimeMillis() - shownAt) / 500f) : 1f;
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

	private static void effects(DrawContext c, CoolWorld.Picture p, float ox, float oy, float s) {
		boolean anim = CoolAnim.enabled();
		float t = anim ? (System.currentTimeMillis() % 3_600_000L) / 1000f : 0f;
		int i = 0;
		for (CoolWorld.Effect e : p.effects()) {
			float x = ox + e.x() * s, y = oy + e.y() * s, size = e.size() * s;
			i++;
			if (e.kind() == CoolWorld.LAMP) {
				float f = 0.85f + 0.15f * (float) Math.sin(t * 3.1 + i * 2.3);
				soft(c, x, y, size * 1.5f, alpha(0xFFB45A, 0.20f * f));
				soft(c, x, y, size * 0.6f, alpha(0xFFE0A0, 0.35f * f));
			} else if (e.kind() == CoolWorld.FIRE) {
				float f = (float) Math.sin(t * 11.0) * 0.5f + (float) Math.sin(t * 17.0 + 1.3) * 0.5f;
				soft(c, x, y, size * (3.6f + 0.25f * f), alpha(0xFF8A2A, 0.22f));
				for (int k = 0; k < 5; k++) {
					float ph = (t * 1.6f + k * 0.2f) % 1f;
					float fx = x + (float) Math.sin(t * 5 + k * 2.1) * size * 0.22f * (1 - ph);
					soft(c, fx, y - ph * size * 1.3f, size * (0.8f - 0.55f * ph),
						alpha(ph < 0.4f ? 0xFFE27A : 0xFF7A20, 0.9f * (1 - ph)));
				}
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

	/** Falling snow over the whole scene (follows the "Particles" toggle). */
	public static void snow(DrawContext c, float vw, float vh) {
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.particles || !cfg.animations) {
			return;
		}
		double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
		for (int i = 0; i < 90; i++) {
			float depth = 0.4f + hash(i * 3 + 1) * 0.6f;
			double ph = t * 0.045 * depth + hash(i * 3 + 2);
			float y = (float) (ph - Math.floor(ph)) * (vh + 10f) - 5f;
			float x = hash(i * 3 + 3) * vw + (float) Math.sin(t * 0.8 + i) * 6f * depth;
			soft(c, x, y, 1.1f + 1.6f * depth, alpha(0xFFFFFF, 0.35f + 0.4f * depth));
		}
	}

	/** A round blob with soft edges, tinted with the given ARGB colour. */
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
		return (Math.round(255 * CoolAnim.clamp01(a)) << 24) | rgb;
	}

	private static float hash(int n) {
		long x = n * 0x9E3779B97F4A7C15L;
		x ^= x >>> 29;
		x *= 0xBF58476D1CE4E5B9L;
		x ^= x >>> 32;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}
}
