package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.File;

/** What lies on top of the wardrobe: add a skin, edit a skin, and the right-click menu of a skin. */
final class CoolSkinDialogs {
	private enum Mode {
		NONE, ADD, EDIT
	}

	private static final String[] ADD_TABS = {"File", "URL", "Username"};

	private final CoolTitleScreen s;
	private Mode mode = Mode.NONE;
	/** Kept while the popup fades out. */
	private Mode shown = Mode.NONE;

	private int addTab;
	private String url = "";
	private String player = "";
	private boolean addSlim;
	private boolean busy;

	private CoolWardrobe.Look editing;
	private String editName = "";
	private boolean editSlim;
	private final CoolPlayer model = new CoolPlayer();
	float yaw = 0.45f;

	private CoolWardrobe.Look menu;
	/** Kept while the menu fades out. */
	private CoolWardrobe.Look menuShown;
	private long addTabAt;
	private float menuX;
	private float menuY;

	private File armed;
	private long armedUntil;

	CoolSkinDialogs(CoolTitleScreen screen) {
		this.s = screen;
	}

	boolean blocking() {
		return mode != Mode.NONE || menu != null;
	}

	void openAdd() {
		mode = Mode.ADD;
		busy = false;
		menu = null;
	}

	void openEdit(CoolWardrobe.Look look) {
		mode = Mode.EDIT;
		menu = null;
		editing = look;
		editName = look.name();
		editSlim = look.slim();
		yaw = 0.45f;
	}

	void openMenu(CoolWardrobe.Look look, float x, float y) {
		menu = look;
		menuX = x;
		menuY = y;
		armed = null;
	}

	void closeMenu() {
		menu = null;
	}

	/** True while this skin waits for the second click that really deletes it. */
	boolean armed(CoolWardrobe.Look look) {
		return look.file() != null && look.file().equals(armed) && System.currentTimeMillis() < armedUntil;
	}

	/** Two clicks, so a skin is never lost by accident; true when it is gone. */
	boolean delete(CoolWardrobe.Look look) {
		if (!armed(look)) {
			armed = look.file();
			armedUntil = System.currentTimeMillis() + 3000L;
			return false;
		}
		armed = null;
		boolean gone = CoolWardrobe.delete(look);
		s.say(gone ? "Skin deleted" : "Could not delete this skin");
		s.loadLooks();
		return gone;
	}

	private void download(CoolWardrobe.Look look) {
		File out = CoolWardrobe.download(look);
		s.say(out == null ? "Could not save the skin" : "Saved to " + out.getParentFile().getName() + "/" + out.getName());
	}

	private void finished(String message) {
		busy = false;
		if (message.isEmpty()) {
			return; // the file chooser was closed
		}
		s.say(message);
		s.loadLooks();
		if (message.equals("Skin added")) {
			CoolNotify.add("skin:" + System.currentTimeMillis(), "Skin added", "It is in your wardrobe",
				CoolTitleScreen.TAB_WARDROBE);
			mode = Mode.NONE;
			url = "";
			player = "";
		}
	}

	private void submit() {
		if (busy) {
			return;
		}
		if (addTab == 0) {
			busy = true;
			CoolWardrobe.addFromFile(addSlim, this::finished);
		} else if (addTab == 1 && !url.isBlank()) {
			busy = true;
			CoolWardrobe.addFromUrl(url, addSlim, this::finished);
		} else if (addTab == 2 && !player.isBlank()) {
			busy = true;
			CoolWardrobe.addFromName(player, this::finished);
		}
	}

	private void save(boolean wear) {
		boolean ok = CoolWardrobe.edit(editing, editName, editSlim);
		if (ok && wear) {
			CoolWardrobe.wear(new CoolWardrobe.Look(editName, editSlim, editing.png(), null), s::say);
		} else {
			s.say(ok ? "Skin saved" : "Could not save the skin");
		}
		s.loadLooks();
		mode = Mode.NONE;
	}

	// ================================================================== drawing
	void render(DrawContext c, TextRenderer tr) {
		popup(c, tr);
		contextMenu(c, tr);
		CoolUi.alpha = 1f;
		s.inert = false;
	}

	private void popup(DrawContext c, TextRenderer tr) {
		if (mode != Mode.NONE) {
			shown = mode;
		}
		float open = CoolAnim.approach("cm.skin.popup", mode != Mode.NONE ? 1f : 0f, 14f);
		if (open < 0.02f || shown == Mode.NONE) {
			return;
		}
		if (mode != Mode.NONE) {
			s.block(0, 0, s.vw, s.vh, () -> { });
		}
		s.inert = mode == Mode.NONE;
		CoolUi.alpha = open;
		CoolUi.rrect(c, 0, 0, s.vw, s.vh, 0f, 0x99000000);
		float w = 270f;
		float h = shown == Mode.ADD ? 156f : 178f;
		float x = Math.round((s.vw - w) / 2f);
		float y = (s.vh - h) / 2f + (1f - open) * 14f;
		float size = 0.9f + 0.1f * CoolAnim.easeOut(open);
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(s.vw / 2f, s.vh / 2f);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-s.vw / 2f, -s.vh / 2f);
		CoolUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		if (shown == Mode.ADD) {
			addPopup(c, tr, x, y, w, h);
		} else {
			editPopup(c, tr, x, y, w, h);
		}
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
		s.inert = false;
	}

	private void addPopup(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		CoolUi.text(c, tr, "Add a skin", x + 14f, y + 12f, CoolUi.TEXT, 1.15f, true, false);
		s.choice(c, tr, "cm.skin.from", ADD_TABS, addTab, x + 14f, y + 30f, (w - 40f) / 3f, i -> {
			if (addTab != i) {
				addTabAt = System.currentTimeMillis();
			}
			addTab = i;
			busy = false;
		});
		float in = CoolAnim.enabled() ? CoolAnim.easeOut((System.currentTimeMillis() - addTabAt) / 220f) : 1f;
		float alpha = CoolUi.alpha;
		CoolUi.alpha = alpha * in;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - in) * 16f, 0f);
		float fy = y + 58f;
		if (addTab == 0) {
			s.centered(c, tr, "Pick a 64x64 PNG from your computer", x + w / 2f, fy + 7f, CoolUi.TEXT_DIM, 0.85f, false);
		} else {
			field(c, tr, addTab == 1 ? url : player, addTab == 1 ? "https://.../skin.png" : "Minecraft username",
				x + 14f, fy, w - 28f);
		}
		if (addTab == 2) {
			s.centered(c, tr, "Arm width is copied from the player", x + w / 2f, y + 93f, CoolUi.TEXT_DIM, 0.8f, false);
		} else {
			CoolUi.text(c, tr, "Arms", x + 14f, y + 92f, CoolUi.TEXT, 0.85f, false, false);
			s.choice(c, tr, "cm.skin.addslim", new String[] {"Classic", "Slim"}, addSlim ? 1 : 0, x + w - 118f, y + 86f,
				50f, i -> addSlim = i == 1);
		}
		c.getMatrices().popMatrix();
		CoolUi.alpha = alpha;
		float half = (w - 34f) / 2f;
		s.popupButton(c, tr, "cm.skin.cancel", "Cancel", x + 14f, y + h - 30f, half, false, () -> mode = Mode.NONE);
		s.popupButton(c, tr, "cm.skin.ok", busy ? "Working..." : (addTab == 0 ? "Choose file" : "Add skin"),
			x + 20f + half, y + h - 30f, half, true, this::submit);
	}

	private void field(DrawContext c, TextRenderer tr, String value, String placeholder, float x, float y, float w) {
		CoolUi.rrect(c, x, y, w, 22f, 7f, CoolUi.FIELD);
		CoolUi.rrectBorder(c, x, y, w, 22f, 7f, 1f, CoolUi.fade(CoolUi.accent(), 0.7f));
		String text = value;
		// a long address shows its end, where you are typing
		while (text.length() > 1 && CoolUi.width(tr, text, 0.9f, false) > w - 18f) {
			text = text.substring(1);
		}
		float tw = 0f;
		if (value.isEmpty()) {
			CoolUi.text(c, tr, placeholder, x + 9f, y + 7f, CoolUi.TEXT_DIM, 0.9f, false, false);
		} else {
			tw = CoolUi.text(c, tr, text, x + 8f, y + 7f, CoolUi.TEXT, 0.9f, false, false);
		}
		if (System.currentTimeMillis() / 500L % 2L == 0L) {
			CoolUi.rrect(c, x + 8f + tw, y + 5f, 1f, 12f, 0f, CoolUi.TEXT);
		}
	}

	private void editPopup(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		CoolUi.text(c, tr, "Edit skin", x + 14f, y + 12f, CoolUi.TEXT, 1.15f, true, false);
		float boxW = 92f;
		float boxH = h - 44f;
		CoolUi.rrect(c, x + 12f, y + 32f, boxW, boxH, 9f, CoolUi.FIELD);
		if (s.drag != CoolTitleScreen.Drag.EDIT) {
			yaw += s.dt * 0.7f;
		}
		s.area("cm.skin.turn", x + 12f, y + 32f, boxW, boxH, () -> {
			s.drag = CoolTitleScreen.Drag.EDIT;
			s.ownSound = true;
		}, null);
		Identifier skin = editing == null ? null : CoolWardrobe.texture(editing);
		if (skin != null) {
			float unit = Math.min((boxH - 14f) / 36f, (boxW - 8f) / 19f);
			model.model(c, skin, editSlim, x + 12f + boxW / 2f, y + 32f + boxH / 2f + 16f * unit, unit, yaw, 0.2f);
		}
		float rx = x + 114f;
		float rw = w - 126f;
		CoolUi.text(c, tr, "Name", rx, y + 34f, CoolUi.TEXT_DIM, 0.8f, false, false);
		field(c, tr, editName, "Skin name", rx, y + 45f, rw);
		CoolUi.text(c, tr, "Arms", rx, y + 74f, CoolUi.TEXT_DIM, 0.8f, false, false);
		s.choice(c, tr, "cm.skin.editslim", new String[] {"Classic", "Slim"}, editSlim ? 1 : 0, rx, y + 85f,
			(rw - 8f) / 2f, i -> editSlim = i == 1);
		CoolUi.text(c, tr, editSlim ? "Thin arms, 3 pixels" : "Wide arms, 4 pixels", rx, y + 109f, CoolUi.TEXT_DIM, 0.75f,
			false, false);
		s.popupButton(c, tr, "cm.skin.wear", "Save and wear", rx, y + h - 54f, rw, false, () -> save(true));
		float half = (rw - 6f) / 2f;
		s.popupButton(c, tr, "cm.skin.cancel2", "Cancel", rx, y + h - 30f, half, false, () -> mode = Mode.NONE);
		s.popupButton(c, tr, "cm.skin.save", "Save", rx + half + 6f, y + h - 30f, half, true, () -> save(false));
	}

	private void contextMenu(DrawContext c, TextRenderer tr) {
		float open = CoolAnim.approach("cm.ctx", menu != null ? 1f : 0f, 18f);
		if (menu != null) {
			menuShown = menu;
		}
		if (open < 0.02f || menuShown == null) {
			return;
		}
		float w = 104f;
		float h = 3 * 18f + 8f;
		float x = Math.min(menuX, s.vw - w - 4f);
		float y = Math.min(menuY, s.vh - h - 4f);
		if (menu != null) {
			s.block(0, 0, s.vw, s.vh, this::closeMenu);
			s.block(x, y, w, h, () -> { });
		}
		s.inert = menu == null;
		float size = 0.82f + 0.18f * CoolAnim.easeOut(open);
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-x, -y);
		CoolUi.alpha = open;
		CoolUi.glass(c, x, y, w, h, 9f, 0xFA151821, 0x38FFFFFF);
		CoolWardrobe.Look look = menuShown;
		item(c, tr, 0, open, "cm.ctx.edit", "Edit", x, y + 4f, w, CoolUi.TEXT, () -> openEdit(look));
		item(c, tr, 1, open, "cm.ctx.down", "Download", x, y + 22f, w, CoolUi.TEXT, () -> {
			closeMenu();
			download(look);
		});
		item(c, tr, 2, open, "cm.ctx.del", armed(look) ? "Click again" : "Delete", x, y + 40f, w, CoolUi.RED, () -> {
			if (delete(look)) {
				closeMenu();
			}
		});
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
		s.inert = false;
	}

	private void item(DrawContext c, TextRenderer tr, int row, float open, String id, String label, float x, float y,
			float w, int color, Runnable action) {
		float hv = s.area(id, x + 4f, y, w - 8f, 17f, action, null);
		float in = CoolAnim.easeOut(open * 1.6f - row * 0.2f);
		float slide = (1f - in) * -10f;
		CoolUi.alpha = open * in;
		CoolUi.rrect(c, x + 4f, y, w - 8f, 17f, 6f, CoolUi.fade(0x30FFFFFF, hv));
		CoolUi.text(c, tr, label, x + 11f + slide + 3f * hv, y + 4.5f, color, 0.85f, false, false);
		CoolUi.alpha = open;
	}

	// ================================================================== keyboard
	private void type(String add) {
		if (mode == Mode.ADD && addTab == 1) {
			url = (url + add.trim()).substring(0, Math.min(300, url.length() + add.trim().length()));
		} else if (mode == Mode.ADD && addTab == 2) {
			String next = player + add.replaceAll("[^A-Za-z0-9_]", "");
			player = next.substring(0, Math.min(16, next.length()));
		} else if (mode == Mode.EDIT) {
			String next = editName + add.replaceAll("[^A-Za-z0-9 #_-]", "");
			editName = next.substring(0, Math.min(40, next.length()));
		}
	}

	private void backspace() {
		if (mode == Mode.ADD && addTab == 1 && !url.isEmpty()) {
			url = url.substring(0, url.length() - 1);
		} else if (mode == Mode.ADD && addTab == 2 && !player.isEmpty()) {
			player = player.substring(0, player.length() - 1);
		} else if (mode == Mode.EDIT && !editName.isEmpty()) {
			editName = editName.substring(0, editName.length() - 1);
		}
	}

	boolean charTyped(CharInput input) {
		if (mode == Mode.NONE || !input.isValidChar()) {
			return false;
		}
		type(input.asString());
		return true;
	}

	boolean keyPressed(KeyInput input) {
		if (!blocking()) {
			return false;
		}
		if (input.isEscape()) {
			if (menu != null) {
				menu = null;
			} else {
				mode = Mode.NONE;
			}
		} else if (input.key() == GLFW.GLFW_KEY_BACKSPACE) {
			backspace();
		} else if (input.hasCtrl() && input.key() == GLFW.GLFW_KEY_V) {
			type(MinecraftClient.getInstance().keyboard.getClipboard());
		} else if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
			if (mode == Mode.ADD) {
				submit();
			} else if (mode == Mode.EDIT) {
				save(false);
			}
		}
		return true;
	}
}
