package nl.coolmenu;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * A tiny software renderer with a depth buffer for the menu figure. Drawing hundreds of little blocks far to
 * near goes wrong where they overlap; checking the depth of every pixel cannot.
 */
final class CoolRaster {
	/** A parallelogram: corner, two edges, the depth of those three points and a rectangle of the skin. */
	record Face(float x, float y, float z, float ux, float uy, float uz, float vx, float vy, float vz, int u, int v,
			int tw, int th, float light) {
	}

	private CoolRaster() {
	}

	static void render(int[] out, float[] depth, int w, int h, int[] skin, List<Face> faces, float originX,
			float originY, float scale) {
		Arrays.fill(out, 0);
		Arrays.fill(depth, -Float.MAX_VALUE);
		// horizontal bands on all processor cores: every band only touches its own rows
		int bands = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));
		IntStream.range(0, bands).parallel().forEach(band -> band(out, depth, w, band * h / bands,
			(band + 1) * h / bands, skin, faces, originX, originY, scale));
	}

	private static void band(int[] out, float[] depth, int w, int top, int bottom, int[] skin, List<Face> faces,
			float originX, float originY, float scale) {
		for (Face f : faces) {
			float ax = originX + f.x() * scale, ay = originY + f.y() * scale;
			float ux = f.ux() * scale, uy = f.uy() * scale, vx = f.vx() * scale, vy = f.vy() * scale;
			float det = ux * vy - uy * vx;
			if (det <= 0.01f) {
				continue; // faces away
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
					int tu = f.u() + Math.max(0, Math.min(f.tw() - 1, (int) (s * f.tw())));
					int tv = f.v() + Math.max(0, Math.min(f.th() - 1, (int) (t * f.th())));
					int color = skin[tv * 64 + tu];
					if ((color >>> 24) <= 10) {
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
