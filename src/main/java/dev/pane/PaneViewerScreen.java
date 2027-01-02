package dev.pane;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Screenshot viewer inside the game: the picture large, zoom with the wheel, drag to pan, arrows or the
 * strip at the bottom for the others, and buttons to edit or delete.
 */
final class PaneViewerScreen extends PanePanelScreen {
	private final List<File> files = new ArrayList<>();
	private File current;
	private int index;

	// the loaded picture: full size, plus a copy made for the screen so it is sharp when not zoomed
	private BufferedImage picture;
	private PaneImages.Tex full;
	private PaneImages.Tex fitted;
	private File loading;
	/** When the picture on screen appeared, and from which side. */
	private long shownAt;
	private int side;
	private boolean failed;

	private float zoom = 1f;
	private float panX;
	private float panY;
	private boolean panning;
	private long confirmUntil;
	private String message = "";
	private long messageUntil;
	/** Where the picture is shown, for zooming around the cursor. */
	private float viewX;
	private float viewY;
	private float viewW = 1f;
	private float viewH = 1f;

	// the picture grows out of its thumbnail, and goes back into it when you leave
	private static final float OPEN_MS = 320f;
	private static final float CLOSE_MS = 240f;
	/** The thumbnail that was clicked, {x, y, w, h} in GUI pixels; null when there is none. */
	private float[] from;
	private long openedAt;
	private long closedAt;
	/** Where the picture was drawn last, in GUI pixels. */
	private float[] drawn;
	private float[] leaveFrom;
	private float[] leaveTo;
	private File measured;
	private float aspect = 16f / 9f;

	PaneViewerScreen from(float[] rect) {
		this.from = rect;
		return this;
	}

	PaneViewerScreen(Screen parent, File start) {
		super(parent, "Screenshots");
		this.current = start;
	}

	/** Where a picture of this shape sits when it is not zoomed, in GUI pixels; null before the first frame. */
	float[] pictureRect(float shape) {
		if (viewW <= 1f) {
			return null;
		}
		float w = Math.min(viewW, viewH * shape);
		float h = w / shape;
		return new float[] {(viewX + (viewW - w) / 2f) * k, (viewY + (viewH - h) / 2f) * k, w * k, h * k};
	}

	/** Coming back from the editor: the opening animation must not play again. */
	void arrived() {
		if (openedAt == 0L) {
			openedAt = 1L;
		}
	}

	@Override
	protected void init() {
		if (openedAt == 0L) {
			openedAt = System.currentTimeMillis();
		}
		files.clear();
		files.addAll(PaneShots.list());
		index = current == null ? 0 : Math.max(0, files.indexOf(current));
		open(index);
	}

	/** Used by the editor to show the copy it just saved. */
	void show(File file, String note) {
		current = file;
		message = note;
		messageUntil = System.currentTimeMillis() + 3000L;
	}

	private void open(int i) {
		side = Integer.compare(i, index);
		if (files.isEmpty()) {
			current = null;
			release();
			return;
		}
		index = Math.floorMod(i, files.size());
		File file = files.get(index);
		if (file.equals(current) && (picture != null || file.equals(loading))) {
			return;
		}
		current = file;
		confirmUntil = 0L;
		zoom = 1f;
		panX = 0f;
		panY = 0f;
		release();
		load(file);
	}

	private void load(File file) {
		loading = file;
		failed = false;
		Thread t = new Thread(() -> {
			BufferedImage read = null;
			try {
				read = PaneImages.read(file);
			} catch (Throwable e) {
				System.err.println("[Pane] Could not open a screenshot: " + e);
			}
			BufferedImage result = read;
			this.client.execute(() -> {
				if (!file.equals(loading) || this.client.currentScreen != this) {
					return;
				}
				picture = result;
				shownAt = System.currentTimeMillis();
				failed = result == null;
				loading = null;
			});
		}, "Pane viewer");
		t.setDaemon(true);
		t.start();
	}

	private void release() {
		if (full != null) {
			full.close();
			full = null;
		}
		if (fitted != null) {
			fitted.close();
			fitted = null;
		}
		picture = null;
		loading = null;
	}

	@Override
	public void removed() {
		release();
	}

	/** 0 = the menu we came from, 1 = the viewer. */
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

	/** The menu stays visible behind the viewer while it opens or closes. */
	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		float t = progress();
		if (t >= 0.999f || !(parent instanceof PaneTitleScreen)) {
			super.renderBackground(c, mouseX, mouseY, delta);
			return;
		}
		PaneAnim.settled = true;
		try {
			parent.renderBackground(c, -10000, -10000, delta);
			parent.render(c, -10000, -10000, delta);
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
		if (!PaneAnim.enabled() || !(parent instanceof PaneTitleScreen menu) || drawn == null) {
			finish();
			return;
		}
		leaveFrom = drawn;
		leaveTo = current == null ? null : menu.shotRect(current);
		closedAt = System.currentTimeMillis();
	}

	private void finish() {
		this.client.setScreen(parent);
		PaneAnim.skipIntro();
	}

	/** Width / height of a PNG, read from its header only. */
	private float aspectOf(File file) {
		if (!file.equals(measured)) {
			measured = file;
			aspect = 16f / 9f;
			try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
				in.skipBytes(16);
				int w = in.readInt();
				int h = in.readInt();
				if (w > 0 && h > 0) {
					aspect = w / (float) h;
				}
			} catch (java.io.IOException ignored) {
			}
		}
		return aspect;
	}

	private void flying(DrawContext c, float t) {
		float a = aspectOf(current);
		float tw = Math.min(viewW, viewH * a);
		float th = tw / a;
		float[] big = closedAt > 0L ? new float[] {leaveFrom[0] / k, leaveFrom[1] / k, leaveFrom[2] / k, leaveFrom[3] / k}
			: new float[] {viewX + (viewW - tw) / 2f, viewY + (viewH - th) / 2f, tw, th};
		float[] card = closedAt > 0L ? leaveTo : from;
		float[] small;
		float alpha = 1f;
		if (card != null) {
			small = new float[] {card[0] / k, card[1] / k, card[2] / k, card[3] / k};
		} else {
			small = new float[] {big[0] + big[2] * 0.06f, big[1] + big[3] * 0.06f, big[2] * 0.88f, big[3] * 0.88f};
			alpha = t;
		}
		float x = small[0] + (big[0] - small[0]) * t;
		float y = small[1] + (big[1] - small[1]) * t;
		float w = small[2] + (big[2] - small[2]) * t;
		float h = small[3] + (big[3] - small[3]) * t;
		PaneUi.alpha = alpha;
		PaneImages.Tex ready = picture == null ? null
			: fitted(Math.max(1, Math.round(tw * PaneUi.px)), Math.max(1, Math.round(th * PaneUi.px)));
		if (ready != null) {
			ready.draw(c, x, y, w, h);
		} else if (!PaneShots.drawLast(c, current, x, y, w, h)) {
			PaneUi.rrect(c, x, y, w, h, 6f, 0xFF2A3044);
		}
		PaneUi.alpha = 1f;
		drawn = new float[] {x * k, y * k, w * k, h * k};
	}

	private BufferedImage sized;
	private BufferedImage sizedFrom;
	private boolean sizing;

	/**
	 * A copy of the picture at exactly the size it is shown at, made in the background so no frame of an
	 * animation is lost to it. Until it is there this gives the previous one, or null.
	 */
	private PaneImages.Tex fitted(int w, int h) {
		BufferedImage source = picture;
		int fw = Math.max(1, Math.min(source.getWidth(), w));
		int fh = Math.max(1, Math.min(source.getHeight(), h));
		if (fitted != null && Math.abs(fitted.w - fw) <= 1 && Math.abs(fitted.h - fh) <= 1) {
			return fitted;
		}
		if (sized != null && sizedFrom == source && Math.abs(sized.getWidth() - fw) <= 1
				&& Math.abs(sized.getHeight() - fh) <= 1) {
			if (fitted != null) {
				fitted.close();
			}
			fitted = PaneImages.texture(sized);
			sized = null;
			return fitted;
		}
		if (!sizing) {
			sizing = true;
			Thread t = new Thread(() -> {
				BufferedImage made = PaneImages.scale(source, fw, fh);
				this.client.execute(() -> {
					sized = made;
					sizedFrom = source;
					sizing = false;
				});
			}, "Pane viewer size");
			t.setDaemon(true);
			t.start();
		}
		return fitted;
	}

	@Override
	protected void content(DrawContext c) {
		float m = 14f;
		float barH = 32f;
		float stripH = files.size() > 1 ? 44f : 0f;
		float stageY = 12f + barH + 8f;
		float stageH = vh - stageY - 12f - (stripH > 0f ? stripH + 8f : 0f);
		viewX = m + 8f;
		viewY = stageY + 8f;
		viewW = vw - 2f * m - 16f;
		viewH = stageH - 16f;

		float t = progress();
		boolean moving = t < 0.999f || closedAt > 0L;
		PaneUi.alpha = t;
		PaneUi.glass(c, m, stageY, vw - 2f * m, stageH, 12f, 0xFF12151D, 0x1CFFFFFF);
		PaneUi.alpha = 1f;
		if (current == null) {
			centered(c, "No screenshots yet. Press F2 in a world to take one.", vw / 2f, vh / 2f - 4f, PaneUi.TEXT_DIM, 1f);
		} else if (moving) {
			flying(c, t);
		} else if (failed) {
			centered(c, "This picture could not be opened", vw / 2f, vh / 2f - 4f, PaneUi.TEXT_DIM, 1f);
		} else if (picture != null) {
			drawPicture(c, viewX, viewY, viewW, viewH);
		} else {
			// the thumbnail stands in until the full picture has loaded
			float a = aspectOf(current);
			float tw = Math.min(viewW, viewH * a);
			if (side != 0 || !PaneShots.drawLast(c, current, viewX + (viewW - tw) / 2f, viewY + (viewH - tw / a) / 2f,
					tw, tw / a)) {
				centered(c, "Loading...", vw / 2f, vh / 2f - 4f, PaneUi.TEXT_DIM, 1f);
			}
		}
		PaneUi.alpha = t;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, (t - 1f) * 24f);

		// ---- top bar
		PaneUi.glass(c, m, 12f, vw - 2f * m, barH, 11f, 0xFF161A23, 0x24FFFFFF);
		float by = 12f + 7f;
		iconButton(c, "view.back", BACK, "Back", m + 8f, by, 26f, false, this::close);
		if (current != null) {
			String info = (index + 1) + " / " + files.size()
				+ (picture != null ? "   " + picture.getWidth() + " x " + picture.getHeight() : "")
				+ (zoom > 1.01f ? "   " + Math.round(zoom * 100) + "%" : "");
			String name = current.getName();
			if (textWidth(name, 0.9f) > vw - 260f) {
				name = name.substring(0, Math.min(name.length(), 16)) + "...";
			}
			text(c, name, m + 42f, 18f, PaneUi.TEXT, 0.9f);
			text(c, info, m + 42f, 30f, PaneUi.TEXT_DIM, 0.72f);
			boolean sure = System.currentTimeMillis() < confirmUntil;
			// asking "Sure?" needs words, and a little more room
			float shift = PaneAnim.approach("view.shift", sure ? 18f : 0f, 18f);
			float right = vw - m - 8f;
			if (sure) {
				float sw = PaneAnim.approach("view.surew", 44f, 18f);
				button(c, "view.delete", "Sure?", right - sw, by, sw, true, this::delete);
			} else {
				PaneAnim.approach("view.surew", 26f, 18f);
				iconButton(c, "view.delete", TRASH, "Delete", right - 26f, by, 26f, false, this::delete);
			}
			iconButton(c, "view.folder", FOLDER, "Open folder", right - 58f - shift, by, 26f, false,
				() -> Util.getOperatingSystem().open(PaneShots.folder()));
			iconButton(c, "view.open", OPEN, "Open file", right - 90f - shift, by, 26f, false,
				() -> Util.getOperatingSystem().open(current));
			if (picture != null) {
				iconButton(c, "view.edit", PENCIL, "Edit", right - 130f - shift, by, 32f, true, this::edit);
			}
		}

		c.getMatrices().popMatrix();
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, (1f - t) * 24f);

		if (files.size() > 1) {
			arrow(c, "view.prev", viewX + 2f, viewY + viewH / 2f - 16f, -1);
			arrow(c, "view.next", viewX + viewW - 22f, viewY + viewH / 2f - 16f, 1);
			float cellW = 56f;
			float cellH = cellW * 9f / 16f;
			int shown = Math.max(1, Math.min(files.size(), (int) ((vw - 2f * m - 12f) / (cellW + 5f))));
			int first = Math.max(0, Math.min(files.size() - shown, index - shown / 2));
			float stripW = shown * (cellW + 5f) - 5f + 14f;
			float stripY = vh - 12f - stripH;
			PaneUi.glass(c, (vw - stripW) / 2f, stripY, stripW, stripH, 11f, 0xFF161A23, 0x24FFFFFF);
			float x = (vw - stripW) / 2f + 7f;
			for (int i = first; i < first + shown; i++) {
				final int pick = i;
				float y = stripY + (stripH - cellH) / 2f;
				float hv = area("view.strip." + i, x, y, cellW, cellH, () -> open(pick));
				PaneShots.draw(c, files.get(i), x, y, cellW, cellH, 5f);
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 5f, i == index ? 2f : 1f,
					i == index ? PaneUi.accent() : PaneUi.fade(0xFFFFFFFF, 0.12f + 0.6f * hv));
				x += cellW + 5f;
			}
		}
		if (System.currentTimeMillis() < messageUntil) {
			float w = textWidth(message, 0.85f) + 20f;
			PaneUi.glass(c, (vw - w) / 2f, viewY + 4f, w, 16f, 8f, 0xF0151821, 0x30FFFFFF);
			centered(c, message, vw / 2f, viewY + 8f, PaneUi.TEXT, 0.85f);
		}
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	private void drawPicture(DrawContext c, float x, float y, float w, float h) {
		float fit = Math.min(w / picture.getWidth(), h / picture.getHeight());
		float dw = picture.getWidth() * fit * zoom;
		float dh = picture.getHeight() * fit * zoom;
		panX = clampPan(panX, dw, w);
		panY = clampPan(panY, dh, h);
		float dx = x + (w - dw) / 2f + panX;
		float dy = y + (h - dh) / 2f + panY;

		drawn = new float[] {dx * k, dy * k, dw * k, dh * k};
		PaneImages.Tex use;
		if (zoom <= 1.25f) {
			use = fitted(Math.max(1, Math.round(picture.getWidth() * fit * PaneUi.px)),
				Math.max(1, Math.round(picture.getHeight() * fit * PaneUi.px)));
		} else {
			if (full == null) {
				full = PaneImages.texture(picture);
			}
			use = full;
		}
		// only pictures you browse to slide in; the first one already arrived from its thumbnail
		float in = PaneAnim.enabled() && side != 0 ? PaneAnim.easeOut((System.currentTimeMillis() - shownAt) / 280f) : 1f;
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
		PaneUi.alpha = in;
		if (use != null) {
			use.draw(c, dx + (1f - in) * 40f * side, dy, dw, dh);
		} else {
			PaneShots.drawLast(c, current, dx, dy, dw, dh);
		}
		PaneUi.alpha = 1f;
		c.disableScissor();
	}

	private static float clampPan(float pan, float size, float view) {
		float most = Math.max(0f, (size - view) / 2f);
		return Math.max(-most, Math.min(most, pan));
	}

	private void arrow(DrawContext c, String id, float x, float y, int step) {
		float hv = area(id, x, y, 20f, 32f, () -> open(index + step));
		PaneUi.rrect(c, x, y, 20f, 32f, 8f, PaneUi.fade(0xCC000000, 0.5f + 0.5f * hv));
		float tip = x + 10f + step * (3f + hv);
		float back = x + 10f - step * 3f;
		PaneUi.line(c, back, y + 10f, tip, y + 16f, 1.6f, PaneUi.TEXT);
		PaneUi.line(c, tip, y + 16f, back, y + 22f, 1.6f, PaneUi.TEXT);
	}

	private void edit() {
		if (picture != null) {
			this.client.setScreen(new PaneEditorScreen(this, current, PaneImages.copy(picture)).from(drawn));
		}
	}

	/** Two presses, so a picture is never lost by accident. */
	private void delete() {
		if (System.currentTimeMillis() >= confirmUntil) {
			confirmUntil = System.currentTimeMillis() + 3000L;
			return;
		}
		confirmUntil = 0L;
		if (!current.delete()) {
			message = "Could not delete this file";
			messageUntil = System.currentTimeMillis() + 3000L;
			return;
		}
		files.remove(current);
		current = null;
		release();
		open(Math.min(index, Math.max(0, files.size() - 1)));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (closedAt > 0L) {
			return true;
		}
		if (press(click)) {
			return true;
		}
		if (click.button() == 0 && picture != null) {
			if (doubled) {
				zoom = zoom > 1.01f ? 1f : 2.5f;
			}
			panning = true;
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (panning) {
			panX += (float) deltaX / k;
			panY += (float) deltaY / k;
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		panning = false;
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (picture == null || closedAt > 0L) {
			return false;
		}
		float before = zoom;
		zoom = Math.max(1f, Math.min(8f, zoom * (float) Math.pow(1.2, vertical)));
		// keep the point under the cursor where it is
		float cx = (float) x / k - (viewX + viewW / 2f);
		float cy = (float) y / k - (viewY + viewH / 2f);
		panX = cx - (cx - panX) * zoom / before;
		panY = cy - (cy - panY) * zoom / before;
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (closedAt > 0L) {
			return true;
		}
		switch (input.key()) {
			case GLFW.GLFW_KEY_LEFT -> open(index - 1);
			case GLFW.GLFW_KEY_RIGHT -> open(index + 1);
			case GLFW.GLFW_KEY_E -> edit();
			case GLFW.GLFW_KEY_DELETE -> {
				if (current != null) {
					delete();
				}
			}
			default -> {
				return super.keyPressed(input);
			}
		}
		return true;
	}
}
