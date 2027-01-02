package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * "3D Skin Layers": every opaque pixel of the outer skin layer (hat, jacket, sleeves, pants) becomes a small
 * block with sides, in the game and in the menu previews. Pane's own implementation.
 */
public final class PaneSkinLayers {
	public static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;

	/** Corners as x,y,z (four of them) in skin pixels inside the part's box: x right, y up, z to the front. */
	public record Quad(float[] p, float nx, float ny, float nz, int u, int v) {
	}

	private static final Map<String, List<Quad>> CACHE = new HashMap<>();

	private PaneSkinLayers() {
	}

	public static boolean wants(int part) {
		PaneConfig c = PaneConfig.get();
		if (!c.skinLayers) {
			return false;
		}
		return switch (part) {
			case HEAD -> c.layersHat;
			case BODY -> c.layersJacket;
			case RIGHT_ARM, LEFT_ARM -> c.layersSleeves;
			default -> c.layersPants;
		};
	}

	/** The blocks of one part, or null while the skin's pixels cannot be read. */
	public static List<Quad> quads(Identifier skin, int part, boolean slim) {
		float depth = PaneConfig.get().layersDepth;
		String key = skin + "|" + part + "|" + slim + "|" + depth;
		List<Quad> found = CACHE.get(key);
		if (found != null) {
			return found;
		}
		int[] pixels = pixels(skin);
		if (pixels == null) {
			return null;
		}
		if (CACHE.size() > 400) {
			CACHE.clear();
		}
		int w = part == HEAD || part == BODY ? 8 : (part <= LEFT_ARM && slim ? 3 : 4);
		int h = part == HEAD ? 8 : 12;
		int d = part == HEAD ? 8 : 4;
		int u = switch (part) {
			case HEAD -> 32;
			case BODY -> 16;
			case RIGHT_ARM -> 40;
			case LEFT_ARM -> 48;
			default -> 0;
		};
		int v = switch (part) {
			case HEAD -> 0;
			case BODY, RIGHT_ARM, RIGHT_LEG -> 32;
			default -> 48;
		};
		// a little thicker than vanilla's flat layer, so that one disappears inside the blocks
		float t = (part == HEAD ? 0.6f : 0.35f) * depth;
		List<Quad> out = new ArrayList<>();
		face(out, pixels, t, 0, h, d, 1, 0, 0, 0, -1, 0, 0, 0, 1, u + d, v + d, w, h);
		face(out, pixels, t, w, h, 0, -1, 0, 0, 0, -1, 0, 0, 0, -1, u + d + w + d, v + d, w, h);
		face(out, pixels, t, 0, h, 0, 0, 0, 1, 0, -1, 0, -1, 0, 0, u, v + d, d, h);
		face(out, pixels, t, w, h, d, 0, 0, -1, 0, -1, 0, 1, 0, 0, u + d + w, v + d, d, h);
		face(out, pixels, t, 0, h, 0, 1, 0, 0, 0, 0, 1, 0, 1, 0, u + d, v, w, d);
		face(out, pixels, t, 0, 0, d, 1, 0, 0, 0, 0, -1, 0, -1, 0, u + d + w, v, w, d);
		CACHE.put(key, out);
		return out;
	}

	private static boolean solid(int[] px, int x, int y) {
		return (px[y * 64 + x] >>> 24) > 10;
	}

	private static void face(List<Quad> out, int[] px, float t, float ox, float oy, float oz, float ux, float uy,
			float uz, float vx, float vy, float vz, float nx, float ny, float nz, int u, int v, int tw, int th) {
		for (int j = 0; j < th; j++) {
			for (int i = 0; i < tw; i++) {
				if (!solid(px, u + i, v + j)) {
					continue;
				}
				// pixels on the rim reach past the box, so the corners close up
				float e = t - 0.04f; // just inside the neighbouring face, so the two never flicker
				float i0 = i == 0 ? -e : i, i1 = i == tw - 1 ? tw + e : i + 1;
				float j0 = j == 0 ? -e : j, j1 = j == th - 1 ? th + e : j + 1;
				float[][] s = new float[4][];
				float[][] o = new float[4][];
				float[][] at = {{i0, j0}, {i1, j0}, {i1, j1}, {i0, j1}};
				for (int k = 0; k < 4; k++) {
					float a = at[k][0], b = at[k][1];
					s[k] = new float[] {ox + ux * a + vx * b, oy + uy * a + vy * b, oz + uz * a + vz * b};
					o[k] = new float[] {s[k][0] + nx * t, s[k][1] + ny * t, s[k][2] + nz * t};
				}
				add(out, o[0], o[1], o[2], o[3], nx, ny, nz, u + i, v + j);
				if (j == 0 || !solid(px, u + i, v + j - 1)) {
					add(out, s[0], s[1], o[1], o[0], -vx, -vy, -vz, u + i, v + j);
				}
				if (i == tw - 1 || !solid(px, u + i + 1, v + j)) {
					add(out, s[1], s[2], o[2], o[1], ux, uy, uz, u + i, v + j);
				}
				if (j == th - 1 || !solid(px, u + i, v + j + 1)) {
					add(out, s[2], s[3], o[3], o[2], vx, vy, vz, u + i, v + j);
				}
				if (i == 0 || !solid(px, u + i - 1, v + j)) {
					add(out, s[3], s[0], o[0], o[3], -ux, -uy, -uz, u + i, v + j);
				}
			}
		}
	}

	/** Stores the quad wound the same way as the box faces of the menu figure, so back faces can be skipped. */
	private static void add(List<Quad> out, float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz,
			int u, int v) {
		float ex = b[0] - a[0], ey = b[1] - a[1], ez = b[2] - a[2];
		float fx = d[0] - a[0], fy = d[1] - a[1], fz = d[2] - a[2];
		if ((ey * fz - ez * fy) * nx + (ez * fx - ex * fz) * ny + (ex * fy - ey * fx) * nz > 0f) {
			float[] swap = b;
			b = d;
			d = swap;
		}
		out.add(new Quad(new float[] {a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2]},
			nx, ny, nz, u, v));
	}

	private static final Map<Identifier, int[]> PIXELS = new HashMap<>();

	/** The 64x64 colours of a skin, or null while they cannot be read. */
	static int[] pixels(Identifier skin) {
		int[] found = PIXELS.get(skin);
		if (found == null) {
			found = read(skin);
			if (found != null) {
				if (PIXELS.size() > 64) {
					PIXELS.clear();
				}
				PIXELS.put(skin, found);
			}
		}
		return found;
	}

	private static final Map<Identifier, PaneRaster.Tex> IMAGES = new HashMap<>();

	/** Any texture with its size (capes, elytra), or null while it cannot be read. */
	static PaneRaster.Tex image(Identifier id) {
		PaneRaster.Tex found = IMAGES.get(id);
		if (found != null) {
			return found;
		}
		try {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc.getTextureManager().getTexture(id) instanceof NativeImageBackedTexture backed) {
				found = tex(backed.getImage());
			} else {
				Optional<Resource> resource = mc.getResourceManager().getResource(id);
				if (resource.isPresent()) {
					try (InputStream in = resource.get().getInputStream(); NativeImage image = NativeImage.read(in)) {
						found = tex(image);
					}
				}
			}
		} catch (Exception e) {
			return null;
		}
		if (found != null) {
			if (IMAGES.size() > 64) {
				IMAGES.clear();
			}
			IMAGES.put(id, found);
		}
		return found;
	}

	private static PaneRaster.Tex tex(NativeImage image) {
		if (image == null) {
			return null;
		}
		int w = image.getWidth(), h = image.getHeight();
		int[] px = new int[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				px[y * w + x] = image.getColorArgb(x, y);
			}
		}
		return new PaneRaster.Tex(px, w, h);
	}

	private static int[] read(Identifier skin) {
		try {
			MinecraftClient mc = MinecraftClient.getInstance();
			AbstractTexture texture = mc.getTextureManager().getTexture(skin);
			if (texture instanceof NativeImageBackedTexture backed) {
				return copy(backed.getImage());
			}
			Optional<Resource> resource = mc.getResourceManager().getResource(skin);
			if (resource.isEmpty()) {
				return null;
			}
			try (InputStream in = resource.get().getInputStream(); NativeImage image = NativeImage.read(in)) {
				return copy(image);
			}
		} catch (Exception e) {
			return null;
		}
	}

	private static int[] copy(NativeImage image) {
		if (image == null || image.getWidth() != 64 || image.getHeight() != 64) {
			return null;
		}
		int[] px = new int[64 * 64];
		for (int y = 0; y < 64; y++) {
			for (int x = 0; x < 64; x++) {
				px[y * 64 + x] = image.getColorArgb(x, y);
			}
		}
		return px;
	}

	public static final class Feature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
		public Feature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
			super(context);
		}

		@Override
		public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
				PlayerEntityRenderState state, float limbAngle, float limbDistance) {
			PaneConfig cfg = PaneConfig.get();
			double range = cfg.layersDistance;
			if (!cfg.skinLayers || state.invisible || state.skinTextures == null
					|| state.squaredDistanceToCamera > range * range) {
				return;
			}
			Identifier skin = state.skinTextures.body().texturePath();
			boolean slim = state.skinTextures.model() == PlayerSkinType.SLIM;
			PlayerEntityModel m = getContextModel();
			float armX = slim ? -2f : -3f;
			part(matrices, queue, light, skin, slim, HEAD, state.hatVisible, m.head, -4f, 0f, 4f);
			part(matrices, queue, light, skin, slim, BODY, state.jacketVisible, m.body, -4f, 12f, 2f);
			part(matrices, queue, light, skin, slim, RIGHT_ARM, state.rightSleeveVisible, m.rightArm, armX, 10f, 2f);
			part(matrices, queue, light, skin, slim, LEFT_ARM, state.leftSleeveVisible, m.leftArm, -1f, 10f, 2f);
			part(matrices, queue, light, skin, slim, RIGHT_LEG, state.rightPantsLegVisible, m.rightLeg, -2f, 12f, 2f);
			part(matrices, queue, light, skin, slim, LEFT_LEG, state.leftPantsLegVisible, m.leftLeg, -2f, 12f, 2f);
		}

		/** x0, bottom and front map the part's box onto the model, where y points down and the face is at -z. */
		private void part(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier skin,
				boolean slim, int index, boolean shown, ModelPart model, float x0, float bottom, float front) {
			if (!shown || !model.visible || !wants(index)) {
				return;
			}
			List<Quad> quads = quads(skin, index, slim);
			if (quads == null) {
				return;
			}
			matrices.push();
			model.applyTransform(matrices);
			queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(skin), (entry, buffer) -> {
				for (Quad q : quads) {
					float u = (q.u() + 0.5f) / 64f;
					float v = (q.v() + 0.5f) / 64f;
					for (int k = 0; k < 4; k++) {
						buffer.vertex(entry, (x0 + q.p()[k * 3]) / 16f, (bottom - q.p()[k * 3 + 1]) / 16f,
								(front - q.p()[k * 3 + 2]) / 16f)
							.color(0xFFFFFFFF)
							.texture(u, v)
							.overlay(OverlayTexture.DEFAULT_UV)
							.light(light)
							.normal(entry, q.nx(), -q.ny(), -q.nz());
					}
				}
			});
			matrices.pop();
		}
	}
}
