package nl.coolmenu;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Drawing primitives for the custom main menu: anti-aliased rounded rectangles, circles, rings,
 * thin borders and small vector icons. Everything is rasterised in real screen pixels, so a
 * "1px border" stays 1px at every GUI scale and corners stay smooth.
 *
 * The caller sets {@link #px} (real pixels per layout unit) once per frame and
 * {@link #alpha} for fade-ins. All colours go through {@link #a(int)}.
 */
public final class CoolUi {
	// ---- palette (the accent comes from CoolConfig, so it follows the existing theme setting)
	public static final int GLASS = 0xBF14161C;      // rgba(20, 22, 28, 0.75)
	public static final int BORDER = 0x24FFFFFF;     // thin light border
	public static final int FIELD = 0x16FFFFFF;      // slightly lighter inset
	public static final int TEXT = 0xFFF2F4FA;
	public static final int TEXT_DIM = 0xFF9AA3B8;
	public static final int TEXT_FAINT = 0xFF6B7488;
	public static final int GREEN = 0xFF4ADE80;
	public static final int YELLOW = 0xFFFACC15;
	public static final int RED = 0xFFF87171;
	/** Approximate colour of the glass, used to "punch holes" in small icons. */
	public static final int HOLE = 0xFF1B1E27;

	/** Real screen pixels per layout unit (GUI scale * layout scale). Set by the screen every frame. */
	public static float px = 1f;
	/** Global alpha multiplier (intro fade). */
	public static float alpha = 1f;

	private CoolUi() {
	}

	public static int accent() {
		return 0xFF000000 | CoolConfig.get().accentColor();
	}

	public static int a(int color) {
		if (alpha >= 0.999f) {
			return color;
		}
		int al = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, alpha));
		return (al << 24) | (color & 0xFFFFFF);
	}

	/** Same colour with its alpha multiplied by f. */
	public static int fade(int color, float f) {
		int al = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, f)));
		return (al << 24) | (color & 0xFFFFFF);
	}

	// ------------------------------------------------------------------ pixel-space plumbing
	private static void begin(DrawContext c) {
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1f / px, 1f / px);
	}

	private static void end(DrawContext c) {
		c.getMatrices().popMatrix();
	}

	private static void fillPx(DrawContext c, int x1, int y1, int x2, int y2, int color) {
		if (x2 > x1 && y2 > y1) {
			c.fill(x1, y1, x2, y2, color);
		}
	}

	private static void partial(DrawContext c, int x, int py, float cov, int color) {
		int al = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, cov)));
		if (al > 2) {
			c.fill(x, py, x + 1, py + 1, (al << 24) | (color & 0xFFFFFF));
		}
	}

	/** One horizontal run [xa, xb) in a pixel row, with anti-aliased end pixels. */
	private static void span(DrawContext c, int py, float xa, float xb, int color) {
		if (xb - xa <= 0.01f) {
			return;
		}
		int ia = (int) Math.floor(xa);
		int ib = (int) Math.ceil(xb);
		if (ib - ia <= 1) {
			partial(c, ia, py, xb - xa, color);
			return;
		}
		int fa = ia;
		int fb = ib;
		float la = 1f - (xa - ia);
		float lb = 1f - (ib - xb);
		if (la < 0.98f) {
			partial(c, ia, py, la, color);
			fa = ia + 1;
		}
		if (lb < 0.98f) {
			partial(c, ib - 1, py, lb, color);
			fb = ib - 1;
		}
		fillPx(c, fa, py, fb, py + 1, color);
	}

	/** Horizontal inset of a rounded corner for a pixel row whose centre is d pixels from the edge. */
	private static float inset(float d, float r) {
		if (r <= 0f || d >= r) {
			return 0f;
		}
		float t = r - d;
		return r - (float) Math.sqrt(Math.max(0f, r * r - t * t));
	}

	// ------------------------------------------------------------------ rounded rectangles
	/** Filled rounded rectangle (layout units). */
	public static void rrect(DrawContext c, float x, float y, float w, float h, float r, int color) {
		color = a(color);
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) {
			return;
		}
		begin(c);
		int x0 = Math.round(x * px);
		int y0 = Math.round(y * px);
		int x1 = Math.round((x + w) * px);
		int y1 = Math.round((y + h) * px);
		float rad = Math.min(r * px, Math.min(x1 - x0, y1 - y0) / 2f);
		int rows = Math.min((int) Math.ceil(rad), (y1 - y0) / 2);
		for (int i = 0; i < rows; i++) {
			float ins = inset(i + 0.5f, rad);
			span(c, y0 + i, x0 + ins, x1 - ins, color);
			span(c, y1 - 1 - i, x0 + ins, x1 - ins, color);
		}
		fillPx(c, x0, y0 + rows, x1, y1 - rows, color);
		end(c);
	}

	/** Rounded outline of the given thickness in real pixels. */
	public static void rrectBorder(DrawContext c, float x, float y, float w, float h, float r, float thickPx, int color) {
		color = a(color);
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) {
			return;
		}
		begin(c);
		int t = Math.max(1, Math.round(thickPx));
		int x0 = Math.round(x * px);
		int y0 = Math.round(y * px);
		int x1 = Math.round((x + w) * px);
		int y1 = Math.round((y + h) * px);
		float rad = Math.min(r * px, Math.min(x1 - x0, y1 - y0) / 2f);
		float radIn = Math.max(0f, rad - t);
		int rows = Math.min((int) Math.ceil(rad), (y1 - y0) / 2);
		for (int i = 0; i < rows; i++) {
			float ins = inset(i + 0.5f, rad);
			float xa = x0 + ins;
			float xb = x1 - ins;
			if (i < t) {
				span(c, y0 + i, xa, xb, color);
				span(c, y1 - 1 - i, xa, xb, color);
			} else {
				float insIn = t + inset(i + 0.5f - t, radIn);
				span(c, y0 + i, xa, x0 + insIn, color);
				span(c, y0 + i, x1 - insIn, xb, color);
				span(c, y1 - 1 - i, xa, x0 + insIn, color);
				span(c, y1 - 1 - i, x1 - insIn, xb, color);
			}
		}
		fillPx(c, x0, y0 + rows, x0 + t, y1 - rows, color);
		fillPx(c, x1 - t, y0 + rows, x1, y1 - rows, color);
		end(c);
	}

	/** Glass card: translucent dark fill, 1px light border and a faint highlight along the top edge. */
	public static void glass(DrawContext c, float x, float y, float w, float h, float r) {
		glass(c, x, y, w, h, r, GLASS, BORDER);
	}

	public static void glass(DrawContext c, float x, float y, float w, float h, float r, int fill, int border) {
		float t = 1f / px;
		rrectBorder(c, x, y, w, h, r, 1f, border);
		rrect(c, x + t, y + t, w - 2 * t, h - 2 * t, Math.max(0f, r - t), fill);
		if (w > 2 * r + 4) {
			rrect(c, x + r, y + t, w - 2 * r, t, 0f, 0x14FFFFFF);
		}
	}

	// ------------------------------------------------------------------ circles
	/** Filled ellipse. */
	public static void ellipse(DrawContext c, float cx, float cy, float rx, float ry, int color) {
		ring(c, cx, cy, rx, ry, 0f, color);
	}

	public static void disc(DrawContext c, float cx, float cy, float r, int color) {
		ring(c, cx, cy, r, r, 0f, color);
	}

	/** Ellipse outline of the given thickness (layout units); thickness 0 means filled. */
	public static void ring(DrawContext c, float cx, float cy, float rx, float ry, float thick, int color) {
		color = a(color);
		if ((color >>> 24) == 0 || rx <= 0 || ry <= 0) {
			return;
		}
		begin(c);
		float cX = cx * px;
		float cY = cy * px;
		float rX = rx * px;
		float rY = ry * px;
		float tt = thick * px;
		int y0 = (int) Math.floor(cY - rY);
		int y1 = (int) Math.ceil(cY + rY);
		for (int py = y0; py < y1; py++) {
			float dy = py + 0.5f - cY;
			float no = dy / rY;
			if (Math.abs(no) >= 1f) {
				continue;
			}
			float hwo = rX * (float) Math.sqrt(1f - no * no);
			if (tt <= 0f) {
				span(c, py, cX - hwo, cX + hwo, color);
				continue;
			}
			float rxi = rX - tt;
			float ryi = rY - tt;
			float hwi = 0f;
			if (rxi > 0f && ryi > 0f && Math.abs(dy) < ryi) {
				float ni = dy / ryi;
				hwi = rxi * (float) Math.sqrt(1f - ni * ni);
			}
			if (hwi <= 0.01f) {
				span(c, py, cX - hwo, cX + hwo, color);
			} else {
				span(c, py, cX - hwo, cX - hwi, color);
				span(c, py, cX + hwi, cX + hwo, color);
			}
		}
		end(c);
	}

	public static void circleRing(DrawContext c, float cx, float cy, float r, float thick, int color) {
		ring(c, cx, cy, r, r, thick, color);
	}

	/** Straight line made of small squares (use opaque colours). */
	public static void line(DrawContext c, float x1, float y1, float x2, float y2, float thick, int color) {
		color = a(color);
		if ((color >>> 24) == 0) {
			return;
		}
		begin(c);
		float ax = x1 * px;
		float ay = y1 * px;
		float bx = x2 * px;
		float by = y2 * px;
		int t = Math.max(1, Math.round(thick * px));
		int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(bx - ax), Math.abs(by - ay))));
		for (int i = 0; i <= n; i++) {
			float f = i / (float) n;
			int X = Math.round(ax + (bx - ax) * f - t / 2f);
			int Y = Math.round(ay + (by - ay) * f - t / 2f);
			c.fill(X, Y, X + t, Y + t, color);
		}
		end(c);
	}

	// ------------------------------------------------------------------ text
	/** Text at a fractional position, snapped to real pixels. Returns the drawn width in layout units. */
	public static float text(DrawContext c, TextRenderer tr, String s, float x, float y, int color, float scale, boolean bold, boolean shadow) {
		Text t = bold ? Text.literal(s).formatted(Formatting.BOLD) : Text.literal(s);
		float width = tr.getWidth(t) * scale;
		int col = a(color);
		// vanilla treats very low alpha as opaque, so skip nearly invisible text
		if ((col >>> 24) < 8) {
			return width;
		}
		float sx = Math.round(x * px) / px;
		float sy = Math.round(y * px) / px;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(sx, sy);
		c.getMatrices().scale(scale, scale);
		c.drawText(tr, t, 0, 0, col, shadow);
		c.getMatrices().popMatrix();
		return width;
	}

	public static float width(TextRenderer tr, String s, float scale, boolean bold) {
		Text t = bold ? Text.literal(s).formatted(Formatting.BOLD) : Text.literal(s);
		return tr.getWidth(t) * scale;
	}

	// ------------------------------------------------------------------ icons (all centred on cx, cy)
	public static void iconPlus(DrawContext c, float cx, float cy, float s, int color) {
		float t = Math.max(1.2f, s * 0.18f);
		rrect(c, cx - s / 2, cy - t / 2, s, t, t / 2, color);
		rrect(c, cx - t / 2, cy - s / 2, t, s, t / 2, color);
	}

	public static void iconDiscord(DrawContext c, float cx, float cy, int color) {
		rrect(c, cx - 6.5f, cy - 4.5f, 13, 9, 4.2f, color);
		rrect(c, cx - 4.5f, cy + 2.5f, 3, 3, 1.2f, color);
		rrect(c, cx + 1.5f, cy + 2.5f, 3, 3, 1.2f, color);
		disc(c, cx - 2.4f, cy - 0.3f, 1.4f, HOLE);
		disc(c, cx + 2.4f, cy - 0.3f, 1.4f, HOLE);
	}

	public static void iconBell(DrawContext c, float cx, float cy, int color) {
		rrect(c, cx - 4f, cy - 5.5f, 8, 8, 4f, color);
		rrect(c, cx - 5.5f, cy + 1f, 11, 2.2f, 1.1f, color);
		disc(c, cx, cy + 4.6f, 1.5f, color);
		rrect(c, cx - 0.8f, cy - 6.6f, 1.6f, 1.6f, 0.8f, color);
	}

	public static void iconFriends(DrawContext c, float cx, float cy, int color) {
		disc(c, cx - 2.6f, cy - 2.6f, 2.4f, color);
		rrect(c, cx - 6.5f, cy + 0.6f, 8.2f, 5f, 2.6f, color);
		disc(c, cx + 3.6f, cy - 1.8f, 2f, fade(color, 0.7f));
		rrect(c, cx + 1.2f, cy + 1.4f, 6.6f, 4.2f, 2.1f, fade(color, 0.7f));
	}

	public static void iconGear(DrawContext c, float cx, float cy, int color) {
		circleRing(c, cx, cy, 3.4f, 1.9f, color);
		for (int i = 0; i < 8; i++) {
			double ang = i * Math.PI / 4;
			disc(c, cx + (float) Math.cos(ang) * 4.6f, cy + (float) Math.sin(ang) * 4.6f, 1.25f, color);
		}
	}

	public static void iconFullscreen(DrawContext c, float cx, float cy, int color) {
		float h = 5.5f;
		float l = 3.2f;
		float t = 1.4f;
		rrect(c, cx - h, cy - h, l, t, 0.5f, color);
		rrect(c, cx - h, cy - h, t, l, 0.5f, color);
		rrect(c, cx + h - l, cy - h, l, t, 0.5f, color);
		rrect(c, cx + h - t, cy - h, t, l, 0.5f, color);
		rrect(c, cx - h, cy + h - t, l, t, 0.5f, color);
		rrect(c, cx - h, cy + h - l, t, l, 0.5f, color);
		rrect(c, cx + h - l, cy + h - t, l, t, 0.5f, color);
		rrect(c, cx + h - t, cy + h - l, t, l, 0.5f, color);
	}

	public static void iconPower(DrawContext c, float cx, float cy, int color) {
		circleRing(c, cx, cy + 0.6f, 4.6f, 1.5f, color);
		rrect(c, cx - 1.6f, cy - 6.4f, 3.2f, 5.2f, 0f, HOLE);
		rrect(c, cx - 0.8f, cy - 6.2f, 1.6f, 5.6f, 0.8f, color);
	}

	public static void iconCamera(DrawContext c, float cx, float cy, int color) {
		rrect(c, cx - 5.5f, cy - 3.6f, 11, 8f, 2.2f, color);
		rrect(c, cx - 2.4f, cy - 5.2f, 4.8f, 2.4f, 1f, color);
		disc(c, cx, cy + 0.4f, 2.4f, HOLE);
		disc(c, cx, cy + 0.4f, 1.2f, color);
	}

	public static void iconSpeaker(DrawContext c, float cx, float cy, boolean muted, int color) {
		rrect(c, cx - 5.5f, cy - 1.8f, 3f, 3.6f, 0.6f, color);
		rrect(c, cx - 3f, cy - 2.6f, 1.6f, 5.2f, 0f, color);
		rrect(c, cx - 1.6f, cy - 3.6f, 1.6f, 7.2f, 0f, color);
		rrect(c, cx - 0.1f, cy - 4.6f, 1.6f, 9.2f, 0.4f, color);
		if (muted) {
			line(c, cx + 2.4f, cy - 3f, cx + 6.4f, cy + 3f, 1.2f, RED);
			line(c, cx + 6.4f, cy - 3f, cx + 2.4f, cy + 3f, 1.2f, RED);
		} else {
			rrect(c, cx + 2.6f, cy - 2.4f, 1.2f, 4.8f, 0.6f, fade(color, 0.85f));
			rrect(c, cx + 4.6f, cy - 3.8f, 1.2f, 7.6f, 0.6f, fade(color, 0.85f));
		}
	}

	public static void iconNote(DrawContext c, float cx, float cy, int color) {
		disc(c, cx - 2.4f, cy + 3.6f, 2.6f, color);
		rrect(c, cx - 0.2f, cy - 6f, 1.8f, 10f, 0.4f, color);
		rrect(c, cx - 0.2f, cy - 6.2f, 5.6f, 2.6f, 1.2f, color);
	}

	public static void iconPause(DrawContext c, float cx, float cy, int color) {
		rrect(c, cx - 3.4f, cy - 4f, 2.4f, 8f, 0.8f, color);
		rrect(c, cx + 1f, cy - 4f, 2.4f, 8f, 0.8f, color);
	}

	/** Small globe: ring, equator, meridian and two latitude lines. */
	public static void iconGlobe(DrawContext c, float cx, float cy, float r, int color) {
		float t = Math.max(1f, r * 0.11f);
		circleRing(c, cx, cy, r, t, color);
		rrect(c, cx - r, cy - t / 2, 2 * r, t, 0f, color);
		ring(c, cx, cy, r * 0.42f, r, t, color);
		rrect(c, cx - r * 0.86f, cy - r * 0.5f - t / 2, r * 1.72f, t, 0f, fade(color, 0.7f));
		rrect(c, cx - r * 0.86f, cy + r * 0.5f - t / 2, r * 1.72f, t, 0f, fade(color, 0.7f));
	}

	/** Flat grass block for the singleplayer view. */
	public static void iconGrassBlock(DrawContext c, float cx, float cy, float s) {
		float x = cx - s / 2;
		float y = cy - s / 2;
		rrect(c, x, y, s, s, s * 0.16f, 0xFF7A5230);
		rrect(c, x + s * 0.18f, y + s * 0.55f, s * 0.14f, s * 0.14f, 0f, 0xFF5E3E22);
		rrect(c, x + s * 0.62f, y + s * 0.7f, s * 0.16f, s * 0.14f, 0f, 0xFF5E3E22);
		rrect(c, x + s * 0.45f, y + s * 0.5f, s * 0.12f, s * 0.12f, 0f, 0xFF8E6238);
		rrect(c, x, y, s, s * 0.42f, s * 0.16f, 0xFF5DA130);
		rrect(c, x + s * 0.12f, y + s * 0.3f, s * 0.14f, s * 0.2f, s * 0.05f, 0xFF5DA130);
		rrect(c, x + s * 0.58f, y + s * 0.3f, s * 0.16f, s * 0.16f, s * 0.05f, 0xFF5DA130);
	}
}
