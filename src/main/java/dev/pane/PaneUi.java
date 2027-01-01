package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.awt.image.BufferedImage;
import java.util.Arrays;

/**
 * Drawing primitives for the custom main menu: anti-aliased rounded rectangles, circles, rings,
 * thin borders and small vector icons. Everything is rasterised in real screen pixels, so a
 * "1px border" stays 1px at every GUI scale and corners stay smooth.
 *
 * The caller sets {@link #px} (real pixels per layout unit) once per frame and
 * {@link #alpha} for fade-ins. All colours go through {@link #a(int)}.
 */
public final class PaneUi {
	// ---- palette (the accent comes from PaneConfig, so it follows the existing theme setting)
	public static final int GLASS = 0xBF14161C;      // rgba(20, 22, 28, 0.75)
	public static final int BORDER = 0x24FFFFFF;     // thin light border
	public static final int FIELD = 0x16FFFFFF;      // slightly lighter inset
	public static final int TEXT = 0xFFF2F4FA;
	public static final int TEXT_DIM = 0xFF9AA3B8;
	public static final int TEXT_FAINT = 0xFF6B7488;
	public static final int GREEN = 0xFF7DB45C;
	public static final int YELLOW = 0xFFE0B04A;
	public static final int RED = 0xFFCF4E45;
	/** Approximate colour of the glass, used to "punch holes" in small icons. */
	public static final int HOLE = 0xFF1B1E27;

	/** Real screen pixels per layout unit (GUI scale * layout scale). Set by the screen every frame. */
	public static float px = 1f;
	/** Global alpha multiplier (intro fade). */
	public static float alpha = 1f;

	private PaneUi() {
	}

	public static int accent() {
		return 0xFF000000 | PaneConfig.get().accentColor();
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
	private static final java.util.ArrayDeque<Float> outerPx = new java.util.ArrayDeque<>();

	/**
	 * Switches to real screen pixels. The pixel size is read from the current matrix, so shapes stay 1:1
	 * (no jagged resampling) inside hover, intro and layout scaling.
	 */
	private static void begin(DrawContext c) {
		outerPx.push(px);
		c.getMatrices().pushMatrix();
		float gui = (float) net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor();
		float unit = Math.abs(c.getMatrices().m00) * gui;
		boolean straight = c.getMatrices().m01 == 0f && c.getMatrices().m10 == 0f && unit >= 0.01f;
		if (straight) {
			px = unit;
		}
		c.getMatrices().scale(1f / px, 1f / px);
		if (straight) {
			c.getMatrices().m20 = Math.round(c.getMatrices().m20 * gui) / gui;
			c.getMatrices().m21 = Math.round(c.getMatrices().m21 * gui) / gui;
		}
	}

	private static void end(DrawContext c) {
		c.getMatrices().popMatrix();
		px = outerPx.pop();
	}

	private static void fillPx(DrawContext c, int x1, int y1, int x2, int y2, int color) {
		if (x2 > x1 && y2 > y1) {
			if (PaneShapes.target != null) {
				PaneShapes.plot(x1, y1, x2, y2, color);
			} else {
				c.fill(x1, y1, x2, y2, color);
			}
		}
	}

	/** Sub-rows per pixel row, used for vertical anti-aliasing. */
	private static final int SUB = 4;
	private static float[] cov = new float[512];
	/** Intervals [xa, xb) collected for one pixel row. */
	private static final float[] iv = new float[SUB * 4];
	private static int ivCount = 0;

	private static void add(float xa, float xb) {
		if (xb - xa > 0.001f) {
			iv[ivCount * 2] = xa;
			iv[ivCount * 2 + 1] = xb;
			ivCount++;
		}
	}

	private static float[] buffer(int size) {
		if (cov.length < size) {
			cov = new float[size * 2];
		}
		Arrays.fill(cov, 0, size, 0f);
		return cov;
	}

	/** Draws one pixel row from the collected intervals, then clears them. */
	private static void row(DrawContext c, int py, int color) {
		if (ivCount == 0) {
			return;
		}
		float min = Float.MAX_VALUE;
		float max = -Float.MAX_VALUE;
		for (int i = 0; i < ivCount; i++) {
			min = Math.min(min, iv[i * 2]);
			max = Math.max(max, iv[i * 2 + 1]);
		}
		int from = (int) Math.floor(min);
		int size = (int) Math.ceil(max) - from;
		float[] b = buffer(size);
		for (int i = 0; i < ivCount; i++) {
			float xa = iv[i * 2] - from;
			float xb = iv[i * 2 + 1] - from;
			for (int x = (int) xa; x < xb && x < size; x++) {
				b[x] += (Math.min(xb, x + 1) - Math.max(xa, x)) / SUB;
			}
		}
		ivCount = 0;
		emit(c, from, py, size, color);
	}

	/** Fills runs of equal coverage with one quad each. */
	private static void emit(DrawContext c, int from, int py, int size, int color) {
		int base = (color >>> 24) & 0xFF;
		int start = 0;
		int run = 0;
		for (int x = 0; x <= size; x++) {
			int al = x < size ? Math.round(base * Math.min(1f, cov[x])) : 0;
			if (al != run) {
				if (run > 2) {
					fillPx(c, from + start, py, from + x, py + 1, (run << 24) | (color & 0xFFFFFF));
				}
				start = x;
				run = al;
			}
		}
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
		if (rad <= 0f) {
			fillPx(c, x0, y0, x1, y1, color);
		} else {
			int wd = x1 - x0;
			int ht = y1 - y0;
			int tint = color;
			PaneShapes.draw(c, "r:" + wd + ":" + ht + ":" + rad, x0, y0, wd, ht, tint,
				() -> rasterRect(c, wd, ht, rad));
		}
		end(c);
	}

	private static void rasterRect(DrawContext c, int w, int h, float rad) {
		int color = 0xFFFFFFFF;
		int rows = Math.min((int) Math.ceil(rad), h / 2);
		for (int i = 0; i < rows; i++) {
			for (int half = 0; half < 2; half++) {
				for (int q = 0; q < SUB; q++) {
					float ins = inset(i + (q + 0.5f) / SUB, rad);
					add(ins, w - ins);
				}
				row(c, half == 0 ? i : h - 1 - i, color);
			}
		}
		fillPx(c, 0, rows, w, h - rows, color);
	}

	/** Rounded top corners, fading out downwards; rasterised per screen pixel so the corners stay smooth. */
	public static void topFade(DrawContext c, float x, float y, float w, float h, float r, int color) {
		color = a(color);
		if ((color >>> 24) == 0 || w <= 0 || h <= 0) {
			return;
		}
		begin(c);
		int x0 = Math.round(x * px);
		int y0 = Math.round(y * px);
		int wd = Math.round((x + w) * px) - x0;
		int ht = Math.round((y + h) * px) - y0;
		float rad = Math.min(r * px, Math.min(wd / 2f, ht));
		PaneShapes.draw(c, "t:" + wd + ":" + ht + ":" + rad, x0, y0, wd, ht, color, () -> {
			for (int i = 0; i < ht; i++) {
				for (int q = 0; q < SUB; q++) {
					float ins = inset(i + (q + 0.5f) / SUB, rad);
					add(ins, wd - ins);
				}
				int al = Math.round(255f * (1f - (i + 0.5f) / ht));
				row(c, i, (al << 24) | 0xFFFFFF);
			}
		});
		end(c);
	}

	/** Rounded outline of the given thickness in real pixels. */
	/**
	 * The hover of cards and rows: the whole thing swells a few units around its middle with a soft bounce,
	 * and gives a little when pressed. Always close with popHover.
	 */
	static void pushHover(DrawContext c, String id, boolean hot, float x, float y, float w, float h) {
		boolean pressed = hot && org.lwjgl.glfw.GLFW.glfwGetMouseButton(
			net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle(), 0) == 1;
		float s = PaneAnim.spring(("pop." + id).intern(), hot ? (pressed ? 0.25f : 1f) : 0f);
		float k = 1f + 6f * s / Math.max(90f, w);
		swell = k;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x + w / 2f, y + h / 2f);
		c.getMatrices().scale(k, k);
		c.getMatrices().translate(-(x + w / 2f), -(y + h / 2f));
	}

	/** How much the hovered card is swollen right now; text must grow with it instead of picking new font sizes. */
	private static float swell = 1f;

	static void popHover(DrawContext c) {
		swell = 1f;
		c.getMatrices().popMatrix();
	}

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
		int wd = x1 - x0;
		int ht = y1 - y0;
		int tint = color;
		PaneShapes.draw(c, "b:" + wd + ":" + ht + ":" + rad + ":" + t, x0, y0, wd, ht, tint,
			() -> rasterBorder(c, wd, ht, rad, t));
		end(c);
	}

	private static void rasterBorder(DrawContext c, int w, int h, float rad, int t) {
		int color = 0xFFFFFFFF;
		float radIn = Math.max(0f, rad - t);
		int rows = Math.min((int) Math.ceil(rad), h / 2);
		for (int i = 0; i < rows; i++) {
			for (int half = 0; half < 2; half++) {
				for (int q = 0; q < SUB; q++) {
					float d = i + (q + 0.5f) / SUB;
					float ins = inset(d, rad);
					if (d < t) {
						add(ins, w - ins);
					} else {
						float insIn = t + inset(d - t, radIn);
						add(ins, insIn);
						add(w - insIn, w - ins);
					}
				}
				row(c, half == 0 ? i : h - 1 - i, color);
			}
		}
		fillPx(c, 0, rows, t, h - rows, color);
		fillPx(c, w - t, rows, w, h - rows, color);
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
		// quarter-pixel steps keep the number of cached masks small
		float cX = quarter(cx * px);
		float cY = quarter(cy * px);
		float rX = quarter(rx * px);
		float rY = quarter(ry * px);
		float tt = quarter(thick * px);
		int x0 = (int) Math.floor(cX - rX);
		int y0 = (int) Math.floor(cY - rY);
		int wd = (int) Math.ceil(cX + rX) - x0;
		int ht = (int) Math.ceil(cY + rY) - y0;
		float fx = cX - x0;
		float fy = cY - y0;
		int tint = color;
		PaneShapes.draw(c, "o:" + fx + ":" + fy + ":" + rX + ":" + rY + ":" + tt, x0, y0, wd, ht, tint,
			() -> rasterRing(c, fx, fy, rX, rY, tt, ht));
		end(c);
	}

	private static float quarter(float v) {
		return Math.round(v * 4f) / 4f;
	}

	private static void rasterRing(DrawContext c, float cX, float cY, float rX, float rY, float tt, int h) {
		for (int py = 0; py < h; py++) {
			for (int q = 0; q < SUB; q++) {
				float dy = py + (q + 0.5f) / SUB - cY;
				float no = dy / rY;
				if (Math.abs(no) >= 1f) {
					continue;
				}
				float hwo = rX * (float) Math.sqrt(1f - no * no);
				float hwi = 0f;
				float rxi = rX - tt;
				float ryi = rY - tt;
				if (tt > 0f && rxi > 0f && ryi > 0f && Math.abs(dy) < ryi) {
					float ni = dy / ryi;
					hwi = rxi * (float) Math.sqrt(1f - ni * ni);
				}
				if (hwi <= 0.01f) {
					add(cX - hwo, cX + hwo);
				} else {
					add(cX - hwo, cX - hwi);
					add(cX + hwi, cX + hwo);
				}
			}
			row(c, py, 0xFFFFFFFF);
		}
	}

	public static void circleRing(DrawContext c, float cx, float cy, float r, float thick, int color) {
		ring(c, cx, cy, r, r, thick, color);
	}

	/** Anti-aliased straight line with round ends. */
	public static void line(DrawContext c, float x1, float y1, float x2, float y2, float thick, int color) {
		color = a(color);
		if ((color >>> 24) == 0) {
			return;
		}
		begin(c);
		float ax = x1 * px;
		float ay = y1 * px;
		float dx = x2 * px - ax;
		float dy = y2 * px - ay;
		float h = Math.max(1f, thick * px) / 2f;
		float len2 = Math.max(0.0001f, dx * dx + dy * dy);
		int left = (int) Math.floor(Math.min(ax, ax + dx) - h - 1);
		int right = (int) Math.ceil(Math.max(ax, ax + dx) + h + 1);
		int top = (int) Math.floor(Math.min(ay, ay + dy) - h - 1);
		int bottom = (int) Math.ceil(Math.max(ay, ay + dy) + h + 1);
		for (int py = top; py < bottom; py++) {
			float[] b = buffer(right - left);
			for (int x = left; x < right; x++) {
				float ex = x + 0.5f - ax;
				float ey = py + 0.5f - ay;
				float f = Math.max(0f, Math.min(1f, (ex * dx + ey * dy) / len2));
				float dist = (float) Math.hypot(ex - f * dx, ey - f * dy);
				b[x - left] = Math.max(0f, h + 0.5f - dist);
			}
			emit(c, left, py, right - left, color);
		}
		end(c);
	}

	// ------------------------------------------------------------------ text
	/**
	 * Picks the font that was rasterised for this on-screen size (steps of 0.5 pixel per font unit, see
	 * assets/pane/font). Drawing it at exactly that size maps every font pixel to one screen pixel.
	 */
	private static int step(float scale) {
		// never below 1.5 pixel per font unit: smaller text turns into grain in small windows
		return Math.max(3, Math.min(24, Math.round(px * scale * 2f)));
	}

	private static boolean customFont() {
		return PaneConfig.get().enabled && PaneConfig.get().customFont;
	}

	private record TextKey(String s, int step, boolean bold) {
	}

	/** Styled texts are reused between frames instead of being built again for every label. */
	private static final java.util.LinkedHashMap<TextKey, Text> TEXTS = new java.util.LinkedHashMap<>(256, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(java.util.Map.Entry<TextKey, Text> eldest) {
			return size() > 1024;
		}
	};

	private static Text styled(String s, int step, boolean bold) {
		if (!customFont()) {
			return Text.literal(s);
		}
		TextKey key = new TextKey(s, step, bold);
		Text cached = TEXTS.get(key);
		if (cached == null) {
			Identifier font = Identifier.of("pane", (bold ? "semibold_" : "medium_") + step);
			cached = Text.literal(s).setStyle(Style.EMPTY.withFont(new StyleSpriteSource.Font(font)));
			TEXTS.put(key, cached);
		}
		return cached;
	}

	/** Text at a fractional position, snapped to real pixels. Returns the drawn width in layout units. */
	public static float text(DrawContext c, TextRenderer tr, String s, float x, float y, int color, float scale, boolean bold, boolean shadow) {
		// real screen pixels per unit right here, including layout, hover and intro scaling
		float gui = (float) net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor();
		float unit = Math.abs(c.getMatrices().m00) * gui;
		if (unit < 0.01f || c.getMatrices().m01 != 0f) {
			unit = px;
		}
		// the font size comes from the card at rest, so the hover scales the letters evenly
		unit /= swell;
		int step = Math.max(3, Math.min(24, Math.round(unit * scale * 2f)));
		Text t = styled(s, step, bold);
		float exact = customFont() ? step / (2f * unit) : scale;
		float width = tr.getWidth(t) * exact;
		int col = a(color);
		// vanilla treats very low alpha as opaque, so skip nearly invisible text
		if ((col >>> 24) < 8) {
			return width;
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		// snap the final position to whole screen pixels, not just the position inside the panel
		if (swell == 1f) {
			c.getMatrices().m20 = Math.round(c.getMatrices().m20 * gui) / gui;
			c.getMatrices().m21 = Math.round(c.getMatrices().m21 * gui) / gui;
		}
		c.getMatrices().scale(exact, exact);
		c.drawText(tr, t, 0, 0, col, shadow);
		c.getMatrices().popMatrix();
		return width;
	}

	public static float width(TextRenderer tr, String s, float scale, boolean bold) {
		int step = step(scale);
		return tr.getWidth(styled(s, step, bold)) * (customFont() ? step / (2f * px) : scale);
	}

	// ------------------------------------------------------------------ icons (all centred on cx, cy)
	/** A vector icon from PaneIcons by name. */
	static void vector(DrawContext c, String name, float cx, float cy, float size, int color) {
		icon(c, name, cx, cy, size, color);
	}

	/** The one switch of the whole mod, 24 by 13: the knob stretches while it slides. */
	static void toggle(DrawContext c, String id, float x, float y, boolean on) {
		float p = PaneAnim.approach(("toggle." + id).intern(), on ? 1f : 0f, 16f);
		rrect(c, x, y, 24f, 13f, 6.5f, PaneRender.lerp(0xFF3A4052, accent(), p));
		float stretch = (float) Math.sin(p * Math.PI) * 4f;
		rrect(c, x + 1.7f + 11f * p - stretch / 2f, y + 1.7f, 9.6f + stretch, 9.6f, 4.8f, 0xFFFFFFFF);
	}

	public static void iconPlus(DrawContext c, float cx, float cy, float s, int color) {
		float t = Math.max(1.2f, s * 0.18f);
		rrect(c, cx - s / 2, cy - t / 2, s, t, t / 2, color);
		rrect(c, cx - t / 2, cy - s / 2, t, s, t / 2, color);
	}

	/** Extra size for the next icons (hover growth); the icon is rasterised sharp at that size. */
	public static float iconScale = 1f;

	/** Draws one of the vector icons from PaneIcons at exact screen resolution, tinted with color. */
	private static void icon(DrawContext c, String name, float cx, float cy, float size, int color) {
		color = a(color);
		if ((color >>> 24) == 0) {
			return;
		}
		begin(c);
		int s = Math.max(4, Math.round(size * px * iconScale));
		int tint = color;
		PaneShapes.draw(c, "i:" + name + ":" + s, Math.round(cx * px - s / 2f), Math.round(cy * px - s / 2f), s, s, tint, () -> {
			BufferedImage img = PaneIcons.render(name, s);
			for (int y = 0; y < s; y++) {
				for (int x = 0; x < s; x++) {
					PaneShapes.target.setColorArgb(x, y, img.getRGB(x, y));
				}
			}
		});
		end(c);
	}

	public static void iconChat(DrawContext c, float cx, float cy, int color) {
		icon(c, "chat", cx, cy, 13f, color);
	}

	public static void iconBell(DrawContext c, float cx, float cy, int color) {
		icon(c, "bell", cx, cy, 13f, color);
	}

	public static void iconFriends(DrawContext c, float cx, float cy, int color) {
		icon(c, "friends", cx, cy, 14f, color);
	}

	public static void iconGear(DrawContext c, float cx, float cy, int color) {
		icon(c, "gear", cx, cy, 13f, color);
	}

	public static void iconFullscreen(DrawContext c, float cx, float cy, int color) {
		icon(c, "fullscreen", cx, cy, 13f, color);
	}

	public static void iconPower(DrawContext c, float cx, float cy, int color) {
		icon(c, "power", cx, cy, 13f, color);
	}

	public static void iconCamera(DrawContext c, float cx, float cy, int color) {
		icon(c, "camera", cx, cy, 13f, color);
	}

	public static void iconSpeaker(DrawContext c, float cx, float cy, boolean muted, int color) {
		icon(c, muted ? "muted" : "speaker", cx, cy, 13f, color);
	}

	public static void iconNote(DrawContext c, float cx, float cy, int color) {
		icon(c, "note", cx, cy, 15f, color);
	}

	public static void iconPause(DrawContext c, float cx, float cy, int color) {
		icon(c, "pause", cx, cy, 10f, color);
	}

	public static void iconPlay(DrawContext c, float cx, float cy, int color) {
		icon(c, "play", cx, cy, 10f, color);
	}

	public static void iconPerson(DrawContext c, float cx, float cy, float r, int color) {
		icon(c, "person", cx, cy, 2.4f * r, color);
	}

	public static void iconSkip(DrawContext c, float cx, float cy, boolean back, int color) {
		icon(c, back ? "prev" : "next", cx, cy, 9f, color);
	}

	public static void iconGlobe(DrawContext c, float cx, float cy, float r, int color) {
		icon(c, "globe", cx, cy, 2.4f * r, color);
	}
}
