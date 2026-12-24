package nl.coolmenu;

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
final class CoolViewerScreen extends CoolPanelScreen {
	private final List<File> files = new ArrayList<>();
	private File current;
	private int index;

	// the loaded picture: full size, plus a copy made for the screen so it is sharp when not zoomed
	private BufferedImage picture;
	private CoolImages.Tex full;
	private CoolImages.Tex fitted;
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

	CoolViewerScreen(Screen parent, File start) {
		super(parent, "Screenshots");
		this.current = start;
	}

	@Override
	protected void init() {
		files.clear();
		files.addAll(CoolShots.list());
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
				read = CoolImages.read(file);
			} catch (Throwable e) {
				System.err.println("[CoolMenu] Could not open a screenshot: " + e);
			}
			BufferedImage result = read;
			this.client.execute(() -> {
				// another picture was picked, or the screen was left
				if (!file.equals(loading) || this.client.currentScreen != this) {
					return;
				}
				picture = result;
				shownAt = System.currentTimeMillis();
				failed = result == null;
				loading = null;
			});
		}, "CoolMenu viewer");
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

		CoolUi.glass(c, m, stageY, vw - 2f * m, stageH, 12f, 0xFF12151D, 0x1CFFFFFF);
		if (current == null) {
			centered(c, "No screenshots yet. Press F2 in a world to take one.", vw / 2f, vh / 2f - 4f, CoolUi.TEXT_DIM, 1f);
		} else if (picture == null) {
			centered(c, failed ? "This picture could not be opened" : "Loading...", vw / 2f, vh / 2f - 4f,
				CoolUi.TEXT_DIM, 1f);
		} else {
			drawPicture(c, viewX, viewY, viewW, viewH);
		}

		// ---- top bar
		CoolUi.glass(c, m, 12f, vw - 2f * m, barH, 11f, 0xFF161A23, 0x24FFFFFF);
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
			text(c, name, m + 42f, 18f, CoolUi.TEXT, 0.9f);
			text(c, info, m + 42f, 30f, CoolUi.TEXT_DIM, 0.72f);
			boolean sure = System.currentTimeMillis() < confirmUntil;
			// asking "Sure?" needs words, and a little more room
			float shift = CoolAnim.approach("view.shift", sure ? 18f : 0f, 18f);
			float right = vw - m - 8f;
			if (sure) {
				float sw = CoolAnim.approach("view.surew", 44f, 18f);
				button(c, "view.delete", "Sure?", right - sw, by, sw, true, this::delete);
			} else {
				CoolAnim.approach("view.surew", 26f, 18f);
				iconButton(c, "view.delete", TRASH, "Delete", right - 26f, by, 26f, false, this::delete);
			}
			iconButton(c, "view.folder", FOLDER, "Open folder", right - 58f - shift, by, 26f, false,
				() -> Util.getOperatingSystem().open(CoolShots.folder()));
			iconButton(c, "view.open", OPEN, "Open file", right - 90f - shift, by, 26f, false,
				() -> Util.getOperatingSystem().open(current));
			if (picture != null) {
				iconButton(c, "view.edit", PENCIL, "Edit", right - 130f - shift, by, 32f, true, this::edit);
			}
		}

		// ---- arrows and strip
		if (files.size() > 1) {
			arrow(c, "view.prev", viewX + 2f, viewY + viewH / 2f - 16f, -1);
			arrow(c, "view.next", viewX + viewW - 22f, viewY + viewH / 2f - 16f, 1);
			float cellW = 56f;
			float cellH = cellW * 9f / 16f;
			int shown = Math.max(1, Math.min(files.size(), (int) ((vw - 2f * m - 12f) / (cellW + 5f))));
			int first = Math.max(0, Math.min(files.size() - shown, index - shown / 2));
			float stripW = shown * (cellW + 5f) - 5f + 14f;
			float stripY = vh - 12f - stripH;
			CoolUi.glass(c, (vw - stripW) / 2f, stripY, stripW, stripH, 11f, 0xFF161A23, 0x24FFFFFF);
			float x = (vw - stripW) / 2f + 7f;
			for (int i = first; i < first + shown; i++) {
				final int pick = i;
				float y = stripY + (stripH - cellH) / 2f;
				float hv = area("view.strip." + i, x, y, cellW, cellH, () -> open(pick));
				CoolShots.draw(c, files.get(i), x, y, cellW, cellH, 5f);
				CoolUi.rrectBorder(c, x, y, cellW, cellH, 5f, i == index ? 2f : 1f,
					i == index ? CoolUi.accent() : CoolUi.fade(0xFFFFFFFF, 0.12f + 0.6f * hv));
				x += cellW + 5f;
			}
		}
		if (System.currentTimeMillis() < messageUntil) {
			float w = textWidth(message, 0.85f) + 20f;
			CoolUi.glass(c, (vw - w) / 2f, viewY + 4f, w, 16f, 8f, 0xF0151821, 0x30FFFFFF);
			centered(c, message, vw / 2f, viewY + 8f, CoolUi.TEXT, 0.85f);
		}
	}

	private void drawPicture(DrawContext c, float x, float y, float w, float h) {
		float fit = Math.min(w / picture.getWidth(), h / picture.getHeight());
		float dw = picture.getWidth() * fit * zoom;
		float dh = picture.getHeight() * fit * zoom;
		panX = clampPan(panX, dw, w);
		panY = clampPan(panY, dh, h);
		float dx = x + (w - dw) / 2f + panX;
		float dy = y + (h - dh) / 2f + panY;

		int fw = Math.max(1, Math.min(picture.getWidth(), Math.round(picture.getWidth() * fit * CoolUi.px)));
		int fh = Math.max(1, Math.min(picture.getHeight(), Math.round(picture.getHeight() * fit * CoolUi.px)));
		CoolImages.Tex use;
		if (zoom <= 1.25f) {
			if (fitted == null || fitted.w != fw || fitted.h != fh) {
				if (fitted != null) {
					fitted.close();
				}
				fitted = CoolImages.texture(CoolImages.scale(picture, fw, fh));
			}
			use = fitted;
		} else {
			if (full == null) {
				full = CoolImages.texture(picture);
			}
			use = full;
		}
		float in = CoolAnim.enabled() ? CoolAnim.easeOut((System.currentTimeMillis() - shownAt) / 280f) : 1f;
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
		CoolUi.alpha = in;
		use.draw(c, dx + (1f - in) * 40f * side, dy, dw, dh);
		CoolUi.alpha = 1f;
		c.disableScissor();
	}

	private static float clampPan(float pan, float size, float view) {
		float most = Math.max(0f, (size - view) / 2f);
		return Math.max(-most, Math.min(most, pan));
	}

	private void arrow(DrawContext c, String id, float x, float y, int step) {
		float hv = area(id, x, y, 20f, 32f, () -> open(index + step));
		CoolUi.rrect(c, x, y, 20f, 32f, 8f, CoolUi.fade(0xCC000000, 0.5f + 0.5f * hv));
		float tip = x + 10f + step * (3f + hv);
		float back = x + 10f - step * 3f;
		CoolUi.line(c, back, y + 10f, tip, y + 16f, 1.6f, CoolUi.TEXT);
		CoolUi.line(c, tip, y + 16f, back, y + 22f, 1.6f, CoolUi.TEXT);
	}

	private void edit() {
		if (picture != null) {
			this.client.setScreen(new CoolEditorScreen(this, current, CoolImages.copy(picture)));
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
		if (picture == null) {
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
