package dev.pane;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A tiny software renderer with a depth buffer for the menu figure. Drawing hundreds of little blocks far to
 * near goes wrong where they overlap; checking the depth of every pixel cannot.
 */
final class PaneRaster {
	/** The pixels of a texture: the skin, a cape or the elytra. */
	record Tex(int[] px, int w, int h) {
	}

	/** tw below zero mirrors the picture; opaque ignores see-through pixels, as the game does for the base skin. */
	record Face(float x, float y, float z, float ux, float uy, float uz, float vx, float vy, float vz, int u, int v,
			int tw, int th, float light, Tex tex, boolean opaque) {
	}

	private PaneRaster() {
	}

	static void render(int[] out, float[] depth, int w, int h, List<Face> faces, float originX,
			float originY, float scale) {
		Arrays.fill(out, 0);
		Arrays.fill(depth, -Float.MAX_VALUE);
		// horizontal bands on all processor cores: every band only touches its own rows
		int bands = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));
		IntStream.range(0, bands).parallel().forEach(band -> band(out, depth, w, band * h / bands,
			(band + 1) * h / bands, faces, originX, originY, scale));
	}

	/** Averages blocks of n by n pixels into one; see-through pixels only make the edge softer. */
	static void shrink(int[] from, int[] to, int w, int h, int n) {
		IntStream.range(0, h).parallel().forEach(y -> {
			for (int x = 0; x < w; x++) {
				int count = 0, r = 0, g = 0, b = 0;
				for (int dy = 0; dy < n; dy++) {
					for (int dx = 0; dx < n; dx++) {
						int p = from[(y * n + dy) * w * n + x * n + dx];
						if (p != 0) {
							count++;
							r += p >> 16 & 255;
							g += p >> 8 & 255;
							b += p & 255;
						}
					}
				}
				to[y * w + x] = count == 0 ? 0
					: (255 * count / (n * n)) << 24 | (r / count) << 16 | (g / count) << 8 | b / count;
			}
		});
	}

	private static void band(int[] out, float[] depth, int w, int top, int bottom, List<Face> faces,
			float originX, float originY, float scale) {
		for (Face f : faces) {
			float ax = originX + f.x() * scale, ay = originY + f.y() * scale;
			float ux = f.ux() * scale, uy = f.uy() * scale, vx = f.vx() * scale, vy = f.vy() * scale;
			float det = ux * vy - uy * vx;
			if (det <= 0.01f) {
				continue;
			}
			int minX = Math.max(0, (int) Math.floor(ax + Math.min(0, ux) + Math.min(0, vx)));
			int maxX = Math.min(w - 1, (int) Math.ceil(ax + Math.max(0, ux) + Math.max(0, vx)));
			int minY = Math.max(top, (int) Math.floor(ay + Math.min(0, uy) + Math.min(0, vy)));
			int maxY = Math.min(bottom - 1, (int) Math.ceil(ay + Math.max(0, uy) + Math.max(0, vy)));
			for (int y = minY; y <= maxY; y++) {
				for (int x = minX; x <= maxX; x++) {
					float dx = x + 0.5f - ax, dy = y + 0.5f - ay;
					float s = (dx * vy - dy * vx) / det;
					float t = (ux * dy - uy * dx) / det;
					// the small margin closes hairline gaps between neighbours
					if (s < -0.002f || s > 1.002f || t < -0.002f || t > 1.002f) {
						continue;
					}
					float z = f.z() + s * f.uz() + t * f.vz();
					int i = y * w + x;
					// the margin stops two surfaces in the same place from speckling through each other
					if (z <= depth[i] + 0.003f) {
						continue;
					}
					int columns = Math.abs(f.tw());
					int column = Math.max(0, Math.min(columns - 1, (int) (s * columns)));
					int tu = f.tw() < 0 ? f.u() - 1 - column : f.u() + column;
					int tv = f.v() + Math.max(0, Math.min(f.th() - 1, (int) (t * f.th())));
					Tex tex = f.tex();
					int color = tex.px()[Math.max(0, Math.min(tex.h() - 1, tv)) * tex.w()
						+ Math.max(0, Math.min(tex.w() - 1, tu))];
					if (!f.opaque() && (color >>> 24) <= 10) {
						continue;
					}
					depth[i] = z;
					int r = (int) (((color >> 16) & 255) * f.light());
					int g = (int) (((color >> 8) & 255) * f.light() * 0.94f);
					int b = (int) ((color & 255) * f.light() * 0.933f);
					out[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
				}
			}
		}
	}
}
