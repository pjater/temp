package dev.pane;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Screenshot editor: pen, marker, line, arrow, box, blur, text, crop, rotate, mirror and light/colour
 * sliders, with undo and redo. Save writes over the screenshot; the arrow next to it saves a copy instead.
 */
final class PaneEditorScreen extends PanePanelScreen {
	private enum Tool {
		PEN("Pen"), MARKER("Marker"), LINE("Line"), ARROW("Arrow"), BOX("Box"), BLUR("Blur"), TEXT("Text"), CROP("Crop");

		final String label;

		Tool(String label) {
			this.label = label;
		}
	}

	private static final int[] COLORS = {0xFFEF4444, 0xFFF59E0B, 0xFFFACC15, 0xFF22C55E, 0xFF3B82F6, 0xFF8B5CF6,
		0xFFFFFFFF, 0xFF000000};
	private static final float[] SIZES = {4f, 9f, 18f, 34f};
	private static final String[] ADJUST = {"Brightness", "Contrast", "Colour"};
	/** Memory allowed for undo, in pixels (4 bytes each). */
	private static final long UNDO_PIXELS = 48_000_000L;

	private final PaneViewerScreen viewer;
	private final File source;
	private BufferedImage work;
	private final Deque<BufferedImage> undo = new ArrayDeque<>();
	private final Deque<BufferedImage> redo = new ArrayDeque<>();
	private Tool tool = Tool.PEN;
	private int color = 0;
	private int size = 1;
	/** Brightness, contrast and colour, each -1..1. Applied when drawing and saving, so they stay editable. */
	private final float[] adjust = new float[3];
	private String typed = "";
	private boolean changed;
	private boolean saving;
	private boolean saveMenu;
	private long leaveUntil;
	private String message = "";
	private long messageUntil;

	// preview: the picture at the size it is shown, and the part of it that needs redrawing
	private BufferedImage small;
	private PaneImages.Tex preview;
	private Rectangle dirty;
	private float ix;
	private float iy;
	private float iw = 1f;
	private float ih = 1f;

	// what the held mouse button is doing
	private BufferedImage before;
	private final List<float[]> path = new ArrayList<>();
	private Rectangle drawn;
	private float[] crop;
	private int slider = -1;

	// the picture travels from where you were to its place here, and back again
	private static final float OPEN_MS = 320f;
	private static final float CLOSE_MS = 240f;
	/** Where the picture was when the editor was opened, {x, y, w, h} in GUI pixels; null when unknown. */
	private float[] from;
	/** The main menu when the editor was opened straight from there; null when it came from the viewer. */
	private PaneTitleScreen home;
	/** After saving, the viewer shows the result, also when the editor was opened from the menu. */
	private boolean toViewer;
	private long openedAt;
	private long closedAt;
	private float[] leaveTo;

	PaneEditorScreen(PaneViewerScreen viewer, File source, BufferedImage picture) {
		super(viewer, "Edit screenshot");
		this.viewer = viewer;
		this.source = source;
		this.work = picture;
	}

	PaneEditorScreen from(float[] rect) {
		this.from = rect;
		return this;
	}

	PaneEditorScreen home(PaneTitleScreen menu) {
		this.home = menu;
		return this;
	}

	@Override
	protected void init() {
		if (openedAt == 0L) {
			openedAt = System.currentTimeMillis();
		}
		discardPreview();
	}

	/** 0 = the screen we came from, 1 = the editor. */
	private float progress() {
		if (!PaneAnim.enabled()) {
			return 1f;
		}
		long now = System.currentTimeMillis();
		if (closedAt > 0L) {
			return 1f - PaneAnim.easeOut((now - closedAt) / CLOSE_MS);
		}
		return PaneAnim.easeOut((now - openedAt) / OPEN_MS);
	}

	private boolean moving() {
		return closedAt > 0L || progress() < 0.999f;
	}

	/** Coming from or going back to the main menu, it stays visible behind the editor. */
	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		float t = progress();
		if (t >= 0.999f || home == null || toViewer) {
			super.renderBackground(c, mouseX, mouseY, delta);
			return;
		}
		PaneAnim.settled = true;
		try {
			home.renderBackground(c, -10000, -10000, delta);
			home.render(c, -10000, -10000, delta);
		} finally {
			PaneAnim.settled = false;
		}
		c.createNewRootLayer();
		c.fill(0, 0, this.width, this.height, Math.round(255f * t) << 24 | 0x0C0E13);
	}

	@Override
	public void tick() {
		if (closedAt > 0L && System.currentTimeMillis() - closedAt >= CLOSE_MS) {
			finish();
		}
	}

	@Override
	public void close() {
		if (closedAt > 0L) {
			return;
		}
		if (!PaneAnim.enabled()) {
			finish();
			return;
		}
		leaveTo = home != null && !toViewer ? home.shotRect(source)
			: viewer.pictureRect(work.getWidth() / (float) work.getHeight());
		saveMenu = false;
		closedAt = System.currentTimeMillis();
	}

	private void finish() {
		if (home != null && !toViewer) {
			this.client.setScreen(home);
		} else {
			viewer.arrived();
			this.client.setScreen(viewer);
		}
		PaneAnim.skipIntro();
	}

	@Override
	public void removed() {
		discardPreview();
	}

	private void discardPreview() {
		if (preview != null) {
			preview.close();
			preview = null;
		}
		small = null;
		dirty = null;
	}

	// ================================================================== drawing the screen
	@Override
	protected void content(DrawContext c) {
		float m = 12f;
		float left = m + 52f;
		float right = m + 124f;
		float top = m + 40f;
		float bottom = m + 20f;
		float shown = progress();
		boolean moving = moving();
		if (!moving) {
			picture(c, left, top, vw - left - right, vh - top - bottom, shown);
		}
		PaneUi.alpha = shown;
		// the three panels slide in from their own edge
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, (shown - 1f) * 24f);
		PaneUi.glass(c, m, m, vw - 2f * m, 32f, 11f, 0xFF161A23, 0x24FFFFFF);

		// ---- top bar
		boolean leaving = System.currentTimeMillis() < leaveUntil;
		float by = m + 7f;
		if (leaving) {
			button(c, "edit.back", "Discard?", m + 8f, by, PaneAnim.approach("edit.backw", 50f, 18f), true, this::leave);
		} else {
			PaneAnim.approach("edit.backw", 24f, 18f);
			iconButton(c, "edit.back", BACK, "Back", m + 8f, by, 24f, false, this::leave);
		}
		float bx = m + PaneAnim.approach("edit.backshift", leaving ? 66f : 42f, 18f);
		iconButton(c, "edit.undo", UNDO, "Undo", bx, by, 24f, false, this::undo);
		iconButton(c, "edit.redo", REDO, "Redo", bx + 28f, by, 24f, false, this::redo);
		iconButton(c, "edit.rotate", ROTATE, "Rotate", bx + 62f, by, 24f, false, this::rotate);
		iconButton(c, "edit.flip", MIRROR, "Mirror", bx + 90f, by, 24f, false, this::mirror);
		// Save, with an arrow that offers the other way of saving
		float sx = vw - m - 8f - 74f;
		button(c, "edit.save", saving ? "Saving..." : "Save", sx, by, 54f, true, () -> save(false));
		float unfold = PaneAnim.approach("edit.savemenu", saveMenu ? 1f : 0f, 16f);
		iconButton(c, "edit.savemore", new float[0][], "More ways to save", sx + 56f, by, 18f, true,
			() -> saveMenu = !saveMenu);
		float ax = sx + 65f;
		float ay = by + 9f;
		float point = 2f - 4f * unfold;
		PaneUi.line(c, ax - 3f, ay - point / 2f, ax, ay + point / 2f, 1.2f, PaneUi.TEXT);
		PaneUi.line(c, ax, ay + point / 2f, ax + 3f, ay - point / 2f, 1.2f, PaneUi.TEXT);

		c.getMatrices().popMatrix();
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((shown - 1f) * 30f, 0f);
		PaneUi.glass(c, m, top, 42f, vh - top - m, 11f, 0xFF161A23, 0x24FFFFFF);

		// ---- tools
		Tool[] tools = Tool.values();
		float step = Math.min(21f, (vh - top - m - 9f) / tools.length);
		for (int i = 0; i < tools.length; i++) {
			Tool t = tools[i];
			float[][] icon = switch (t) {
				case PEN -> PENCIL;
				case MARKER -> PanePanelScreen.MARKER;
				case LINE -> PanePanelScreen.LINE;
				case ARROW -> PanePanelScreen.ARROW;
				case BOX -> SQUARE;
				case BLUR -> PanePanelScreen.BLUR;
				case TEXT -> PanePanelScreen.TEXT;
				case CROP -> PanePanelScreen.CROP;
			};
			iconButton(c, "edit.tool." + i, icon, t.label, m + 6f, top + 6f + i * step, 30f, t == tool, () -> {
				tool = t;
				crop = null;
			});
		}

		c.getMatrices().popMatrix();
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - shown) * 30f, 0f);
		PaneUi.glass(c, vw - m - 116f, top, 116f, vh - top - m, 11f, 0xFF161A23, 0x24FFFFFF);

		// ---- colours, thickness and sliders
		float px = vw - m - 108f;
		float pw = 100f;
		for (int i = 0; i < COLORS.length; i++) {
			final int index = i;
			float cx = px + 12f + (i % 4) * (pw - 24f) / 3f;
			float cy = top + 16f + (i / 4) * 22f;
			float hv = area("edit.color." + i, cx - 10f, cy - 10f, 20f, 20f, () -> color = index);
			if (i == color) {
				PaneUi.circleRing(c, cx, cy, 10f, 1.4f, 0xFFFFFFFF);
			}
			PaneUi.disc(c, cx, cy, 7f + hv, COLORS[i]);
		}
		float sy = top + 60f;
		for (int i = 0; i < SIZES.length; i++) {
			final int index = i;
			float cx = px + 12f + i * (pw - 24f) / 3f;
			float hv = area("edit.size." + i, cx - 12f, sy - 10f, 24f, 20f, () -> size = index);
			PaneUi.rrect(c, cx - 11f, sy - 10f, 22f, 20f, 6f,
				i == size ? PaneUi.fade(PaneUi.accent(), 0.6f) : PaneUi.fade(0x30FFFFFF, 0.4f + 0.6f * hv));
			PaneUi.disc(c, cx, sy, 1.5f + i * 1.8f, PaneUi.TEXT);
		}
		float rowY = sy + 20f;
		for (int i = 0; i < ADJUST.length; i++) {
			final int index = i;
			text(c, ADJUST[i], px, rowY, PaneUi.TEXT_DIM, 0.75f);
			String value = Integer.toString(Math.round(adjust[i] * 100f));
			text(c, value, px + pw - textWidth(value, 0.75f), rowY, PaneUi.TEXT_DIM, 0.75f);
			float hv = area("edit.slider." + i, px - 3f, rowY + 8f, pw + 6f, 12f, () -> {
				slider = index;
				slide();
			});
			PaneUi.rrect(c, px, rowY + 13f, pw, 2.5f, 1.2f, 0x2EFFFFFF);
			float knob = px + pw * (adjust[i] + 1f) / 2f;
			PaneUi.rrect(c, Math.min(knob, px + pw / 2f), rowY + 13f, Math.abs(knob - px - pw / 2f), 2.5f, 1.2f, PaneUi.accent());
			PaneUi.disc(c, knob, rowY + 14.2f, 3f + hv, 0xFFFFFFFF);
			rowY += 23f;
		}
		button(c, "edit.reset", "Reset colours", px, rowY + 2f, pw, false, () -> {
			adjust[0] = adjust[1] = adjust[2] = 0f;
			dirty = null;
			refreshAll();
		});

		// ---- hint line
		String hint;
		if (System.currentTimeMillis() < messageUntil) {
			hint = message;
		} else if (tool == Tool.TEXT) {
			hint = typed.isEmpty() ? "Type your text, then click on the picture" : "Text: " + typed + "_";
		} else if (tool == Tool.CROP) {
			hint = "Drag a rectangle to keep that part";
		} else if (tool == Tool.BLUR) {
			hint = "Drag over names or chat to hide them";
		} else {
			hint = "Save replaces this screenshot. Use the arrow to keep the original";
		}
		c.getMatrices().popMatrix();
		centered(c, hint, left + (vw - left - right) / 2f, vh - m - 11f, PaneUi.TEXT_DIM, 0.85f);
		PaneUi.alpha = 1f;
		if (moving) {
			// on its way, the picture lies over the panels
			picture(c, left, top, vw - left - right, vh - top - bottom, shown);
		}

		// last, so it lies on top of everything
		float out = PaneAnim.approach("edit.savemenu", saveMenu ? 1f : 0f, 16f);
		if (saveMenu) {
			area("edit.savemenu.away", 0f, 0f, vw, vh, () -> saveMenu = false);
		}
		if (out > 0.02f) {
			float mw = 104f;
			float mx0 = vw - m - 8f - mw;
			float y0 = m + 36f - (1f - out) * 10f;
			PaneUi.alpha = out;
			PaneUi.glass(c, mx0, y0, mw, 26f, 9f, 0xFA151821, 0x38FFFFFF);
			button(c, "edit.savecopy", "Save as a copy", mx0 + 4f, y0 + 4f, mw - 8f, false, () -> {
				// while it fades away it is only a picture
				if (saveMenu) {
					saveMenu = false;
					save(true);
				}
			});
			PaneUi.alpha = 1f;
		}
	}

	private void picture(DrawContext c, float x, float y, float w, float h, float t) {
		float fit = Math.min(w / work.getWidth(), h / work.getHeight());
		iw = work.getWidth() * fit;
		ih = work.getHeight() * fit;
		ix = x + (w - iw) / 2f;
		iy = y + (h - ih) / 2f;
		int pw = Math.max(1, Math.min(work.getWidth(), Math.round(iw * PaneUi.px)));
		int ph = Math.max(1, Math.min(work.getHeight(), Math.round(ih * PaneUi.px)));
		if (preview == null || preview.w != pw || preview.h != ph) {
			discardPreview();
			preview = new PaneImages.Tex(pw, ph);
			small = PaneImages.scale(work, pw, ph);
			paintPreview(new Rectangle(0, 0, pw, ph));
		} else if (dirty != null) {
			updatePreview(dirty);
			dirty = null;
		}
		if (moving()) {
			float[] other = closedAt > 0L ? leaveTo : from;
			float alpha = 1f;
			float[] small;
			if (other != null) {
				small = new float[] {other[0] / k, other[1] / k, other[2] / k, other[3] / k};
			} else {
				// nowhere to come from or go to: shrink a little and fade
				small = new float[] {ix + iw * 0.06f, iy + ih * 0.06f, iw * 0.88f, ih * 0.88f};
				alpha = t;
			}
			PaneUi.alpha = alpha;
			preview.draw(c, small[0] + (ix - small[0]) * t, small[1] + (iy - small[1]) * t,
				small[2] + (iw - small[2]) * t, small[3] + (ih - small[3]) * t);
			PaneUi.alpha = 1f;
			return;
		}
		preview.draw(c, ix, iy, iw, ih);
		if (tool == Tool.CROP && crop != null) {
			float x0 = ix + Math.min(crop[0], crop[2]) / work.getWidth() * iw;
			float y0 = iy + Math.min(crop[1], crop[3]) / work.getHeight() * ih;
			float x1 = ix + Math.max(crop[0], crop[2]) / work.getWidth() * iw;
			float y1 = iy + Math.max(crop[1], crop[3]) / work.getHeight() * ih;
			int shade = 0x99000000;
			PaneUi.rrect(c, ix, iy, iw, y0 - iy, 0f, shade);
			PaneUi.rrect(c, ix, y1, iw, iy + ih - y1, 0f, shade);
			PaneUi.rrect(c, ix, y0, x0 - ix, y1 - y0, 0f, shade);
			PaneUi.rrect(c, x1, y0, ix + iw - x1, y1 - y0, 0f, shade);
			PaneUi.rrectBorder(c, x0, y0, x1 - x0, y1 - y0, 0f, 1.5f, 0xFFFFFFFF);
		}
	}

	/** Redraws the part of the preview that shows this rectangle of the full picture. */
	private void updatePreview(Rectangle r) {
		double sx = (double) small.getWidth() / work.getWidth();
		double sy = (double) small.getHeight() / work.getHeight();
		int x0 = Math.max(0, (int) Math.floor(r.x * sx) - 1);
		int y0 = Math.max(0, (int) Math.floor(r.y * sy) - 1);
		int x1 = Math.min(small.getWidth(), (int) Math.ceil((r.x + r.width) * sx) + 1);
		int y1 = Math.min(small.getHeight(), (int) Math.ceil((r.y + r.height) * sy) + 1);
		if (x1 <= x0 || y1 <= y0) {
			return;
		}
		Graphics2D g = small.createGraphics();
		g.setClip(x0, y0, x1 - x0, y1 - y0);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setComposite(AlphaComposite.Src);
		g.drawImage(work, 0, 0, small.getWidth(), small.getHeight(), null);
		g.dispose();
		paintPreview(new Rectangle(x0, y0, x1 - x0, y1 - y0));
	}

	private void paintPreview(Rectangle r) {
		int[] row = new int[r.width];
		for (int y = r.y; y < r.y + r.height; y++) {
			small.getRGB(r.x, y, r.width, 1, row, 0, r.width);
			adjust(row);
			for (int x = 0; x < r.width; x++) {
				preview.set(r.x + x, y, row[x]);
			}
		}
		preview.upload();
	}

	/** After the sliders moved: same pixels, new light and colour. */
	private void refreshAll() {
		if (preview != null) {
			paintPreview(new Rectangle(0, 0, preview.w, preview.h));
		}
	}

	private void adjust(int[] pixels) {
		if (adjust[0] == 0f && adjust[1] == 0f && adjust[2] == 0f) {
			return;
		}
		float light = adjust[0] * 100f;
		float contrast = 1f + adjust[1];
		float colour = 1f + adjust[2];
		for (int i = 0; i < pixels.length; i++) {
			int p = pixels[i];
			float r = (((p >> 16) & 255) - 128) * contrast + 128 + light;
			float g = (((p >> 8) & 255) - 128) * contrast + 128 + light;
			float b = ((p & 255) - 128) * contrast + 128 + light;
			float grey = 0.299f * r + 0.587f * g + 0.114f * b;
			pixels[i] = (p & 0xFF000000) | (channel(grey + (r - grey) * colour) << 16)
				| (channel(grey + (g - grey) * colour) << 8) | channel(grey + (b - grey) * colour);
		}
	}

	private static int channel(float v) {
		return v <= 0f ? 0 : v >= 255f ? 255 : Math.round(v);
	}

	// ================================================================== editing
	private float[] imagePoint() {
		return new float[] {
			Math.max(0f, Math.min(work.getWidth(), (mx - ix) / iw * work.getWidth())),
			Math.max(0f, Math.min(work.getHeight(), (my - iy) / ih * work.getHeight()))};
	}

	/** Thickness in picture pixels, so it looks the same on every screenshot size. */
	private float thickness() {
		return Math.max(1f, SIZES[size] * Math.max(work.getWidth(), work.getHeight()) / 1920f);
	}

	private void remember() {
		undo.push(PaneImages.copy(work));
		redo.clear();
		trim();
		changed = true;
	}

	private void trim() {
		long pixels = (long) work.getWidth() * work.getHeight();
		int keep = (int) Math.max(3, Math.min(30, UNDO_PIXELS / Math.max(1, pixels)));
		while (undo.size() > keep) {
			undo.removeLast();
		}
	}

	private void undo() {
		if (!undo.isEmpty() && before == null) {
			redo.push(work);
			replace(undo.pop());
		}
	}

	private void redo() {
		if (!redo.isEmpty() && before == null) {
			undo.push(work);
			replace(redo.pop());
		}
	}

	private void replace(BufferedImage next) {
		work = next;
		crop = null;
		changed = true;
		discardPreview();
	}

	private void rotate() {
		remember();
		BufferedImage out = new BufferedImage(work.getHeight(), work.getWidth(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.translate(work.getHeight(), 0);
		g.rotate(Math.PI / 2);
		g.drawImage(work, 0, 0, null);
		g.dispose();
		replace(out);
	}

	private void mirror() {
		remember();
		BufferedImage out = new BufferedImage(work.getWidth(), work.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.drawImage(work, work.getWidth(), 0, -work.getWidth(), work.getHeight(), null);
		g.dispose();
		replace(out);
	}

	private void applyCrop() {
		int x0 = Math.round(Math.min(crop[0], crop[2]));
		int y0 = Math.round(Math.min(crop[1], crop[3]));
		int w = Math.min(work.getWidth() - x0, Math.round(Math.abs(crop[2] - crop[0])));
		int h = Math.min(work.getHeight() - y0, Math.round(Math.abs(crop[3] - crop[1])));
		crop = null;
		if (w < 8 || h < 8) {
			return;
		}
		remember();
		replace(PaneImages.copy(work.getSubimage(x0, y0, w, h)));
	}

	/**
	 * Draws the stroke or shape being made. The picture from before the press is put back first, so a shape
	 * follows the mouse and a see-through marker does not stack on itself.
	 */
	private void stroke() {
		Graphics2D g = work.createGraphics();
		if (drawn != null) {
			g.setComposite(AlphaComposite.Src);
			g.drawImage(before, drawn.x, drawn.y, drawn.x + drawn.width, drawn.y + drawn.height,
				drawn.x, drawn.y, drawn.x + drawn.width, drawn.y + drawn.height, null);
			g.setComposite(AlphaComposite.SrcOver);
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		float t = tool == Tool.MARKER ? thickness() * 2.6f : thickness();
		float[] a = path.get(0);
		float[] b = path.get(path.size() - 1);
		float x0 = a[0], y0 = a[1], x1 = a[0], y1 = a[1];
		for (float[] p : path) {
			x0 = Math.min(x0, p[0]);
			y0 = Math.min(y0, p[1]);
			x1 = Math.max(x1, p[0]);
			y1 = Math.max(y1, p[1]);
		}
		Color paint = new Color(COLORS[color], true);
		g.setColor(tool == Tool.MARKER ? new Color(paint.getRed(), paint.getGreen(), paint.getBlue(), 100) : paint);
		g.setStroke(new BasicStroke(t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		float pad = t + 2f;
		switch (tool) {
			case PEN, MARKER -> {
				Path2D.Float line = new Path2D.Float();
				line.moveTo(a[0], a[1]);
				for (float[] p : path) {
					line.lineTo(p[0], p[1]);
				}
				g.draw(line);
			}
			case LINE -> g.drawLine(Math.round(a[0]), Math.round(a[1]), Math.round(b[0]), Math.round(b[1]));
			case ARROW -> {
				double angle = Math.atan2(b[1] - a[1], b[0] - a[0]);
				float head = t * 3.5f;
				pad = head + t;
				// the shaft stops inside the head, so the tip stays sharp
				g.drawLine(Math.round(a[0]), Math.round(a[1]),
					Math.round(b[0] - (float) Math.cos(angle) * head * 0.6f),
					Math.round(b[1] - (float) Math.sin(angle) * head * 0.6f));
				Path2D.Float tip = new Path2D.Float();
				tip.moveTo(b[0], b[1]);
				tip.lineTo(b[0] - head * Math.cos(angle - 0.5), b[1] - head * Math.sin(angle - 0.5));
				tip.lineTo(b[0] - head * Math.cos(angle + 0.5), b[1] - head * Math.sin(angle + 0.5));
				tip.closePath();
				g.fill(tip);
			}
			case BOX -> g.drawRect(Math.round(x0), Math.round(y0), Math.round(x1 - x0), Math.round(y1 - y0));
			default -> {
			}
		}
		g.dispose();
		if (tool == Tool.BLUR) {
			// only the two corners count for a rectangle, not the way the mouse took
			x0 = Math.min(a[0], b[0]);
			y0 = Math.min(a[1], b[1]);
			x1 = Math.max(a[0], b[0]);
			y1 = Math.max(a[1], b[1]);
			pixelate(Math.round(x0), Math.round(y0), Math.round(x1), Math.round(y1));
			pad = 1f;
		}
		Rectangle now = new Rectangle((int) Math.floor(x0 - pad), (int) Math.floor(y0 - pad),
			(int) Math.ceil(x1 - x0 + 2 * pad) + 1, (int) Math.ceil(y1 - y0 + 2 * pad) + 1)
			.intersection(new Rectangle(0, 0, work.getWidth(), work.getHeight()));
		Rectangle redraw = drawn == null ? now : drawn.union(now);
		dirty = dirty == null ? redraw : dirty.union(redraw);
		drawn = now;
	}

	/** Big blocks of the average colour: nothing in it can be read any more. */
	private void pixelate(int x0, int y0, int x1, int y1) {
		int block = Math.max(8, Math.round(thickness() * 1.6f));
		for (int y = y0; y < y1; y += block) {
			for (int x = x0; x < x1; x += block) {
				int w = Math.min(block, x1 - x);
				int h = Math.min(block, y1 - y);
				int[] px = work.getRGB(x, y, w, h, null, 0, w);
				long r = 0, g = 0, b = 0;
				for (int p : px) {
					r += (p >> 16) & 255;
					g += (p >> 8) & 255;
					b += p & 255;
				}
				int average = 0xFF000000 | (int) (r / px.length) << 16 | (int) (g / px.length) << 8
					| (int) (b / px.length);
				java.util.Arrays.fill(px, average);
				work.setRGB(x, y, w, h, px, 0, w);
			}
		}
	}

	private void stamp(float[] at) {
		if (typed.isBlank()) {
			say("Type your text first");
			return;
		}
		remember();
		Graphics2D g = work.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		try {
			float height = Math.max(12f, thickness() * 4.5f);
			g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.round(height)));
			int shadow = Math.max(1, Math.round(height / 16f));
			g.setColor((COLORS[color] & 0xFFFFFF) == 0 ? Color.WHITE : Color.BLACK);
			g.drawString(typed, at[0] + shadow, at[1] + shadow);
			g.setColor(new Color(COLORS[color], true));
			g.drawString(typed, at[0], at[1]);
		} catch (Throwable t) {
			System.err.println("[Pane] Could not draw text: " + t);
			say("Text is not available on this PC");
		}
		g.dispose();
		dirty = new Rectangle(0, 0, work.getWidth(), work.getHeight());
	}

	private void slide() {
		float pw = 100f;
		float px = vw - 12f - 108f;
		float v = PaneAnim.clamp01((mx - px) / pw) * 2f - 1f;
		// snaps to the middle, so "unchanged" is easy to find
		if (Math.abs(v) < 0.06f) {
			v = 0f;
		}
		if (v != adjust[slider]) {
			adjust[slider] = v;
			PaneSound.slide((v + 1f) / 2f);
			changed = true;
			refreshAll();
		}
	}

	private void say(String text) {
		message = text;
		messageUntil = System.currentTimeMillis() + 3000L;
	}

	private void save(boolean copy) {
		if (saving || before != null) {
			return;
		}
		saving = true;
		saveMenu = false;
		BufferedImage out = PaneImages.copy(work);
		int[] row = new int[out.getWidth()];
		for (int y = 0; y < out.getHeight(); y++) {
			out.getRGB(0, y, row.length, 1, row, 0, row.length);
			adjust(row);
			out.setRGB(0, y, row.length, 1, row, 0, row.length);
		}
		File file = source;
		if (copy) {
			String name = source.getName().replaceAll("(?i)\\.png$", "").replaceAll("_edit\\d*$", "");
			file = new File(source.getParentFile(), name + "_edit.png");
			for (int i = 2; file.exists(); i++) {
				file = new File(source.getParentFile(), name + "_edit" + i + ".png");
			}
		}
		File target = file;
		Thread t = new Thread(() -> {
			boolean ok = false;
			try {
				// written next to it first, so a failed save never damages the screenshot
				File part = new File(target.getPath() + ".part");
				ok = ImageIO.write(out, "png", part);
				if (ok) {
					Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (Exception e) {
				System.err.println("[Pane] Could not save the picture: " + e);
			}
			boolean saved = ok;
			this.client.execute(() -> {
				saving = false;
				if (!saved) {
					say("Could not save the picture");
					return;
				}
				changed = false;
				if (this.client.currentScreen == this) {
					toViewer = true;
					viewer.show(target, copy ? "Saved as " + target.getName() : "Saved");
					close();
				}
			});
		}, "Pane save picture");
		t.setDaemon(true);
		t.start();
	}

	/** Asks once more when there are unsaved changes. */
	private void leave() {
		if (changed && System.currentTimeMillis() >= leaveUntil) {
			leaveUntil = System.currentTimeMillis() + 3000L;
			say("Not saved yet. Press again to discard.");
			return;
		}
		close();
	}

	// ================================================================== input
	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (moving()) {
			return true;
		}
		if (press(click)) {
			return true;
		}
		if (click.button() != 0 || saving || !over(ix, iy, iw, ih)) {
			return super.mouseClicked(click, doubled);
		}
		float[] at = imagePoint();
		if (tool == Tool.TEXT) {
			stamp(at);
		} else if (tool == Tool.CROP) {
			crop = new float[] {at[0], at[1], at[0], at[1]};
		} else {
			before = PaneImages.copy(work);
			path.clear();
			path.add(at);
			drawn = null;
			stroke();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		mx = (float) click.x() / k;
		my = (float) click.y() / k;
		if (slider >= 0) {
			slide();
		} else if (crop != null && tool == Tool.CROP) {
			float[] at = imagePoint();
			crop[2] = at[0];
			crop[3] = at[1];
		} else if (before != null) {
			path.add(imagePoint());
			stroke();
		} else {
			return super.mouseDragged(click, deltaX, deltaY);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		slider = -1;
		if (crop != null && tool == Tool.CROP) {
			applyCrop();
		}
		if (before != null) {
			// a click without moving draws a dot with the pen, but no empty shape
			boolean counts = path.size() > 1 || tool == Tool.PEN || tool == Tool.MARKER;
			if (counts) {
				undo.push(before);
				redo.clear();
				trim();
				changed = true;
			} else {
				work = before;
				discardPreview();
			}
			before = null;
			drawn = null;
			path.clear();
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (tool == Tool.TEXT && input.isValidChar() && typed.length() < 60) {
			typed += input.asString();
			return true;
		}
		return super.charTyped(input);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (closedAt > 0L) {
			return true;
		}
		if (input.isEscape()) {
			leave();
			return true;
		}
		if (input.hasCtrl()) {
			switch (input.key()) {
				case GLFW.GLFW_KEY_Z -> undo();
				case GLFW.GLFW_KEY_Y -> redo();
				case GLFW.GLFW_KEY_S -> save(false);
				default -> {
					return super.keyPressed(input);
				}
			}
			return true;
		}
		if (tool == Tool.TEXT && input.key() == GLFW.GLFW_KEY_BACKSPACE) {
			if (!typed.isEmpty()) {
				typed = typed.substring(0, typed.offsetByCodePoints(typed.length(), -1));
			}
			return true;
		}
		return super.keyPressed(input);
	}
}
