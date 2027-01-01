package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.File;

/** What lies on top of the wardrobe: add or edit a skin, rename a cape, and the right-click menus. */
final class PaneSkinDialogs {
	private enum Mode {
		NONE, ADD, EDIT, CAPE
	}

	private static final String[] ADD_TABS = {"File", "URL", "Username"};

	private final PaneTitleScreen s;
	private Mode mode = Mode.NONE;
	/** Kept while the popup fades out. */
	private Mode shown = Mode.NONE;

	private int addTab;
	private String url = "";
	private String player = "";
	private boolean addSlim;
	private boolean busy;

	private PaneWardrobe.Look editing;
	private String editName = "";
	private boolean editSlim;
	private final PanePlayer model = new PanePlayer();
	float yaw = 0.45f;

	private PaneWardrobe.Look menu;
	/** Kept while the menu fades out. */
	private PaneWardrobe.Look menuShown;
	private long addTabAt;
	private float menuX;
	private float menuY;

	private File armed;
	private long armedUntil;

	private long menuAt;
	private PaneCape.Cape capeMenu;
	/** Kept while the menu fades out. */
	private PaneCape.Cape capeMenuShown;
	private PaneCape.Cape renaming;
	private String capeName = "";
	private float fromX;
	private float fromY;
	private long editAt;
	private PaneWardrobe.Look ghost;
	private long ghostAt;
	private String savedName;
	private long savedAt;

	PaneSkinDialogs(PaneTitleScreen screen) {
		this.s = screen;
	}

	boolean blocking() {
		return mode != Mode.NONE || menu != null || capeMenu != null;
	}

	void openAdd() {
		mode = Mode.ADD;
		busy = false;
		closeMenu();
	}

	void openEdit(PaneWardrobe.Look look) {
		mode = Mode.EDIT;
		menu = null;
		editing = look;
		editAt = System.currentTimeMillis();
		// the window grows out of the spot you clicked
		fromX = s.mx;
		fromY = s.my;
		editName = look.name();
		editSlim = look.slim();
		yaw = 0.45f;
	}

	void openMenu(PaneWardrobe.Look look, float x, float y) {
		capeMenu = null;
		menu = look;
		menuX = x;
		menuY = y;
		menuAt = System.currentTimeMillis();
		armed = null;
	}

	void openCapeMenu(PaneCape.Cape cape, float x, float y) {
		menu = null;
		capeMenu = cape;
		menuX = x;
		menuY = y;
		menuAt = System.currentTimeMillis();
		armed = null;
	}

	void closeMenu() {
		menu = null;
		capeMenu = null;
	}

	private void openRename(PaneCape.Cape cape) {
		closeMenu();
		mode = Mode.CAPE;
		renaming = cape;
		capeName = cape.name();
	}

	/** Two clicks, like a skin. */
	private void deleteCape(PaneCape.Cape cape) {
		if (!cape.file().equals(armed) || System.currentTimeMillis() >= armedUntil) {
			armed = cape.file();
			armedUntil = System.currentTimeMillis() + 3000L;
			return;
		}
		armed = null;
		closeMenu();
		s.say(PaneCape.delete(cape) ? "Cape deleted" : "Could not delete this cape");
	}

	private void saveName() {
		s.say(PaneCape.rename(renaming, capeName) ? "Cape renamed" : "Could not rename the cape");
		mode = Mode.NONE;
	}

	/** True while this skin waits for the second click that really deletes it. */
	boolean armed(PaneWardrobe.Look look) {
		return look.file() != null && look.file().equals(armed) && System.currentTimeMillis() < armedUntil;
	}

	/** 0..1 since a moment; always done when animations are off. */
	private static float since(long at, float ms) {
		return PaneAnim.enabled() ? PaneAnim.clamp01((System.currentTimeMillis() - at) / ms) : 1f;
	}

	boolean menuFor(PaneWardrobe.Look look) {
		return menu != null && look.file() != null && look.file().equals(menu.file());
	}

	/** How much of the three seconds to confirm is left, 1..0. */
	float armedLeft() {
		return PaneAnim.clamp01((armedUntil - System.currentTimeMillis()) / 3000f);
	}

	/** Sideways shake right after the first delete click. */
	float shake() {
		float t = since(armedUntil - 3000L, 380f);
		return (float) Math.sin(t * Math.PI * 7) * 2.5f * (1f - t);
	}

	/** The skin that was just deleted, while it is still falling apart. */
	PaneWardrobe.Look ghost() {
		return ghost != null && since(ghostAt, 450f) < 1f ? ghost : null;
	}

	float ghostProgress() {
		return since(ghostAt, 450f);
	}

	/** 1..0 after saving this skin, for a flash on its card. */
	float savedFlash(PaneWardrobe.Look look) {
		return savedName != null && look.file() != null && look.name().equalsIgnoreCase(savedName)
			? 1f - since(savedAt, 800f) : 0f;
	}

	/** Two clicks, so a skin is never lost by accident; true when it is gone. */
	boolean delete(PaneWardrobe.Look look) {
		if (!armed(look)) {
			armed = look.file();
			armedUntil = System.currentTimeMillis() + 3000L;
			return false;
		}
		armed = null;
		boolean gone = PaneWardrobe.delete(look);
		if (gone) {
			ghost = look;
			ghostAt = System.currentTimeMillis();
		}
		s.say(gone ? "Skin deleted" : "Could not delete this skin");
		s.loadLooks();
		return gone;
	}

	private void download(PaneWardrobe.Look look) {
		File out = PaneWardrobe.download(look);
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
			PaneNotify.add("skin:" + System.currentTimeMillis(), "Skin added", "It is in your wardrobe",
				PaneTitleScreen.TAB_WARDROBE);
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
			PaneWardrobe.addFromFile(addSlim, this::finished);
		} else if (addTab == 1 && !url.isBlank()) {
			busy = true;
			PaneWardrobe.addFromUrl(url, addSlim, this::finished);
		} else if (addTab == 2 && !player.isBlank()) {
			busy = true;
			PaneWardrobe.addFromName(player, this::finished);
		}
	}

	private void save(boolean wear) {
		boolean ok = PaneWardrobe.edit(editing, editName, editSlim);
		if (ok && wear) {
			PaneWardrobe.wear(new PaneWardrobe.Look(editName, editSlim, editing.png(), null), s::say);
		} else {
			s.say(ok ? "Skin saved" : "Could not save the skin");
		}
		if (ok) {
			savedName = editName.trim();
			savedAt = System.currentTimeMillis();
		}
		s.loadLooks();
		mode = Mode.NONE;
	}

	// ================================================================== drawing
	void render(DrawContext c, TextRenderer tr) {
		popup(c, tr);
		contextMenu(c, tr);
		capeContextMenu(c, tr);
		PaneUi.alpha = 1f;
		s.inert = false;
	}

	private void popup(DrawContext c, TextRenderer tr) {
		if (mode != Mode.NONE) {
			shown = mode;
		}
		float open = PaneAnim.approach("pane.skin.popup", mode != Mode.NONE ? 1f : 0f, 14f);
		if (open < 0.02f || shown == Mode.NONE) {
			return;
		}
		if (mode != Mode.NONE) {
			s.block(0, 0, s.vw, s.vh, () -> { });
		}
		s.inert = mode == Mode.NONE;
		PaneUi.alpha = open;
		PaneUi.rrect(c, 0, 0, s.vw, s.vh, 0f, 0x99000000);
		float w = 270f;
		float h = shown == Mode.ADD ? 156f : shown == Mode.CAPE ? 102f : 178f;
		float x = Math.round((s.vw - w) / 2f);
		float y = (s.vh - h) / 2f + (1f - open) * 14f;
		float size = 0.9f + 0.1f * PaneAnim.easeOut(open);
		c.getMatrices().pushMatrix();
		float cx = s.vw / 2f;
		float cy = s.vh / 2f;
		if (shown == Mode.EDIT) {
			float t = mode == Mode.NONE ? open : since(editAt, 340f);
			float travel = PaneAnim.easeOut(t);
			cx = fromX + (cx - fromX) * travel;
			cy = fromY + (cy - fromY) * travel;
			size = 0.15f + 0.85f * (mode == Mode.NONE ? t : PaneAnim.easeOutBack(t));
		}
		c.getMatrices().translate(cx, cy);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-s.vw / 2f, -s.vh / 2f);
		PaneUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		if (shown == Mode.ADD) {
			addPopup(c, tr, x, y, w, h);
		} else if (shown == Mode.CAPE) {
			renamePopup(c, tr, x, y, w, h);
		} else {
			editPopup(c, tr, x, y, w, h);
		}
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
		s.inert = false;
	}

	private void addPopup(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.text(c, tr, "Add a skin", x + 14f, y + 12f, PaneUi.TEXT, 1.15f, true, false);
		s.choice(c, tr, "pane.skin.from", ADD_TABS, addTab, x + 14f, y + 30f, (w - 40f) / 3f, i -> {
			if (addTab != i) {
				addTabAt = System.currentTimeMillis();
			}
			addTab = i;
			busy = false;
		});
		float in = PaneAnim.enabled() ? PaneAnim.easeOut((System.currentTimeMillis() - addTabAt) / 220f) : 1f;
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * in;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - in) * 16f, 0f);
		float fy = y + 58f;
		if (addTab == 0) {
			s.centered(c, tr, "Pick a 64x64 PNG from your computer", x + w / 2f, fy + 7f, PaneUi.TEXT_DIM, 0.85f, false);
		} else {
			field(c, tr, addTab == 1 ? url : player, addTab == 1 ? "https://.../skin.png" : "Minecraft username",
				x + 14f, fy, w - 28f);
		}
		if (addTab == 2) {
			s.centered(c, tr, "Arm width is copied from the player", x + w / 2f, y + 93f, PaneUi.TEXT_DIM, 0.8f, false);
		} else {
			PaneUi.text(c, tr, "Arms", x + 14f, y + 92f, PaneUi.TEXT, 0.85f, false, false);
			s.choice(c, tr, "pane.skin.addslim", new String[] {"Classic", "Slim"}, addSlim ? 1 : 0, x + w - 118f, y + 86f,
				50f, i -> addSlim = i == 1);
		}
		c.getMatrices().popMatrix();
		PaneUi.alpha = alpha;
		float half = (w - 34f) / 2f;
		s.popupButton(c, tr, "pane.skin.cancel", "Cancel", x + 14f, y + h - 30f, half, false, () -> mode = Mode.NONE);
		s.popupButton(c, tr, "pane.skin.ok", busy ? "Working..." : (addTab == 0 ? "Choose file" : "Add skin"),
			x + 20f + half, y + h - 30f, half, true, this::submit);
	}

	private void field(DrawContext c, TextRenderer tr, String value, String placeholder, float x, float y, float w) {
		PaneUi.rrect(c, x, y, w, 22f, 7f, PaneUi.FIELD);
		PaneUi.rrectBorder(c, x, y, w, 22f, 7f, 1f, PaneUi.fade(PaneUi.accent(), 0.7f));
		String text = value;
		// a long address shows its end, where you are typing
		while (text.length() > 1 && PaneUi.width(tr, text, 0.9f, false) > w - 18f) {
			text = text.substring(1);
		}
		float tw = 0f;
		if (value.isEmpty()) {
			PaneUi.text(c, tr, placeholder, x + 9f, y + 7f, PaneUi.TEXT_DIM, 0.9f, false, false);
		} else {
			tw = PaneUi.text(c, tr, text, x + 8f, y + 7f, PaneUi.TEXT, 0.9f, false, false);
		}
		if (System.currentTimeMillis() / 500L % 2L == 0L) {
			PaneUi.rrect(c, x + 8f + tw, y + 5f, 1f, 12f, 0f, PaneUi.TEXT);
		}
	}

	private void editPopup(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.text(c, tr, "Edit skin", x + 14f, y + 12f, PaneUi.TEXT, 1.15f, true, false);
		float boxW = 92f;
		float boxH = h - 44f;
		PaneUi.rrect(c, x + 12f, y + 32f, boxW, boxH, 9f, PaneUi.FIELD);
		if (s.drag != PaneTitleScreen.Drag.EDIT) {
			yaw += s.dt * 0.7f;
		}
		s.area("pane.skin.turn", x + 12f, y + 32f, boxW, boxH, () -> {
			s.drag = PaneTitleScreen.Drag.EDIT;
			s.ownSound = true;
		}, null);
		Identifier skin = editing == null ? null : PaneWardrobe.texture(editing);
		if (skin != null) {
			float unit = Math.min((boxH - 14f) / 36f, (boxW - 8f) / 19f);
			model.model(c, skin, editSlim, x + 12f + boxW / 2f, y + 32f + boxH / 2f + 16f * unit, unit, yaw, 0.2f);
		}
		float rx = x + 114f;
		float rw = w - 126f;
		PaneUi.text(c, tr, "Name", rx, y + 34f, PaneUi.TEXT_DIM, 0.8f, false, false);
		field(c, tr, editName, "Skin name", rx, y + 45f, rw);
		PaneUi.text(c, tr, "Arms", rx, y + 74f, PaneUi.TEXT_DIM, 0.8f, false, false);
		s.choice(c, tr, "pane.skin.editslim", new String[] {"Classic", "Slim"}, editSlim ? 1 : 0, rx, y + 85f,
			(rw - 8f) / 2f, i -> editSlim = i == 1);
		PaneUi.text(c, tr, editSlim ? "Thin arms, 3 pixels" : "Wide arms, 4 pixels", rx, y + 109f, PaneUi.TEXT_DIM, 0.75f,
			false, false);
		s.popupButton(c, tr, "pane.skin.wear", "Save and wear", rx, y + h - 54f, rw, false, () -> save(true));
		float half = (rw - 6f) / 2f;
		s.popupButton(c, tr, "pane.skin.cancel2", "Cancel", rx, y + h - 30f, half, false, () -> mode = Mode.NONE);
		s.popupButton(c, tr, "pane.skin.save", "Save", rx + half + 6f, y + h - 30f, half, true, () -> save(false));
	}

	private void renamePopup(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.text(c, tr, "Rename cape", x + 14f, y + 12f, PaneUi.TEXT, 1.15f, true, false);
		field(c, tr, capeName, "Cape name", x + 14f, y + 36f, w - 28f);
		float half = (w - 34f) / 2f;
		s.popupButton(c, tr, "pane.cape.cancel", "Cancel", x + 14f, y + h - 30f, half, false, () -> mode = Mode.NONE);
		s.popupButton(c, tr, "pane.cape.save", "Save", x + 20f + half, y + h - 30f, half, true, this::saveName);
	}

	private void capeContextMenu(DrawContext c, TextRenderer tr) {
		float open = PaneAnim.approach("pane.capectx", capeMenu != null ? 1f : 0f, 18f);
		if (capeMenu != null) {
			capeMenuShown = capeMenu;
		}
		if (open < 0.02f || capeMenuShown == null) {
			return;
		}
		float w = 112f;
		float h = 2 * 20f + 8f;
		float x = Math.max(4f, Math.min(menuX, s.vw - w - 4f));
		float y = Math.max(4f, Math.min(menuY, s.vh - h - 4f));
		boolean live = capeMenu != null;
		if (live) {
			s.block(0, 0, s.vw, s.vh, this::closeMenu);
			s.block(x, y, w, h, () -> { });
		}
		s.inert = !live;
		PaneMenu.begin(c, menuX, menuY, x, y, w, h, menuAt, live, open);
		PaneCape.Cape cape = capeMenuShown;
		PaneMenu.item(s, c, tr, menuAt, live, open, 0, PaneMenu.Icon.EDIT, "pane.capectx.name", "Rename", x, y + 4f, w,
			-1f, 0f, () -> openRename(cape));
		boolean waiting = cape.file().equals(armed) && System.currentTimeMillis() < armedUntil;
		PaneMenu.item(s, c, tr, menuAt, live, open, 1, PaneMenu.Icon.DELETE, "pane.capectx.del",
			waiting ? "Click again" : "Delete", x, y + 24f, w, waiting ? armedLeft() : -1f, waiting ? shake() : 0f,
			() -> deleteCape(cape));
		PaneMenu.end(c);
		s.inert = false;
	}

	private void contextMenu(DrawContext c, TextRenderer tr) {
		float open = PaneAnim.approach("pane.ctx", menu != null ? 1f : 0f, 18f);
		if (menu != null) {
			menuShown = menu;
		}
		if (open < 0.02f || menuShown == null) {
			return;
		}
		float w = 112f;
		float h = 3 * 20f + 8f;
		float x = Math.max(4f, Math.min(menuX, s.vw - w - 4f));
		float y = Math.max(4f, Math.min(menuY, s.vh - h - 4f));
		boolean live = menu != null;
		if (live) {
			s.block(0, 0, s.vw, s.vh, this::closeMenu);
			s.block(x, y, w, h, () -> { });
		}
		s.inert = !live;
		PaneMenu.begin(c, menuX, menuY, x, y, w, h, menuAt, live, open);
		PaneWardrobe.Look look = menuShown;
		PaneMenu.item(s, c, tr, menuAt, live, open, 0, PaneMenu.Icon.EDIT, "pane.ctx.edit", "Edit", x, y + 4f, w,
			-1f, 0f, () -> openEdit(look));
		PaneMenu.item(s, c, tr, menuAt, live, open, 1, PaneMenu.Icon.DOWNLOAD, "pane.ctx.down", "Download", x, y + 24f, w,
			-1f, 0f, () -> {
				closeMenu();
				download(look);
			});
		boolean waiting = armed(look);
		PaneMenu.item(s, c, tr, menuAt, live, open, 2, PaneMenu.Icon.DELETE, "pane.ctx.del",
			waiting ? "Click again" : "Delete", x, y + 44f, w, waiting ? armedLeft() : -1f, shake(), () -> {
				if (delete(look)) {
					closeMenu();
				}
			});
		PaneMenu.end(c);
		s.inert = false;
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
		} else if (mode == Mode.CAPE) {
			String next = capeName + add.replaceAll("[^A-Za-z0-9 #_-]", "");
			capeName = next.substring(0, Math.min(40, next.length()));
		}
	}

	private void backspace() {
		if (mode == Mode.ADD && addTab == 1 && !url.isEmpty()) {
			url = url.substring(0, url.length() - 1);
		} else if (mode == Mode.ADD && addTab == 2 && !player.isEmpty()) {
			player = player.substring(0, player.length() - 1);
		} else if (mode == Mode.EDIT && !editName.isEmpty()) {
			editName = editName.substring(0, editName.length() - 1);
		} else if (mode == Mode.CAPE && !capeName.isEmpty()) {
			capeName = capeName.substring(0, capeName.length() - 1);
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
			if (menu != null || capeMenu != null) {
				closeMenu();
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
			} else if (mode == Mode.CAPE) {
				saveName();
			}
		}
		return true;
	}
}
