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
	private boolean failed;

	private float zoom = 1f;
	private float panX;
	private float panY;
	private boolean panning;
	private long confirmUntil;
	private String message = "";
	private long messageUntil;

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
		float top = 30f;
		float bottom = 46f;
		float viewX = 8f;
		float viewY = top;
		float viewW = vw - 16f;
		float viewH = vh - top - bottom;

		if (current == null) {
			centered(c, "No screenshots yet. Press F2 in a world to take one.", vw / 2f, vh / 2f - 4f, CoolUi.TEXT_DIM, 1f);
		} else if (picture == null) {
			centered(c, failed ? "This picture could not be opened" : "Loading...", vw / 2f, vh / 2f - 4f,
				CoolUi.TEXT_DIM, 1f);
		} else {
			drawPicture(c, viewX, viewY, viewW, viewH);
		}

		// ---- top bar
		iconButton(c, "view.back", BACK, "Back", 8f, 6f, 24f, false, this::close);
		if (current != null) {
			String info = (index + 1) + " / " + files.size()
				+ (picture != null ? "   " + picture.getWidth() + " x " + picture.getHeight() : "")
				+ (zoom > 1.01f ? "   " + Math.round(zoom * 100) + "%" : "");
			String name = current.getName();
			if (textWidth(name, 0.9f) > vw - 220f) {
				name = name.substring(0, Math.min(name.length(), 16)) + "...";
			}
			text(c, name, 40f, 7f, CoolUi.TEXT, 0.9f);
			text(c, info, 40f, 18f, CoolUi.TEXT_DIM, 0.72f);
			boolean sure = System.currentTimeMillis() < confirmUntil;
			// asking "Sure?" needs words, and a little more room
			float shift = sure ? 20f : 0f;
			if (sure) {
				button(c, "view.delete", "Sure?", vw - 52f, 6f, 44f, true, this::delete);
			} else {
				iconButton(c, "view.delete", TRASH, "Delete", vw - 32f, 6f, 24f, false, this::delete);
			}
			iconButton(c, "view.folder", FOLDER, "Open folder", vw - 60f - shift, 6f, 24f, false,
				() -> Util.getOperatingSystem().open(CoolShots.folder()));
			iconButton(c, "view.open", OPEN, "Open file", vw - 88f - shift, 6f, 24f, false,
				() -> Util.getOperatingSystem().open(current));
			if (picture != null) {
				iconButton(c, "view.edit", PENCIL, "Edit", vw - 116f - shift, 6f, 24f, true, this::edit);
			}
		}

		// ---- arrows and strip
		if (files.size() > 1) {
			arrow(c, "view.prev", viewX + 4f, viewY + viewH / 2f - 16f, -1);
			arrow(c, "view.next", viewX + viewW - 24f, viewY + viewH / 2f - 16f, 1);
			float cellW = 56f;
			float cellH = cellW * 9f / 16f;
			int shown = Math.max(1, Math.min(files.size(), (int) ((vw - 16f) / (cellW + 4f))));
			int first = Math.max(0, Math.min(files.size() - shown, index - shown / 2));
			float x = (vw - shown * (cellW + 4f) + 4f) / 2f;
			for (int i = first; i < first + shown; i++) {
				final int pick = i;
				float y = vh - 38f;
				float hv = area("view.strip." + i, x, y, cellW, cellH, () -> open(pick));
				CoolShots.draw(c, files.get(i), x, y, cellW, cellH, 4f);
				CoolUi.rrectBorder(c, x, y, cellW, cellH, 4f, i == index ? 2f : 1f,
					i == index ? CoolUi.accent() : CoolUi.fade(0xFFFFFFFF, 0.12f + 0.6f * hv));
				x += cellW + 4f;
			}
		}
		if (System.currentTimeMillis() < messageUntil) {
			float w = textWidth(message, 0.85f) + 20f;
			CoolUi.glass(c, (vw - w) / 2f, top + 6f, w, 16f, 8f, 0xF0151821, 0x30FFFFFF);
			centered(c, message, vw / 2f, top + 10f, CoolUi.TEXT, 0.85f);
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
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
		use.draw(c, dx, dy, dw, dh);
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
		float cx = (float) x / k - vw / 2f;
		float cy = (float) y / k - (30f + (vh - 76f) / 2f);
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
