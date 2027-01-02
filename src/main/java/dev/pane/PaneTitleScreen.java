package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Pane main menu: dark glassmorphic HUD (top bar, media card bottom-left, play card bottom-right) over
 * the miniature world, with your own skin standing in it.
 *
 * Immediate-mode UI: every frame the draw methods register clickable rectangles ({@link #area}), and
 * {@link #mouseClicked} runs the action of the topmost one. Layout is done in "layout units" and the
 * whole HUD is scaled down uniformly on small windows / high GUI scales ({@link #k}).
 */
public class PaneTitleScreen extends Screen {
	static final String[] TABS = {"Play", "Wardrobe", "Screenshots", "Mods", "News"};
	public static final int TAB_WARDROBE = 1;
	static final int TAB_SHOTS = 2;
	public static final int TAB_MODS = 3;
	static final int TAB_NEWS = 4;
	/** Layout is designed for at least this many units; below that everything is scaled down. */
	private static final float MIN_W = 600f;
	private static final float MIN_H = 300f;

	/** What the held mouse button is dragging. */
	enum Drag {
		NONE, SCRUB, VOLUME, SEGMENT, NAV, PLAYER, PREVIEW, BAR, SETTING, EDIT
	}

	private record Hit(float x, float y, float w, float h, Runnable left, Runnable right) {
	}

	interface IconPainter {
		void paint(DrawContext c, float cx, float cy, int color);
	}

	int tab = 0;
	Drag drag = Drag.NONE;
	float pressX;
	float pressY;
	boolean dragMoved;
	/** Where the cursor was when a figure was last turned. */
	private float turnX, turnY;
	boolean mouseDown;

	/** The pause menu we were opened from; null for the main menu. */
	private final Screen back;
	private final PaneWardrobeTab wardrobe = new PaneWardrobeTab(this);
	private final PaneModsTab modsTab = new PaneModsTab(this);
	private long contentAt;
	private int contentDir = 1;
	private int shownTab = -1;
	final PaneSkinDialogs skins = new PaneSkinDialogs(this);
	// the parts of the menu, each in a file of its own
	private final PaneTopBar topBar = new PaneTopBar(this);
	private final PaneMusicCard music = new PaneMusicCard(this);
	private final PanePlayCard playCard = new PanePlayCard(this);
	private final PaneShotsTab shotsTab = new PaneShotsTab(this);
	final PaneAccountMenu accounts = new PaneAccountMenu(this);
	final PaneNewsPanel news = new PaneNewsPanel(this);
	final PaneModsPopup modsPopup = new PaneModsPopup(this);
	private java.util.function.Consumer<Float> setting;
	private float settingX;
	private float settingW = 1f;
	private final Map<String, Float> pills = new HashMap<>();
	/** Set by an action that plays its own sound. */
	boolean ownSound;
	final PaneScroll listScroll = new PaneScroll();
	private PaneScroll barDrag;
	private float barGrab;
	/** While set, only this rectangle {x, y, w, h} reacts to the mouse (scrolled lists). */
	float[] clip;

	String username = "Player";
	Supplier<SkinTextures> skin;

	private final List<Hit> hits = new ArrayList<>();
	float k = 1f;
	boolean inert;
	float vw;
	float vh;
	float mx;
	float my;
	float dt = 0.016f;
	private long lastFrame = System.nanoTime();

	private boolean anchored;
	private float feetX;
	private float feetY;
	private float block;

	private float parX = Float.NaN;
	private float parY = Float.NaN;
	private final PanePlayer player = new PanePlayer();

	/** Wardrobe or mods on top of a world or server: no scene, no play card, Esc goes back. */
	public PaneTitleScreen(Screen back, int tab) {
		super(Text.literal("Pane"));
		this.back = back;
		this.tab = tab;
		wardrobe.setOwn(tab == TAB_WARDROBE);
	}

	public boolean inGame() {
		return back != null;
	}

	public PaneTitleScreen() {
		super(Text.literal("Pane"));
		this.back = null;
		if (PaneWardrobeTab.resume) {
			PaneWardrobeTab.resume = false;
			tab = TAB_WARDROBE;
			wardrobe.setOwn(true);
		}
	}

	private void layout() {
		k = Math.max(0.4f, Math.min(1f, Math.min(this.width / MIN_W, this.height / MIN_H)));
		vw = this.width / k;
		vh = this.height / k;
	}

	@Override
	protected void init() {
		PaneOpenFx.cancel();
		shownAt = 0L;
		layout();
		mouseDown = false; // the release went to the screen that was opened
		PaneSearch.blur();
		drag = Drag.NONE;
		this.username = this.client.getSession().getUsername();
		if (inGame()) {
			wardrobe.loadLooks();
			loadOwnSkin();
			return;
		}
		PaneMedia.start();
		PaneMusic.init();
		PaneNotify.check(shotsTab.refresh(), TAB_SHOTS, TAB_NEWS);
		wardrobe.loadLooks();
		loadOwnSkin();
		playCard.load();
	}

	private void loadOwnSkin() {
		try {
			this.skin = this.client.getSkinProvider().supplySkinTextures(this.client.getGameProfile(), false);
		} catch (Throwable t) {
			this.skin = null;
		}
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return inGame(); // the main menu stays, like the vanilla title screen
	}

	@Override
	public void close() {
		if (inGame()) {
			this.client.setScreen(back);
		}
	}

	/**
	 * The village covers the whole screen, so vanilla's panorama is only drawn when the
	 * "Background" setting is off.
	 */
	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		if (inGame()) {
			// your world stays visible, darkened enough to read the menu
			c.fill(0, 0, this.width, this.height, (int) (0xA0 * enter()) << 24 | 0x0A0C12);
		} else if (!PaneConfig.get().overlay) {
			this.renderPanoramaBackground(c, delta);
		}
	}

	/** When the first frame of this opening was drawn; loading skins must not eat the animation. */
	private long shownAt;

	private float enter() {
		if (!PaneAnim.enabled()) {
			return 1f;
		}
		return shownAt == 0L ? 0f : PaneAnim.easeOut((System.currentTimeMillis() - shownAt) / 380f);
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		layout();
		mx = mouseX / k;
		my = mouseY / k;
		turnFigure();
		PaneUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		hits.clear();
		tip = null;
		PaneUi.alpha = 1f;
		if (tab != shownTab) {
			if (shownTab >= 0) {
				changeContent(tab > shownTab ? 1 : -1);
			}
			shownTab = tab;
		}

		TextRenderer tr = this.textRenderer;
		// before anything of our own is drawn
		modsPopup.collect(c);
		parX = ease(parX, PaneAnim.clamp01(mouseX / (float) Math.max(1, this.width)) * 2f - 1f, 4f);
		parY = ease(parY, PaneAnim.clamp01(mouseY / (float) Math.max(1, this.height)) * 2f - 1f, 4f);

		if (inGame() && shownAt == 0L) {
			shownAt = System.currentTimeMillis();
			PaneAnim.screenOpened();
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		if (inGame()) {
			// the whole page rises and grows into place
			float in = enter();
			c.getMatrices().translate(vw / 2f, vh / 2f + (1f - in) * 26f);
			c.getMatrices().scale(0.9f + 0.1f * in, 0.9f + 0.1f * in);
			c.getMatrices().translate(-vw / 2f, -vh / 2f);
		}
		boolean village = !inGame() && PaneConfig.get().overlay;
		if (village) {
			PaneScene.draw(c, vw, vh, parX, parY);
		}
		// where the player stands: in the village, or simply in the middle of the vanilla background
		// your live skin lives in the background world, so it goes with the "Background" setting
		anchored = village && PaneScene.ready;
		feetX = PaneScene.playerX;
		feetY = PaneScene.playerY;
		block = PaneScene.block;
		if (tab == 0 && !inGame()) {
			figure(c);
		}
		if (village) {
			PaneScene.weather(c, vw, vh);
		}
		// soft dark gradients so the HUD stays readable
		if (!inGame()) {
			c.fillGradient(0, 0, (int) Math.ceil(vw), (int) (vh * 0.2f), 0x90070918, 0x00070918);
			c.fillGradient(0, (int) (vh * 0.75f), (int) Math.ceil(vw), (int) Math.ceil(vh), 0x00070918, 0x90070918);
		}

		// while the popup or dropdown is open nothing underneath may react to the mouse
		float realX = mx;
		float realY = my;
		if (layerOpen()) {
			mx = -1000f;
			my = -1000f;
		}

		if (inGame()) {
			topBar.gameBar(c, tr);
		} else {
			nameTag(c, tr);
			topBar.topBar(c, tr);
			music.leftStack(c, tr);
		}
		if (tab == 0) {
			playCard.playCard(c, tr);
		} else {
			// while another layer is open the lists still draw, but register nothing
			inert = layerOpen();
			if (tab == TAB_SHOTS) {
				shotsTab.shotsPanel(c, tr);
			} else if (tab == TAB_WARDROBE) {
				wardrobe.render(c, tr);
			} else if (tab == TAB_NEWS) {
				news.newsPanel(c, tr);
			} else {
				modsTab.draw(c, tr);
			}
			inert = false;
		}
		mx = realX;
		my = realY;
		if (tab == TAB_WARDROBE) {
			skins.render(c, tr);
		}
		shotsTab.shotContextMenu(c, tr);
		news.notesPopup(c, tr);
		accounts.accountMenu(c, tr);
		modsPopup.modsPopup(c, tr);
		dupeCard(c, tr);
		accounts.accountPopup(c, tr);
		PaneDrop.draw(c, tr, vw, vh, realX, realY);
		PaneToast.draw(c, tr, vw, vh, realX, realY);
		PaneOpenFx.draw(c, vw, vh);
		tooltip(c, tr);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	/** A popup or menu lies over the page. */
	private boolean layerOpen() {
		return PaneDrop.open() || accounts.popupOpen() || accounts.menuOpen() || modsPopup.open() || news.open()
			|| shotsTab.menuOpen() || skins.blocking();
	}

	/** Asked once per mod: it does what Pane already does, do you still want it? */
	private void dupeCard(DrawContext c, TextRenderer tr) {
		if (layerOpen()
				|| !(tab == TAB_MODS || tab == 0 && !inGame())) {
			return;
		}
		PaneMods.Info mod = PaneDupes.ask();
		if (mod == null) {
			return;
		}
		float w = 214f;
		float x = vw - w - 12f;
		float y = 44f;
		PaneUi.alpha = PaneAnim.openProgress(200f, 300f);
		PaneUi.glass(c, x, y, w, 58f, 10f, 0xF5151821, PaneUi.fade(PaneUi.accent(), 0.7f));
		block(x, y, w, 58f, () -> {
		});
		PaneUi.text(c, tr, fit(tr, mod.name(), w - 20f, 0.95f), x + 10f, y + 8f, PaneUi.TEXT, 0.95f, true, false);
		PaneUi.text(c, tr, fit(tr, "Pane has this: " + PaneDupes.feature(mod), w - 20f, 0.75f), x + 10f, y + 21f,
			PaneUi.TEXT_DIM, 0.75f, false, false);
		popupButton(c, tr, "pane.dupe.delete", "Delete mod", x + 10f, y + 35f, 92f, true, () -> {
			String problem = PaneRemover.remove(mod.id());
			PaneDupes.answered(mod.id());
			say(problem != null ? problem : mod.name() + " is removed when you close the game");
		});
		popupButton(c, tr, "pane.dupe.keep", "Keep it", x + w - 102f, y + 35f, 92f, false,
			() -> PaneDupes.answered(mod.id()));
		PaneUi.alpha = 1f;
	}

	/** Smoothly follows 0 or 1; used for everything that needs a way in AND a way out without bouncing. */
	float fadeTo(String id, boolean on) {
		return PaneAnim.approach(id.intern(), on ? 1f : 0f, 14f);
	}

	/** Your skin, standing in the world. Drag to turn it around, click to make it jump. */
	private void figure(DrawContext c) {
		if (!anchored || skin == null) {
			return;
		}
		float unit = block * 0.115f;
		float px = feetX;
		float py = feetY;
		float headY = py - 28f * unit * 0.85f;
		if (!accounts.popupOpen() && !accounts.menuOpen() && !modsPopup.open() && !news.open()) {
			area("pane.figure", px - 9f * unit, py - 32f * unit, 18f * unit, 34f * unit, () -> {
				drag = Drag.PLAYER;
				pressX = turnX = mx;
				pressY = turnY = my;
				dragMoved = false;
			}, null);
		}
		try {
			SkinTextures textures = skin.get();
			Identifier picked = PaneWardrobe.worn(username);
			player.draw(c, picked != null ? picked : textures.body().texturePath(),
				picked != null ? PaneWardrobe.wornSlim(username) : textures.model() == PlayerSkinType.SLIM, px, py, unit,
				(mx - vw / 2f) / (vw * 0.55f), (my - vh / 2f) / vh, dt);
		} catch (Throwable t) {
			skin = null; // never let a broken skin take the menu down
		}
	}

	/** Dark pill above the player's head: [Username] [You]. */
	private void nameTag(DrawContext c, TextRenderer tr) {
		float p = Math.min(fadeTo("pane.tag", tab == 0), PaneAnim.openProgress(220f, 420f));
		if (p < 0.02f || !anchored || skin == null) {
			return;
		}
		int accent = PaneUi.accent();
		PaneUi.alpha = p;
		String name = fit(tr, username, 130f, 1f);
		float nameW = PaneUi.width(tr, name, 1f, true);
		float youW = PaneUi.width(tr, "You", 0.8f, false);
		float h = 17f;
		float w = 9f + nameW + 6f + youW + 10f + 4f;
		float x = feetX - w / 2f;
		float y = feetY - 31f * block * 0.115f - 20f + (1f - p) * 6f;
		PaneUi.glass(c, x, y, w, h, 8.5f, 0xD00F1117, 0x2EFFFFFF);
		PaneUi.text(c, tr, name, x + 9f, y + h / 2f - 4.5f, PaneUi.TEXT, 1f, true, false);
		float px0 = x + 9f + nameW + 6f;
		PaneUi.rrect(c, px0, y + 3.5f, youW + 10f, h - 7f, 5f, PaneUi.fade(accent, 0.30f));
		PaneUi.rrectBorder(c, px0, y + 3.5f, youW + 10f, h - 7f, 5f, 1f, PaneUi.fade(accent, 0.85f));
		PaneUi.text(c, tr, "You", px0 + 5f, y + h / 2f - 3.6f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.6f), 0.8f, false, false);
		PaneUi.alpha = 1f;
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		float cx = (float) click.x() / k;
		float cy = (float) click.y() / k;
		int button = click.button();
		mx = cx;
		my = cy;
		mouseDown = button == 0;
		if (PaneToast.click(cx, cy) || PaneDrop.click(cx, cy)) {
			click(1.0f);
			return true;
		}
		PaneSearch.blur();
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (cx >= h.x() && cx < h.x() + h.w() && cy >= h.y() && cy < h.y() + h.h()) {
				Runnable r = button == 0 ? h.left() : (button == 1 ? h.right() : null);
				if (r != null) {
					ownSound = false;
					r.run();
					if (!ownSound) {
						click(1.0f);
					}
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	/** The mouse went down on a figure: remember where. */
	void grabFigure() {
		pressX = turnX = mx;
		pressY = turnY = my;
	}

	/**
	 * Turns the figure that is held by following the cursor every frame. Drag events do not always arrive (then a
	 * drag counted as a click and the figure only jumped).
	 */
	private void turnFigure() {
		if (drag != Drag.PREVIEW && drag != Drag.PLAYER) {
			return;
		}
		if (Math.abs(mx - pressX) > 2.5f || Math.abs(my - pressY) > 2.5f) {
			dragMoved = true;
		}
		if (drag == Drag.PREVIEW) {
			wardrobe.turn(mx - turnX, my - turnY);
		} else {
			player.yaw += (mx - turnX) * 0.03f;
		}
		turnX = mx;
		turnY = my;
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		float x = (float) click.x() / k;
		if (Math.abs(x - pressX) > 2.5f) {
			dragMoved = true;
		}
		switch (drag) {
			case SCRUB -> music.dragSeek(x);
			case VOLUME -> music.dragVolume(x);
			case SEGMENT -> playCard.drag(x);
			case NAV -> topBar.drag(x);
			case SETTING -> {
				setting.accept(PaneAnim.clamp01((x - settingX) / settingW));
				PaneSound.slide((x - settingX) / settingW);
			}
			case BAR -> barDrag.drag((float) click.y() / k, barGrab);
			case PREVIEW, PLAYER -> {
				// turned in render(), see turnFigure
			}
			case EDIT -> skins.yaw += (float) deltaX / k * 0.03f;
			default -> {
				return super.mouseDragged(click, deltaX, deltaY);
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		mouseDown = false;
		Drag was = drag;
		drag = Drag.NONE;
		switch (was) {
			case BAR, EDIT -> {
			}
			case PREVIEW -> {
				if (!dragMoved) {
					wardrobe.poke();
				}
			}
			case SETTING -> PaneConfig.save();
			case SCRUB -> music.releaseSeek();
			case VOLUME -> music.releaseVolume();
			case SEGMENT -> playCard.release();
			case NAV -> topBar.release();
			case PLAYER -> {
				if (!dragMoved) {
					player.jump();
				}
			}
			default -> {
				return super.mouseReleased(click);
			}
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (PaneDrop.open()) {
			PaneDrop.wheel(vertical);
			return true;
		}
		if (accounts.menuOpen()) {
			accounts.wheel(vertical);
			return true;
		}
		if (modsPopup.open()) {
			modsPopup.wheel(vertical);
			return true;
		}
		if (news.open()) {
			news.wheel(vertical);
			return true;
		}
		if (skins.blocking()) {
			skins.closeMenu();
			return true;
		}
		if (tab == TAB_SHOTS && shotsTab.wheel(vertical)) {
			return true;
		}
		if (tab == TAB_MODS && modsTab.wheel((float) x / k, vertical)) {
			return true;
		}
		if (tab == TAB_SHOTS || tab == TAB_WARDROBE || tab == TAB_NEWS || tab == TAB_MODS) {
			listScroll.wheel(vertical);
			return true;
		}
		return super.mouseScrolled(x, y, horizontal, vertical);
	}

	@Override
	public boolean charTyped(CharInput input) {
		if (skins.charTyped(input)) {
			return true;
		}
		if (tab == TAB_WARDROBE && wardrobe.search.charTyped(input) || tab == TAB_MODS && modsTab.charTyped(input)) {
			return true;
		}
		return super.charTyped(input);
	}

	float uiScale() {
		return k;
	}

	/** Jars dragged onto the installed mod list go into the mods folder, after a check. */
	@Override
	public void onFilesDropped(List<java.nio.file.Path> paths) {
		if (tab == TAB_MODS && modsTab.showingInstalled()) {
			PaneDrop.start(paths, PaneStore.Kind.MOD, PaneJars.modsDir());
		} else {
			PaneToast.info("Drop mods on Mods > Installed");
		}
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (PaneDrop.open()) {
			if (input.isEscape()) {
				PaneDrop.close();
			}
			return true;
		}
		if (skins.keyPressed(input)) {
			return true;
		}
		if (tab == TAB_WARDROBE && wardrobe.search.keyPressed(input)) {
			return true;
		}
		if (tab == TAB_MODS && modsTab.keyPressed(input)) {
			return true;
		}
		if (input.isEscape() && news.open()) {
			news.close();
			return true;
		}
		if (input.isEscape() && accounts.popupOpen()) {
			accounts.cancelPopup();
			return true;
		}
		if (input.isEscape() && shotsTab.menuOpen()) {
			shotsTab.closeMenu();
			return true;
		}
		if (input.isEscape() && modsPopup.open()) {
			modsPopup.close();
			return true;
		}
		if (input.isEscape() && accounts.menuOpen()) {
			accounts.closeMenu();
			return true;
		}
		if (input.isEscape() && !inGame()) {
			openOptions();
			return true;
		}
		return super.keyPressed(input);
	}

	void say(String message) {
		accounts.status(message);
		if (message.startsWith("Could not") || message.contains("could not")) {
			PaneToast.error("Something went wrong", message);
		} else {
			PaneToast.info(message);
		}
	}

	void folderButton(DrawContext c, String id, float x, float y, java.io.File folder) {
		PaneUi.rrect(c, x, y, 20f, 20f, 6f, PaneUi.FIELD);
		iconButton(c, id, x, y, 20f, () -> Util.getOperatingSystem().open(folder), null, (d, cx, cy, col) -> {
			PaneUi.rrect(d, cx - 6f, cy - 5f, 6f, 4f, 1.2f, col);
			PaneUi.rrect(d, cx - 6f, cy - 3f, 12f, 8f, 1.6f, col);
		}, PaneUi.TEXT);
	}

	void popupButton(DrawContext c, TextRenderer tr, String id, String label, float x, float y, float w,
			boolean primary, Runnable action) {
		float hv = area(id, x, y, w, 20f, action, null);
		float g = grow(id, x, y, w, 20f);
		int fill = primary ? PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.12f * hv) : PaneUi.fade(0x40FFFFFF, 0.45f + 0.4f * hv);
		PaneUi.rrect(c, x - g, y - g, w + 2 * g, 20f + 2 * g, 8f, fill);
		centered(c, tr, label, x + w / 2f, y + 10f - 3.9f * 0.95f, 0xFFFFFFFF, 0.95f, primary);
	}

	void centered(DrawContext c, TextRenderer tr, String s, float cx, float y, int color, float scale, boolean bold) {
		PaneUi.text(c, tr, s, cx - PaneUi.width(tr, s, scale, bold) / 2f, y, color, scale, bold, false);
	}

	/** Extra size for a button background: bounces out on hover and squeezes while pressed. */
	float grow(String id, float x, float y, float w, float h) {
		boolean hot = over(x, y, w, h);
		return PaneAnim.spring(("grow." + id).intern(), hot ? (mouseDown ? -1.2f : 1.6f) : 0f);
	}

	/** Like block, but only for the left button. */
	void hit(float x, float y, float w, float h, Runnable left) {
		hits.add(new Hit(x, y, w, h, left, null));
	}

	/** Builds the screen again, after switching account. */
	void reload() {
		clearAndInit();
	}

	/** Where a screenshot's thumbnail is, for the viewer to grow out of; null when it is not on screen. */
	float[] shotRect(File file) {
		return shotsTab.shotRect(file);
	}

	void block(float x, float y, float w, float h, Runnable action) {
		hits.add(new Hit(x, y, w, h, action, action));
	}

	void changeContent(int dir) {
		contentDir = dir;
		contentAt = System.currentTimeMillis();
		skins.closeMenu();
	}

	float ease(float cur, float target, float speed) {
		if (Float.isNaN(cur) || !PaneAnim.enabled()) {
			return target;
		}
		return cur + (target - cur) * (1f - (float) Math.exp(-dt * speed));
	}

	boolean over(float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** Whether the mouse is really on this rectangle, inside the list it belongs to. */
	boolean hovering(float x, float y, float w, float h) {
		boolean inClip = clip == null || mx >= clip[0] && mx < clip[0] + clip[2] && my >= clip[1]
			&& my < clip[1] + clip[3];
		return !inert && inClip && over(x, y, w, h);
	}

	float area(String id, float x, float y, float w, float h, Runnable left, Runnable right) {
		if (clip != null) {
			float x2 = Math.min(x + w, clip[0] + clip[2]);
			float y2 = Math.min(y + h, clip[1] + clip[3]);
			x = Math.max(x, clip[0]);
			y = Math.max(y, clip[1]);
			w = Math.max(0f, x2 - x);
			h = Math.max(0f, y2 - y);
		}
		boolean hot = !inert && over(x, y, w, h);
		if (!inert && w > 0f && h > 0f && (left != null || right != null)) {
			hits.add(new Hit(x, y, w, h, left, right));
		}
		return PaneAnim.approach(id.intern(), hot ? 1f : 0f, 16f);
	}

	String fit(TextRenderer tr, String s, float maxW, float scale) {
		if (PaneUi.width(tr, s, scale, false) <= maxW) {
			return s;
		}
		int end = s.length();
		while (end > 0 && PaneUi.width(tr, s.substring(0, end) + "...", scale, false) > maxW) {
			end--;
		}
		return s.substring(0, end) + "...";
	}

	void head(DrawContext c, Supplier<SkinTextures> textures, float x, float y, float size) {
		// your own face follows the skin you just picked, without a restart
		Identifier picked = textures != null && textures == skin ? PaneWardrobe.worn(username) : null;
		if (picked != null) {
			PaneFace.draw(c, picked, x, y, size, 4f);
			return;
		}
		if (textures != null) {
			try {
				PaneFace.draw(c, textures.get().body().texturePath(), x, y, size, 4f);
				return;
			} catch (Throwable ignored) {
			}
		}
		PaneUi.rrect(c, x, y, size, size, 4f, 0xFF3A4156);
	}

	private String tip;
	private float tipX;
	private float tipY;

	String tipFor(String id) {
		return switch (id) {
			case "pane.bell" -> "Notifications";
			case "pane.mods" -> "Mod buttons";
			case "pane.settings" -> "Options (right-click: Pane)";
			case "pane.full" -> this.client.getWindow().isFullscreen() ? "Exit fullscreen" : "Fullscreen";
			case "pane.restart" -> "Restart game";
			case "pane.quit" -> "Quit game";
			case "pane.mute" -> "Mute / unmute";
			case "pane.cover.full" -> "Full screen";
			case "pane.music.prev" -> "Previous";
			case "pane.music.next" -> "Next";
			case "pane.music.play" -> "Play / pause";
			case "pane.music.shuffle" -> PaneMusic.shuffle() ? "Shuffle: on" : "Shuffle: off";
			case "pane.music.repeat" -> PaneMusic.repeat() ? "Repeat song: on" : "Repeat song: off";
			case "pane.music.folder" -> music.media() != null ? "Show where it plays" : "Open music folder";
			case "pane.shots.folder" -> "Open screenshots folder";
			case "pane.ward.folder" -> "Open skin folder";
			case "pane.ward.refresh" -> "Refresh the list";
			case "pane.ward.add" -> "Add a skin";
			case "pane.ward.addcape" -> "Add a cape (64x32 PNG)";
			case "pane.ward.import" -> "Only adds skins that are not in your list yet";
			case "pane.ward.reset" -> "Reset position";
			case "pane.mods.web" -> "Open website";
			case "pane.mods.editor" -> "HUD editor";
			default -> null;
		};
	}

	void hint(String id, float x, float y, float w, float h) {
		if (!inert && over(x, y, w, h) && tipFor(id) != null) {
			tip = tipFor(id);
			tipX = x + w / 2f;
			tipY = y + h;
		}
	}

	private void tooltip(DrawContext c, TextRenderer tr) {
		if (tip == null) {
			return;
		}
		float w = PaneUi.width(tr, tip, 0.8f, false) + 10f;
		float x = Math.max(2f, Math.min(vw - w - 2f, tipX - w / 2f));
		float y = tipY + 16f > vh ? tipY - 36f : tipY + 5f;
		float in = PaneAnim.appear(("tip:" + tip).hashCode(), 14f);
		y += (1f - in) * -4f;
		PaneUi.alpha = in;
		PaneUi.rrect(c, x, y, w, 14f, 5f, 0xF0151821);
		centered(c, tr, tip, x + w / 2f, y + 3.5f, PaneUi.TEXT, 0.8f, false);
		PaneUi.alpha = 1f;
	}

	void iconButton(DrawContext c, String id, float x, float y, float size, Runnable left, Runnable right,
			IconPainter painter, int hoverColor) {
		hint(id, x, y, size, size);
		float h = area(id, x, y, size, size, left, right);
		float g = grow(id, x, y, size, size);
		PaneUi.rrect(c, x - g, y - g, size + 2 * g, size + 2 * g, 6f + g, PaneUi.fade(0x2AFFFFFF, h));
		int col = PaneRender.lerp(PaneUi.TEXT_DIM, hoverColor, h);
		PaneUi.iconScale = 1f + 0.22f * h;
		painter.paint(c, x + size / 2f, y + size / 2f, col);
		PaneUi.iconScale = 1f;
	}

	/** An L shape from (x + armX, y) via a rounded corner to (x, y + armY). */
	void roundCorner(DrawContext c, float x, float y, float armX, float armY, float radius, float thick, int color) {
		float dx = Math.signum(armX);
		float dy = Math.signum(armY);
		float r = Math.min(radius, Math.abs(armX));
		PaneUi.line(c, x + armX, y, x + dx * r, y, thick, color);
		float lastX = x + dx * r;
		float lastY = y;
		for (int i = 1; i <= 5; i++) {
			double a = Math.PI / 2 * i / 5;
			float nx = x + dx * r * (1f - (float) Math.sin(a));
			float ny = y + dy * r * (1f - (float) Math.cos(a));
			PaneUi.line(c, lastX, lastY, nx, ny, thick, color);
			lastX = nx;
			lastY = ny;
		}
		PaneUi.line(c, x, y + dy * r, x, y + armY, thick, color);
	}

	void openOptions() {
		this.client.setScreen(new OptionsScreen(this, this.client.options));
	}

	void openPaneSettings() {
		this.client.setScreen(new PaneSettingsScreen(this));
	}

	void beginList(DrawContext c, float x, float y, float w, float h) {
		clip = new float[] {x, y, w, h};
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
	}

	/** Inside a list: nothing shows or reacts outside this band until endBand gets the returned value back. */
	float[] beginBand(DrawContext c, float y, float h) {
		float[] outer = clip;
		float top = Math.max(y, outer[1]);
		float bottom = Math.max(top, Math.min(y + h, outer[1] + outer[3]));
		clip = new float[] {outer[0], top, outer[2], bottom - top};
		c.enableScissor((int) Math.floor(outer[0]), (int) Math.floor(top), (int) Math.ceil(outer[0] + outer[2]),
			(int) Math.ceil(bottom));
		return outer;
	}

	void endBand(DrawContext c, float[] outer) {
		c.disableScissor();
		clip = outer;
	}

	void endList(DrawContext c) {
		c.disableScissor();
		clip = null;
	}

	void scrollBar(DrawContext c, PaneScroll scroll, float x, float y, float h) {
		scroll.bar(c, x, y, h, drag == Drag.BAR && barDrag == scroll);
		if (scroll.max > 0f) {
			area("pane.bar." + (int) x, x - 4f, y, 11f, h, () -> {
				drag = Drag.BAR;
				barDrag = scroll;
				barGrab = scroll.grab(my);
				scroll.drag(my, barGrab);
			}, null);
		}
	}

	/** The panel right of the music card; returns {x, y, w, h}. The box itself stays put while tabs change. */
	float[] panel(DrawContext c, TextRenderer tr, String title) {
		float[] r = {178f, 46f, vw - 188f, vh - 56f};
		if (inGame()) {
			// no music card next to it, so the panel sits in the middle
			r[2] = Math.min(vw - 20f, 520f);
			r[0] = (vw - r[2]) / 2f;
		}
		PaneUi.alpha = PaneAnim.openProgress(0f, 260f);
		PaneUi.glass(c, r[0], r[1], r[2], r[3], 10f);
		PaneUi.alpha *= 0.35f + 0.65f * contentProgress();
		PaneUi.text(c, tr, title, r[0] + 12f, r[1] + 12f, PaneUi.TEXT, 1.15f, true, false);
		PaneUi.alpha = PaneAnim.openProgress(0f, 260f);
		return r;
	}

	/** 0..1 since the content changed, fast at the start and soft at the end. */
	float contentProgress() {
		if (!PaneAnim.enabled()) {
			return 1f;
		}
		float t = PaneAnim.clamp01((System.currentTimeMillis() - contentAt) / 260f);
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	/** New content slides in from the side of the tab that was picked and fades up, clipped to this box. */
	void beginContent(DrawContext c, float x, float y, float w, float h) {
		float p = contentProgress();
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * 22f * contentDir, 0f);
		PaneUi.alpha = PaneAnim.openProgress(0f, 260f) * p;
	}

	void endContent(DrawContext c) {
		c.getMatrices().popMatrix();
		c.disableScissor();
		PaneUi.alpha = PaneAnim.openProgress(0f, 260f);
	}

	/** A small segmented control; the highlight glides to the pick, which runs with the clicked index. */
	void choice(DrawContext c, TextRenderer tr, String id, String[] labels, int active, float x, float y,
			float cell, java.util.function.IntConsumer pick) {
		float gap = 4f;
		PaneUi.rrect(c, x, y, cell * labels.length + gap * (labels.length - 1) + 4f, 20f, 7f, PaneUi.FIELD);
		float pos = ease(pills.getOrDefault(id, (float) active), active, 14f);
		pills.put(id, pos);
		PaneUi.rrect(c, x + 2f + pos * (cell + gap), y + 2f, cell, 16f, 5f, PaneUi.fade(PaneUi.accent(), 0.55f));
		for (int i = 0; i < labels.length; i++) {
			final int index = i;
			float cx = x + 2f + i * (cell + gap);
			float hv = area(id + i, cx, y + 2f, cell, 16f, () -> pick.accept(index), null);
			float on = PaneAnim.clamp01(1f - Math.abs(pos - i));
			PaneUi.rrect(c, cx, y + 2f, cell, 16f, 5f, PaneUi.fade(0x26FFFFFF, hv * (1f - on)));
			centered(c, tr, labels[i], cx + cell / 2f, y + 10f - 3.9f * 0.85f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on),
				0.85f, false);
		}
	}

	float settingSlider(DrawContext c, TextRenderer tr, String id, String label, String value, float x, float y,
			float w, float frac, java.util.function.Consumer<Float> set) {
		PaneUi.text(c, tr, label, x + 10f, y + 6f, PaneUi.TEXT, 0.85f, false, false);
		float bx = x + 66f;
		float bw = Math.max(20f, w - 122f);
		PaneUi.text(c, tr, value, bx + bw + 8f, y + 6f, PaneUi.TEXT_DIM, 0.75f, false, false);
		slider(c, id, bx, y + 10f, bw, PaneAnim.clamp01(frac), drag == Drag.SETTING, () -> {
			drag = Drag.SETTING;
			setting = set;
			settingX = bx;
			settingW = bw;
			set.accept(PaneAnim.clamp01((mx - bx) / bw));
			ownSound = PaneConfig.get().sliderSounds;
			PaneSound.slide((mx - bx) / bw);
		});
		return y + 20f;
	}

	float settingButton(DrawContext c, TextRenderer tr, String id, String label, String value, float x, float y,
			float w, Runnable run) {
		float hv = area(id, x + 5f, y + 1f, w - 14f, 18f, run, null);
		PaneUi.rrect(c, x + 5f, y + 1f, w - 14f, 18f, 6f, PaneUi.fade(0x30FFFFFF, 0.45f + 0.55f * hv));
		PaneUi.text(c, tr, label, x + 10f, y + 6f, PaneUi.TEXT, 0.85f, false, false);
		PaneUi.text(c, tr, value, x + w - 14f - PaneUi.width(tr, value, 0.75f, false), y + 6.5f, PaneUi.TEXT_DIM,
			0.75f, false, false);
		return y + 20f;
	}

	float settingSwitch(DrawContext c, TextRenderer tr, String id, String label, float x, float y, float w,
			boolean on, Runnable flip) {
		float hv = area(id, x + 5f, y + 1f, w - 14f, 18f, () -> {
			flip.run();
			PaneConfig.save();
		}, null);
		PaneUi.rrect(c, x + 5f, y + 1f, w - 14f, 18f, 6f, PaneUi.fade(0x20FFFFFF, hv));
		PaneUi.text(c, tr, label, x + 10f, y + 6f, PaneUi.TEXT, 0.85f, false, false);
		PaneUi.toggle(c, id, x + w - 37f, y + 3.5f, on);
		return y + 20f;
	}

	void click(float pitch) {
		PaneSound.click(pitch);
	}

	void cardButton(DrawContext c, String id, float x, float y, boolean bin, Runnable action) {
		float hv = area(id, x, y, 13f, 13f, action, null);
		float in = PaneAnim.appear(id.hashCode(), 16f);
		float alpha = PaneUi.alpha;
		PaneUi.alpha = alpha * in;
		y -= (1f - in) * 5f;
		float g = 1.2f * hv;
		int back = bin ? PaneRender.lerp(0xE0151821, PaneUi.RED, hv) : PaneRender.lerp(0xE0151821, PaneUi.accent(), hv);
		PaneUi.rrect(c, x - g, y - g, 13f + 2f * g, 13f + 2f * g, 4f + g, back);
		float cx = x + 6.5f;
		float cy = y + 6.5f;
		if (bin) {
			PaneUi.line(c, cx - 3.5f, cy - 2f, cx + 3.5f, cy - 2f, 0.9f, PaneUi.TEXT);
			PaneUi.line(c, cx - 1.2f, cy - 3.5f, cx + 1.2f, cy - 3.5f, 0.9f, PaneUi.TEXT);
			PaneUi.line(c, cx - 2.5f, cy - 2f, cx - 2f, cy + 3.5f, 0.9f, PaneUi.TEXT);
			PaneUi.line(c, cx - 2f, cy + 3.5f, cx + 2f, cy + 3.5f, 0.9f, PaneUi.TEXT);
			PaneUi.line(c, cx + 2f, cy + 3.5f, cx + 2.5f, cy - 2f, 0.9f, PaneUi.TEXT);
		} else {
			PaneUi.line(c, cx - 3f, cy + 3f, cx + 2.5f, cy - 2.5f, 2f, PaneUi.TEXT);
			PaneUi.line(c, cx - 3.5f, cy + 3.5f, cx - 2.5f, cy + 2.5f, 0.8f, PaneUi.TEXT);
		}
		PaneUi.alpha = alpha;
	}

	/** For the skin dialogs. */
	void loadLooks() {
		wardrobe.loadLooks();
	}

	void slider(DrawContext c, String id, float x, float mid, float w, float frac, boolean held, Runnable press) {
		area(id, x - 4f, mid - 6f, w + 8f, 12f, press, null);
		float fat = fadeTo(id + ".fat", held || over(x - 4f, mid - 6f, w + 8f, 12f));
		float th = 2.6f + 1.4f * fat;
		PaneUi.rrect(c, x, mid - th / 2f, w, th, th / 2f, 0x2EFFFFFF);
		PaneUi.rrect(c, x, mid - th / 2f, Math.max(th, w * frac), th, th / 2f, PaneUi.accent());
		PaneUi.disc(c, x + w * frac, mid, 2.2f + 1.6f * fat, 0xFFFFFFFF);
	}

}
