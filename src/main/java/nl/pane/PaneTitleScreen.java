package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.io.File;
import java.net.URI;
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
	private static final String[] TABS = {"Play", "Wardrobe", "Screenshots", "Mods", "News"};
	public static final int TAB_WARDROBE = 1;
	private static final int TAB_SHOTS = 2;
	public static final int TAB_MODS = 3;
	private static final int TAB_NEWS = 4;
	/** Layout is designed for at least this many units; below that everything is scaled down. */
	private static final float MIN_W = 600f;
	private static final float MIN_H = 300f;

	/** What the held mouse button is dragging. */
	enum Drag {
		NONE, SCRUB, VOLUME, SEGMENT, NAV, PLAYER, PREVIEW, BAR, SETTING, EDIT
	}

	private record Hit(float x, float y, float w, float h, Runnable left, Runnable right) {
	}

	private interface IconPainter {
		void paint(DrawContext c, float cx, float cy, int color);
	}

	// ---- state
	private int tab = 0;
	private boolean multiplayer = false;
	private int savedServers = 0;
	private String firstServer = null;
	/** Folder and shown name of the world played last; null without worlds. */
	private String lastWorld;
	private String lastWorldName;
	Drag drag = Drag.NONE;
	private float scrub;
	private float barX;
	private float barW = 1f;
	private float volX;
	private float volW = 1f;
	private float pressX;
	private boolean dragMoved;
	// segmented toggle and nav underline, both draggable
	private float segX;
	private float segW = 1f;
	private float segDrag;
	private boolean segPressed;
	private final float[] tabCenter = new float[TABS.length];
	private final float[] tabWidth = new float[TABS.length];
	private int navPressed;
	private float navDrag;
	private boolean mouseDown;

	// mod buttons popup, screenshots, wardrobe and news
	private boolean modsOpen;
	private List<PaneModButtons.Entry> modButtons = List.of();
	/** Collecting needs a frame to draw in, so it happens at the start of the next one. */
	private boolean modButtonsPending;
	private List<File> shots = List.of();
	private File shotMenu;
	private float shotMenuX;
	private float shotMenuY;
	private long shotMenuAt;
	/** Kept while the menu fades out. */
	private File shotMenuShown;
	/** The screenshot that waits for the second click that really deletes it. */
	private File shotArmed;
	private long shotArmedUntil;
	/** The screenshot that was just deleted, while it is still falling apart. */
	private File shotGhost;
	private float[] shotGhostAt;
	private long shotGhostSince;
	/** The pause menu we were opened from; null for the main menu. */
	private final Screen back;
	private List<PaneWardrobe.Look> looks = List.of();
	/** Where each skin card is drawn right now: {x, y, pop-in}. */
	private final java.util.Map<String, float[]> cardAt = new java.util.HashMap<>();
	private boolean ownWardrobe;
	private String looksSignature = "";
	private long looksChecked;
	private long essentialChecked;
	/** Set while Essential has not loaded its skins yet; the import then runs by itself once it has. */
	private static boolean essentialPending;
	/** Set when leaving for Essential's wardrobe, so coming back lands on ours again. */
	private static boolean resumeWardrobe;
	private boolean importing;
	// 3D models in the wardrobe
	private final PanePlayer cardModel = new PanePlayer();
	private final PanePlayer previewModel = new PanePlayer();
	private float previewYaw = 0.45f;
	private float previewPitch = 0.2f;
	// mods tab: our own client mods, and everything that is installed
	private boolean installedMods;
	private boolean showLibraries;
	private String selectedMod;
	private long detailAt;
	/** When and in which direction the content of the panel last changed. */
	private long contentAt;
	private int contentDir = 1;
	private int shownTab = -1;
	private final PaneSkinDialogs skins = new PaneSkinDialogs(this);
	private boolean notesOpen;
	/** Unread at the moment the list was opened, so they stay marked while it is open. */
	private int notesFresh;
	private final PaneScroll notesScroll = new PaneScroll();
	private float bellRight;
	private long refreshedAt;
	private long previewResetAt;
	private java.util.function.Consumer<Float> setting;
	private float settingX;
	private float settingW = 1f;
	private final Map<String, Float> pills = new HashMap<>();
	// screenshot grid: cards glide to their new place when the number per row changes
	private final Map<File, float[]> shotCards = new HashMap<>();
	private long shotColumnsAt;
	/** Set by an action that plays its own sound. */
	boolean ownSound;
	private final PaneScroll modsScroll = new PaneScroll();
	private final PaneScroll listScroll = new PaneScroll();
	private PaneScroll barDrag;
	private float barGrab;
	/** While set, only this rectangle {x, y, w, h} reacts to the mouse (scrolled lists). */
	private float[] clip;

	// account dropdown + "add account" popup
	private boolean menuOpen;
	private float pillRight;
	private float unmuted = 0.5f;
	private int menuScroll;
	private boolean popup;
	private boolean busy;
	private String code;
	private long copiedAt;
	private String website;
	private String status = "";
	private long statusUntil;
	/** Raised on cancel, so an old sign-in thread stops and can no longer change this screen. */
	private int attempt;
	private String username = "Player";
	private Supplier<SkinTextures> skin;

	// ---- per-frame
	private final List<Hit> hits = new ArrayList<>();
	private float k = 1f;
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

	// ---- smoothed values
	private float segPos = Float.NaN;
	private float parX = Float.NaN;
	private float parY = Float.NaN;
	private final PanePlayer player = new PanePlayer();
	private float ulX = Float.NaN;
	private float ulW = Float.NaN;

	/** Wardrobe or mods on top of a world or server: no scene, no play card, Esc goes back. */
	public PaneTitleScreen(Screen back, int tab) {
		super(Text.literal("Pane"));
		this.back = back;
		this.tab = tab;
		this.ownWardrobe = tab == TAB_WARDROBE;
	}

	public boolean inGame() {
		return back != null;
	}

	public PaneTitleScreen() {
		super(Text.literal("Pane"));
		this.back = null;
		if (resumeWardrobe) {
			resumeWardrobe = false;
			tab = TAB_WARDROBE;
			ownWardrobe = true;
		}
	}

	/** Computes the uniform HUD scale and the virtual screen size from the real GUI size. */
	private void layout() {
		k = Math.max(0.4f, Math.min(1f, Math.min(this.width / MIN_W, this.height / MIN_H)));
		vw = this.width / k;
		vh = this.height / k;
	}

	@Override
	protected void init() {
		layout();
		mouseDown = false; // the release went to the screen that was opened
		drag = Drag.NONE;
		this.username = this.client.getSession().getUsername();
		if (inGame()) {
			loadLooks();
			loadOwnSkin();
			return;
		}
		PaneMedia.start();
		PaneMusic.init();
		this.shots = PaneShots.list();
		shotCards.keySet().retainAll(shots);
		PaneNotify.check(shots, TAB_SHOTS, TAB_NEWS);
		loadLooks();
		loadOwnSkin();
		try {
			ServerList list = new ServerList(this.client);
			list.loadFile();
			this.savedServers = list.size();
			this.firstServer = this.savedServers > 0 ? list.get(0).name : null;
		} catch (Throwable t) {
			this.savedServers = 0;
			this.firstServer = null;
		}
		findLastWorld();
	}

	/** Reads the worlds in the background and remembers the newest one that can be opened. */
	private void findLastWorld() {
		try {
			var storage = this.client.getLevelStorage();
			storage.loadSummaries(storage.getLevelList()).thenAccept(worlds -> this.client.execute(() -> {
				var last = worlds.stream().filter(w -> w.isSelectable())
					.max(java.util.Comparator.comparingLong(w -> w.getLastPlayed())).orElse(null);
				lastWorld = last == null ? null : last.getName();
				lastWorldName = last == null ? null : last.getDisplayName();
			}));
		} catch (Throwable t) {
			lastWorld = null;
		}
	}

	private void playLast() {
		if (!multiplayer) {
			if (lastWorld != null) {
				this.client.createIntegratedServerLoader().start(lastWorld, () -> this.client.setScreen(this));
			}
			return;
		}
		String address = PaneConfig.get().lastServerAddress;
		if (address == null) {
			return;
		}
		ServerList list = new ServerList(this.client);
		list.loadFile();
		ServerInfo info = list.get(address);
		if (info == null) {
			String name = PaneConfig.get().lastServerName;
			info = new ServerInfo(name == null ? address : name, address, ServerInfo.ServerType.OTHER);
		}
		ConnectScreen.connect(this, this.client, ServerAddress.parse(address), info, false, null);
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
			c.fill(0, 0, this.width, this.height, 0xA00A0C12);
		} else if (!PaneConfig.get().overlay) {
			this.renderPanoramaBackground(c, delta);
		}
	}

	// ================================================================== frame
	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		layout();
		mx = mouseX / k;
		my = mouseY / k;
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
		if (modButtonsPending) {
			modButtonsPending = false;
			this.modButtons = PaneModButtons.collect(this.client, c, () -> {
				menuOpen = true;
				menuScroll = 0;
			}, this::say);
		}
		parX = ease(parX, PaneAnim.clamp01(mouseX / (float) Math.max(1, this.width)) * 2f - 1f, 4f);
		parY = ease(parY, PaneAnim.clamp01(mouseY / (float) Math.max(1, this.height)) * 2f - 1f, 4f);

		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		boolean village = !inGame() && PaneConfig.get().overlay;
		if (village) {
			PaneScene.draw(c, vw, vh, parX, parY);
		}
		// where the player stands: in the village, or simply in the middle of the vanilla background
		anchored = !inGame() && (!village || PaneScene.ready);
		feetX = village ? PaneScene.playerX : vw / 2f;
		feetY = village ? PaneScene.playerY : vh * 0.66f;
		block = village ? PaneScene.block : Math.max(vw / 42f, vh / 24f);
		if (tab == 0 && !inGame()) {
			figure(c);
		}
		if (village) {
			PaneScene.snow(c, vw, vh);
		}
		// soft dark gradients so the HUD stays readable
		if (!inGame()) {
			c.fillGradient(0, 0, (int) Math.ceil(vw), (int) (vh * 0.2f), 0x90070918, 0x00070918);
			c.fillGradient(0, (int) (vh * 0.75f), (int) Math.ceil(vw), (int) Math.ceil(vh), 0x00070918, 0x90070918);
		}

		// while the popup or dropdown is open nothing underneath may react to the mouse
		float realX = mx;
		float realY = my;
		if (popup || menuOpen || modsOpen || notesOpen || shotMenu != null || skins.blocking()) {
			mx = -1000f;
			my = -1000f;
		}

		if (inGame()) {
			gameBar(c, tr);
		} else {
			nameTag(c, tr);
			topBar(c, tr);
			leftStack(c, tr);
		}
		if (tab == 0) {
			playCard(c, tr);
		} else {
			// while another layer is open the lists still draw, but register nothing
			inert = popup || menuOpen || modsOpen || notesOpen || shotMenu != null || skins.blocking();
			if (tab == TAB_SHOTS) {
				shotsPanel(c, tr);
			} else if (tab == TAB_WARDROBE) {
				wardrobePanel(c, tr);
			} else if (tab == TAB_NEWS) {
				newsPanel(c, tr);
			} else {
				modsPanel(c, tr);
			}
			inert = false;
		}
		mx = realX;
		my = realY;
		if (tab == TAB_WARDROBE) {
			skins.render(c, tr);
		}
		shotContextMenu(c, tr);
		notesPopup(c, tr);
		accountMenu(c, tr);
		modsPopup(c, tr);
		accountPopup(c, tr);
		toast(c, tr);
		tooltip(c, tr);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	/** Smoothly follows 0 or 1; used for everything that needs a way in AND a way out without bouncing. */
	private float fadeTo(String id, boolean on) {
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
		if (!popup && !menuOpen && !modsOpen && !notesOpen) {
			area("pane.figure", px - 9f * unit, py - 32f * unit, 18f * unit, 34f * unit, () -> {
				drag = Drag.PLAYER;
				pressX = mx;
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

	// ================================================================== input
	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		float cx = (float) click.x() / k;
		float cy = (float) click.y() / k;
		int button = click.button();
		mx = cx;
		my = cy;
		mouseDown = button == 0;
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

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		float x = (float) click.x() / k;
		if (Math.abs(x - pressX) > 2.5f) {
			dragMoved = true;
		}
		switch (drag) {
			case SCRUB -> scrub = PaneAnim.clamp01((x - barX) / barW);
			case VOLUME -> setVolume((x - volX) / volW);
			case SEGMENT -> {
				segDrag = PaneAnim.clamp01((x - segX - segW / 2f) / segW);
				if (dragMoved) {
					multiplayer = segDrag > 0.5f;
				}
			}
			case NAV -> {
				navDrag = Math.max(tabCenter[0], Math.min(tabCenter[TABS.length - 1], x));
				if (dragMoved) {
					tab = nearestTab(navDrag);
				}
			}
			case SETTING -> setting.accept(PaneAnim.clamp01((x - settingX) / settingW));
			case BAR -> barDrag.drag((float) click.y() / k, barGrab);
			case PREVIEW -> {
				previewYaw += (float) deltaX / k * 0.03f;
				previewPitch = Math.max(-0.1f, Math.min(0.65f, previewPitch + (float) deltaY / k * 0.01f));
			}
			case PLAYER -> player.yaw += (float) deltaX / k * 0.03f;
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
			case BAR, PREVIEW, EDIT -> {
			}
			case SETTING -> PaneConfig.save();
			case SCRUB -> seek(scrub);
			case VOLUME -> releaseVolume();
			// a plain click picks what was pressed, a drag picks where the handle was let go
			case SEGMENT -> multiplayer = dragMoved ? segDrag > 0.5f : segPressed;
			case NAV -> tab = dragMoved ? nearestTab(navDrag) : navPressed;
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

	private int nearestTab(float x) {
		int best = 0;
		for (int i = 1; i < TABS.length; i++) {
			if (Math.abs(tabCenter[i] - x) < Math.abs(tabCenter[best] - x)) {
				best = i;
			}
		}
		return best;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (menuOpen) {
			menuScroll = Math.max(0, menuScroll - (int) Math.signum(vertical));
			return true;
		}
		if (modsOpen) {
			modsScroll.wheel(vertical);
			return true;
		}
		if (notesOpen) {
			notesScroll.wheel(vertical);
			return true;
		}
		if (skins.blocking()) {
			skins.closeMenu();
			return true;
		}
		if (tab == TAB_SHOTS && columnsArea != null
			&& over(columnsArea[0], columnsArea[1], columnsArea[2], columnsArea[3])) {
			setColumns(PaneConfig.get().shotColumns - (int) Math.signum(vertical));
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
		return skins.charTyped(input) || super.charTyped(input);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (skins.keyPressed(input)) {
			return true;
		}
		if (input.isEscape() && notesOpen) {
			notesOpen = false;
			return true;
		}
		if (input.isEscape() && popup) {
			closePopup();
			return true;
		}
		if (input.isEscape() && shotMenu != null) {
			shotMenu = null;
			return true;
		}
		if (input.isEscape() && modsOpen) {
			modsOpen = false;
			return true;
		}
		if (input.isEscape() && menuOpen) {
			menuOpen = false;
			return true;
		}
		if (input.isEscape() && !inGame()) {
			openOptions();
			return true;
		}
		return super.keyPressed(input);
	}

	// ================================================================== accounts
	private void toggleMenu() {
		menuOpen = !menuOpen;
		menuScroll = 0;
		notesOpen = false;
	}

	private void accountMenu(DrawContext c, TextRenderer tr) {
		float open = fadeTo("pane.menu", menuOpen);
		if (open < 0.02f) {
			return;
		}
		List<PaneAccounts.Account> saved = PaneAccounts.data().accounts;
		int visible = Math.min(5, saved.size());
		menuScroll = Math.max(0, Math.min(menuScroll, saved.size() - visible));
		float w = 158f;
		float h = 8f + 22f * (visible + 1) + 26f;
		float x = Math.max(10f, pillRight - w);
		float y = 42f - (1f - open) * 10f;
		if (menuOpen) {
			// click outside closes it
			hits.add(new Hit(0, 0, vw, vh, () -> menuOpen = false, null));
			hits.add(new Hit(x, y, w, h, () -> { }, null));
		}
		// while closing it is only a picture: nothing in it reacts any more
		inert = !menuOpen;
		PaneUi.alpha = open;
		PaneUi.glass(c, x, y, w, h, 10f, 0xF5151821, 0x30FFFFFF);

		float ry = y + 4f;
		accountRow(c, tr, "pane.acc.launch", PaneAccounts.launchName(), PaneFace.skin(PaneAccounts.launchUuid()), x + 4f, ry, w - 8f, () -> {
			PaneAccounts.useLaunchAccount();
			menuOpen = false;
			say("Now playing as " + PaneAccounts.launchName());
			clearAndInit();
		}, null);
		ry += 22f;
		for (int i = menuScroll; i < menuScroll + visible; i++) {
			PaneAccounts.Account account = saved.get(i);
			accountRow(c, tr, "pane.acc." + account.uuid, account.name, PaneFace.skin(account.uuid), x + 4f, ry, w - 8f, () -> {
				if (!busy) {
					busy = true;
					menuOpen = false;
					say("Signing in as " + account.name + "...");
					PaneAccounts.switchTo(account, listener(++attempt));
				}
			}, () -> PaneAccounts.remove(account));
			ry += 22f;
		}

		PaneUi.rrect(c, x + 8f, ry + 2f, w - 16f, 1f / PaneUi.px, 0f, 0x22FFFFFF);
		float hv = area("pane.acc.add", x + 4f, ry + 5f, w - 8f, 20f, this::addAccount, null);
		PaneUi.rrect(c, x + 4f, ry + 5f, w - 8f, 20f, 7f, PaneUi.fade(PaneUi.accent(), 0.18f + 0.30f * hv));
		float tw = PaneUi.width(tr, "Add account", 0.9f, false);
		float left = x + (w - tw - 11f) / 2f;
		PaneUi.iconPlus(c, left + 3.5f, ry + 15f, 7f, PaneUi.TEXT);
		PaneUi.text(c, tr, "Add account", left + 11f, ry + 11f, PaneUi.TEXT, 0.9f, false, false);
		PaneUi.alpha = 1f;
		inert = false;
	}

	private void accountRow(DrawContext c, TextRenderer tr, String id, String name, Supplier<SkinTextures> face,
			float x, float y, float w, Runnable pick, Runnable remove) {
		float hv = area(id, x, y, w, 21f, pick, null);
		PaneUi.rrect(c, x, y, w, 21f, 7f, PaneUi.fade(0x26FFFFFF, hv));
		float nudge = PaneAnim.spring(("row." + id).intern(), over(x, y, w, 21f) ? 2f : 0f);
		// the face of the signed-in account is already loaded for the top bar
		Identifier picked = PaneWardrobe.worn(name);
		if (picked != null) {
			PaneFace.draw(c, picked, x + 5f + nudge, y + 3.5f, 14f, 4f);
		} else {
			head(c, name.equals(username) && skin != null ? skin : face, x + 5f + nudge, y + 3.5f, 14f);
		}
		PaneUi.text(c, tr, fit(tr, name, w - 42f, 0.95f), x + 23f + nudge, y + 6.2f, PaneUi.TEXT, 0.95f, false, false);
		if (name.equals(username)) {
			int tick = PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.35f);
			PaneUi.line(c, x + w - 13f, y + 10.5f, x + w - 10.8f, y + 12.8f, 1.2f, tick);
			PaneUi.line(c, x + w - 10.8f, y + 12.8f, x + w - 6.5f, y + 8.2f, 1.2f, tick);
		} else if (remove != null && over(x, y, w, 21f)) {
			float rh = area(id + ".x", x + w - 17f, y + 3f, 15f, 15f, remove, null);
			PaneUi.text(c, tr, "x", x + w - 12f, y + 5.8f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.RED, rh), 1f, false, false);
		}
	}

	private void addAccount() {
		menuOpen = false;
		popup = true;
		busy = true;
		code = null;
		status = "";
		int mine = ++attempt;
		PaneAccounts.addAccount((user, url) -> this.client.execute(() -> {
			if (mine == attempt) {
				code = user;
				website = url;
			}
		}), () -> mine != attempt, listener(mine));
	}

	private java.util.function.BiConsumer<String, Boolean> listener(int mine) {
		return (message, done) -> this.client.execute(() -> {
			if (mine != attempt) {
				return;
			}
			say(message);
			if (done) {
				busy = false;
				if (!message.startsWith("Now playing")) {
					code = null;
				} else {
					popup = false;
					if (this.client.currentScreen == this) {
						clearAndInit();
					}
				}
			}
		});
	}

	void say(String message) {
		status = message;
		statusUntil = System.currentTimeMillis() + 5000L;
	}

	private void closePopup() {
		attempt++;
		popup = false;
		busy = false;
	}

	private void accountPopup(DrawContext c, TextRenderer tr) {
		float open = fadeTo("pane.popup", popup);
		if (open < 0.02f) {
			return;
		}
		if (popup) {
			hits.add(new Hit(0, 0, vw, vh, () -> { }, null));
		}
		inert = !popup;
		PaneUi.alpha = open;
		PaneUi.rrect(c, 0, 0, vw, vh, 0f, 0x99000000);
		float w = 230f;
		float h = 156f;
		float x = Math.round((vw - w) / 2f);
		float y = (vh - h) / 2f + (1f - open) * 14f;
		PaneUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		centered(c, tr, "Add account", x + w / 2f, y + 12f, PaneUi.TEXT, 1.15f, true);

		if (code != null) {
			centered(c, tr, "Enter this code on the Microsoft website", x + w / 2f, y + 32f, PaneUi.TEXT_DIM, 0.85f, false);
			PaneUi.rrect(c, x + 12f, y + 48f, w - 24f, 30f, 8f, PaneUi.FIELD);
			centered(c, tr, code, x + w / 2f, y + 56f, PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.55f), 1.6f, true);
			copyButton(c, x + w - 38f, y + 52f);
			popupButton(c, tr, "pane.pop.open", "Open website", x + 12f, y + 100f, w - 24f, true,
				() -> Util.getOperatingSystem().open(URI.create(website)));
			popupButton(c, tr, "pane.pop.cancel", "Cancel", x + 12f, y + 130f, w - 24f, false, this::closePopup);
		} else {
			centered(c, tr, fit(tr, status.isEmpty() ? "Contacting Microsoft..." : status, w - 20f, 0.9f), x + w / 2f, y + 58f,
				busy ? PaneUi.TEXT_DIM : PaneUi.YELLOW, 0.9f, false);
			if (!busy) {
				popupButton(c, tr, "pane.pop.retry", "Try again", x + 12f, y + 106f, w - 24f, true, this::addAccount);
			}
			popupButton(c, tr, "pane.pop.cancel", "Cancel", x + 12f, y + 130f, w - 24f, false, this::closePopup);
		}
		PaneUi.alpha = 1f;
		inert = false;
	}

	private void copyButton(DrawContext c, float x, float y) {
		boolean copied = System.currentTimeMillis() - copiedAt < 1800L;
		iconButton(c, "pane.pop.copy", x, y, 22f, () -> {
			this.client.keyboard.setClipboard(code);
			copiedAt = System.currentTimeMillis();
		}, null, (d, cx, cy, col) -> {
			if (copied) {
				PaneUi.line(d, cx - 4f, cy, cx - 1f, cy + 3f, 1.4f, PaneUi.GREEN);
				PaneUi.line(d, cx - 1f, cy + 3f, cx + 4.5f, cy - 3f, 1.4f, PaneUi.GREEN);
			} else {
				PaneUi.rrectBorder(d, cx - 1.5f, cy - 5f, 6.5f, 8f, 1.8f, Math.max(1f, PaneUi.px), col);
				PaneUi.rrect(d, cx - 5f, cy - 2f, 6.5f, 8f, 1.8f, PaneUi.HOLE);
				PaneUi.rrectBorder(d, cx - 5f, cy - 2f, 6.5f, 8f, 1.8f, Math.max(1f, PaneUi.px), col);
			}
		}, PaneUi.TEXT);
	}

	private void folderButton(DrawContext c, String id, float x, float y, java.io.File folder) {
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
		centered(c, tr, label, x + w / 2f, y + 5.6f, 0xFFFFFFFF, 0.95f, primary);
	}

	private void toast(DrawContext c, TextRenderer tr) {
		float open = fadeTo("pane.toast", !popup && System.currentTimeMillis() < statusUntil);
		if (open < 0.02f) {
			return;
		}
		PaneUi.alpha = open;
		float w = PaneUi.width(tr, status, 0.9f, false) + 24f;
		float x = (vw - w) / 2f;
		float y = 26f + 18f * open;
		PaneUi.glass(c, x, y, w, 18f, 9f, 0xF0151821, 0x30FFFFFF);
		PaneUi.text(c, tr, status, x + 12f, y + 5f, PaneUi.TEXT, 0.9f, false, false);
		PaneUi.alpha = 1f;
	}

	void centered(DrawContext c, TextRenderer tr, String s, float cx, float y, int color, float scale, boolean bold) {
		PaneUi.text(c, tr, s, cx - PaneUi.width(tr, s, scale, bold) / 2f, y, color, scale, bold, false);
	}

	/** Extra size for a button background: bounces out on hover and squeezes while pressed. */
	private float grow(String id, float x, float y, float w, float h) {
		boolean hot = over(x, y, w, h);
		return PaneAnim.spring(("grow." + id).intern(), hot ? (mouseDown ? -1.2f : 1.6f) : 0f);
	}

	// ================================================================== helpers
	/** An invisible layer that catches clicks (both buttons). */
	void block(float x, float y, float w, float h, Runnable action) {
		hits.add(new Hit(x, y, w, h, action, action));
	}

	private void changeContent(int dir) {
		contentDir = dir;
		contentAt = System.currentTimeMillis();
		skins.closeMenu();
	}

	private float ease(float cur, float target, float speed) {
		if (Float.isNaN(cur) || !PaneAnim.enabled()) {
			return target;
		}
		return cur + (target - cur) * (1f - (float) Math.exp(-dt * speed));
	}

	private boolean over(float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** Registers a clickable rectangle and returns its smoothed hover amount (0..1). */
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

	private static String time(float seconds) {
		int s = (int) seconds;
		return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
	}

	/** A player's face with rounded corners; a plain tile while the skin is still loading. */
	private void head(DrawContext c, Supplier<SkinTextures> textures, float x, float y, float size) {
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

	private String tipFor(String id) {
		return switch (id) {
			case "pane.bell" -> "Notifications";
			case "pane.mods" -> "Mod buttons";
			case "pane.settings" -> "Options (right-click: Pane)";
			case "pane.full" -> this.client.getWindow().isFullscreen() ? "Exit fullscreen" : "Fullscreen";
			case "pane.quit" -> "Quit game";
			case "pane.mute" -> "Mute / unmute";
			case "pane.cover.full" -> "Full screen";
			case "pane.music.prev" -> "Previous";
			case "pane.music.next" -> "Next";
			case "pane.music.play" -> "Play / pause";
			case "pane.music.folder" -> media() != null ? "Show where it plays" : "Open music folder";
			case "pane.shots.folder" -> "Open screenshots folder";
			case "pane.ward.folder" -> "Open skin folder";
			case "pane.ward.refresh" -> "Refresh the list";
			case "pane.ward.add" -> "Add a skin";
			case "pane.ward.import" -> "Only adds skins that are not in your list yet";
			case "pane.ward.reset" -> "Reset position";
			case "pane.mods.web" -> "Open website";
			default -> null;
		};
	}

	private void hint(String id, float x, float y, float w, float h) {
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

	private void iconButton(DrawContext c, String id, float x, float y, float size, Runnable left, Runnable right,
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

	/** The bar of the in-game version: just the two things you can change without leaving, and Done. */
	private void gameBar(DrawContext c, TextRenderer tr) {
		float w = Math.min(vw - 20f, 520f);
		float x = (vw - w) / 2f;
		PaneUi.alpha = PaneAnim.openProgress(0f, 240f);
		PaneUi.glass(c, x, 8f, w, 30f, 10f);
		PaneLogo.drawP(c, x + 9f, 16f, 11.9f);
		choice(c, tr, "pane.game.tab", new String[] {"Skins", "Client mods"}, tab == TAB_MODS ? 1 : 0, x + 30f, 15f,
			66f, i -> {
				int next = i == 1 ? TAB_MODS : TAB_WARDROBE;
				if (tab != next) {
					tab = next;
					listScroll.reset();
				}
			});
		popupButton(c, tr, "pane.game.done", "Done", x + w - 60f, 13f, 52f, true, this::close);
		PaneUi.alpha = 1f;
	}

	// ================================================================== top bar
	private void topBar(DrawContext c, TextRenderer tr) {
		float p = PaneAnim.openProgress(0f, 380f);
		PaneUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, (1f - p) * -16f);

		int accent = PaneUi.accent();
		float bx = 10f;
		float by = 8f;
		float bw = vw - 20f;
		float bh = 30f;
		float cy = by + bh / 2f;
		PaneUi.glass(c, bx, by, bw, bh, 10f);

		// ---- left: logo + brand
		float lx = bx + 8f;
		PaneLogo.drawP(c, lx, cy - 7f, 11.9f);
		float brandX = lx + 12.8f;
		float brandW = PaneUi.text(c, tr, "ane", brandX, cy - 6f, PaneUi.TEXT, 1.5f, true, false);
		float leftEnd = brandX + brandW + 14f;

		// ---- right cluster geometry
		String name = fit(tr, username, 62f, 0.95f);
		float nameW = PaneUi.width(tr, name, 0.95f, false);
		float pillW = 5f + 14f + 5f + nameW + 6f + 8f + 7f;
		float iconsW = 3 * 18f + 2 * 3f;
		float winW = 2 * 18f + 3f;
		float rightW = iconsW + 8f + pillW + 8f + winW;
		float rx = bx + bw - 8f - rightW;

		// ---- center: tabs
		float[] tw = new float[TABS.length];
		float sum = 0f;
		for (int i = 0; i < TABS.length; i++) {
			tw[i] = PaneUi.width(tr, TABS[i], 1f, false);
			sum += tw[i];
		}
		float avail = (rx - 8f) - leftEnd;
		float pad = Math.max(4f, Math.min(11f, (avail - sum) / (2f * TABS.length)));
		float total = sum + 2f * pad * TABS.length;
		float tabsX = Math.max(leftEnd, Math.min(vw / 2f - total / 2f, rx - 8f - total));
		float tx = tabsX;
		for (int i = 0; i < TABS.length; i++) {
			float cellW = tw[i] + 2f * pad;
			final int index = i;
			tabCenter[i] = tx + cellW / 2f;
			tabWidth[i] = tw[i];
			// pressing anywhere on an item grabs the underline
			float hv = area("pane.tab." + i, tx, by + 2f, cellW, bh - 4f, () -> {
				if (tab != index) {
					tab = index; // a click only selects; only the selected item can be picked up
					listScroll.reset();
					return;
				}
				drag = Drag.NAV;
				navPressed = index;
				navDrag = tabCenter[index];
				pressX = mx;
				dragMoved = false;
			}, null);
			float on = tab == i ? 1f : 0f;
			int col = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, Math.max(hv, on));
			PaneUi.text(c, tr, TABS[i], tx + pad, cy - 5f, col, 1f, false, false);
			tx += cellW;
		}
		float uw = tabWidth[tab];
		float ux = tabCenter[tab] - uw / 2f;
		if (drag == Drag.NAV && dragMoved) {
			// while held, the line sits under the cursor and takes on the width of the items it passes
			int i = 0;
			while (i < TABS.length - 2 && navDrag > tabCenter[i + 1]) {
				i++;
			}
			float f = PaneAnim.clamp01((navDrag - tabCenter[i]) / Math.max(1f, tabCenter[i + 1] - tabCenter[i]));
			uw = tabWidth[i] + (tabWidth[i + 1] - tabWidth[i]) * f;
			ux = navDrag - uw / 2f;
			ulX = ease(ulX, ux, 30f);
			ulW = ease(ulW, uw, 30f);
		} else {
			ulX = ease(ulX, ux, 12f);
			ulW = ease(ulW, uw, 12f);
		}
		float held = fadeTo("pane.navheld", drag == Drag.NAV);
		float uy = by + bh - 6f;
		c.fillGradient(Math.round(ulX), Math.round(uy) - 9, Math.round(ulX + ulW), Math.round(uy),
			PaneUi.a(accent & 0xFFFFFF), PaneUi.a((0x38 << 24) | (accent & 0xFFFFFF)));
		PaneUi.rrect(c, ulX - 4f - held, uy - 2f - held, ulW + 8f + 2f * held, 6f + 2f * held, 3f + held,
			PaneUi.fade(accent, 0.22f + 0.2f * held));
		PaneUi.rrect(c, ulX, uy, ulW, 2f, 1f, accent);

		// ---- right: quick actions
		float ix0 = rx;
		float iy = cy - 9f;
		int unread = PaneNotify.unread();
		iconButton(c, "pane.bell", ix0, iy, 18f, () -> {
			notesOpen = !notesOpen;
			menuOpen = false;
			if (notesOpen) {
				notesFresh = PaneNotify.unread();
				notesScroll.reset();
				PaneNotify.markRead();
			}
		}, null, PaneUi::iconBell, PaneUi.TEXT);
		if (unread > 0) {
			PaneUi.disc(c, ix0 + 13.5f, iy + 4.5f, 3.6f, PaneUi.RED);
			centered(c, tr, unread > 9 ? "+" : Integer.toString(unread), ix0 + 13.5f, iy + 2f, 0xFFFFFFFF, 0.55f, true);
		}
		bellRight = ix0 + 18f;
		iconButton(c, "pane.mods", ix0 + 21f, iy, 18f, () -> {
			openModButtons();
		}, null, (d, midX, midY, col) -> {
			float s = 4.6f * PaneUi.iconScale;
			for (int gx = -1; gx <= 0; gx++) {
				for (int gy = -1; gy <= 0; gy++) {
					PaneUi.rrect(d, midX + gx * (s + 1.4f) + 0.7f, midY + gy * (s + 1.4f) + 0.7f, s, s, 1.3f, col);
				}
			}
		}, PaneUi.TEXT);
		iconButton(c, "pane.settings", ix0 + 42f, iy, 18f, this::openOptions, this::openPaneSettings, PaneUi::iconGear, PaneUi.TEXT);

		// profile pill
		float pxl = ix0 + iconsW + 8f;
		float pill = area("pane.profile", pxl, cy - 10f, pillW, 20f, this::toggleMenu, null);
		pillRight = pxl + pillW;
		PaneUi.glass(c, pxl, cy - 10f, pillW, 20f, 8f, PaneUi.fade(0x2AFFFFFF, 0.6f + 0.4f * pill), 0x26FFFFFF);
		head(c, skin, pxl + 5f, cy - 7f, 14f);
		PaneUi.text(c, tr, name, pxl + 5f + 14f + 5f, cy - 4.3f, PaneUi.TEXT, 0.95f, false, false);
		// arrow: points down when closed and turns upside down as the menu opens
		double turn = fadeTo("pane.arrow", menuOpen) * Math.PI;
		float ax = pxl + pillW - 9.5f;
		float cos = (float) Math.cos(turn);
		float sin = (float) Math.sin(turn);
		int arrow = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, menuOpen ? 1f : pill);
		PaneUi.line(c, ax - 2.8f * cos + 1.4f * sin, cy - 2.8f * sin - 1.4f * cos, ax - 1.4f * sin, cy + 1.4f * cos, 1.2f, arrow);
		PaneUi.line(c, ax - 1.4f * sin, cy + 1.4f * cos, ax + 2.8f * cos + 1.4f * sin, cy + 2.8f * sin - 1.4f * cos, 1.2f, arrow);

		// window controls
		float wx = pxl + pillW + 8f;
		iconButton(c, "pane.full", wx, iy, 18f, this::toggleFullscreen, null, (d, midX, midY, col) -> {
			// corners point outwards to go fullscreen, inwards to leave it
			boolean full = this.client.getWindow().isFullscreen();
			float grow = PaneUi.iconScale;
			float corner = (full ? 2f : 5f) * grow;
			float arm = (full ? 3f : -3f) * grow;
			for (int sx = -1; sx <= 1; sx += 2) {
				for (int sy = -1; sy <= 1; sy += 2) {
					float ex = midX + sx * corner;
					float ey = midY + sy * corner;
					roundCorner(d, ex, ey, sx * arm, sy * arm, 2.4f * grow, 1.4f * grow, col);
				}
			}
		}, PaneUi.TEXT);
		iconButton(c, "pane.quit", wx + 21f, iy, 18f, () -> this.client.scheduleStop(), null, PaneUi::iconPower, PaneUi.RED);

		// animated line under the bar
		PaneRender.drawSweep(c, (int) (bx + 14f), (int) (by + bh), (int) (bw - 28f), 1,
			PaneUi.a(PaneUi.fade(accent, 0.35f)), PaneUi.a(PaneUi.fade(0xFFFFFFFF, 0.55f)), 5200L, 120);

		c.getMatrices().popMatrix();
	}

	/** An L shape from (x + armX, y) via a rounded corner to (x, y + armY). */
	private void roundCorner(DrawContext c, float x, float y, float armX, float armY, float radius, float thick, int color) {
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

	private void openOptions() {
		this.client.setScreen(new OptionsScreen(this, this.client.options));
	}

	private void openPaneSettings() {
		this.client.setScreen(new PaneSettingsScreen(this));
	}

	private void toggleFullscreen() {
		MinecraftClient mc = this.client;
		mc.getWindow().toggleFullscreen();
		mc.options.getFullscreen().setValue(mc.getWindow().isFullscreen());
	}

	// ================================================================== mod buttons popup
	private void openModButtons() {
		modButtonsPending = true;
		modsOpen = true;
		menuOpen = false;
		modsScroll.reset();
	}

	private void modsPopup(DrawContext c, TextRenderer tr) {
		float open = fadeTo("pane.mods.popup", modsOpen);
		if (open < 0.02f) {
			return;
		}
		float row = 26f;
		int count = modButtons.size();
		// with more than fits, the last row is cut in half to show that the list goes on
		float view = count > 6 ? 5.5f * row : Math.max(1, count) * row;
		float w = 220f;
		float h = 40f + view;
		float x = (vw - w) / 2f;
		float y = (vh - h) / 2f + (1f - open) * 14f;
		if (modsOpen) {
			hits.add(new Hit(0, 0, vw, vh, () -> modsOpen = false, null));
			hits.add(new Hit(x, y, w, h, () -> { }, null));
		}
		inert = !modsOpen;
		PaneUi.alpha = open;
		PaneUi.rrect(c, 0, 0, vw, vh, 0f, 0x88000000);
		PaneUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		centered(c, tr, "Mod buttons", x + w / 2f, y + 12f, PaneUi.TEXT, 1.15f, true);
		iconButton(c, "pane.mods.close", x + w - 25f, y + 7f, 18f, () -> modsOpen = false, null,
			(d, midX, midY, col) -> {
				PaneUi.line(d, midX - 3f, midY - 3f, midX + 3f, midY + 3f, 1.4f, col);
				PaneUi.line(d, midX + 3f, midY - 3f, midX - 3f, midY + 3f, 1.4f, col);
			}, PaneUi.RED);
		float top = y + 32f;
		if (count == 0) {
			centered(c, tr, "No other mod added a button here", x + w / 2f, top + 7f, PaneUi.TEXT_DIM, 0.85f, false);
		}
		modsScroll.update(count * row, view, dt);
		beginList(c, x + 6f, top, w - 18f, view);
		for (int i = 0; i < count; i++) {
			float ry = top + i * row - modsScroll.pos + 1f;
			if (ry + row < top || ry > top + view) {
				continue;
			}
			PaneModButtons.Entry entry = modButtons.get(i);
			float bx = x + 12f;
			float bw = w - 30f;
			float hv = area("pane.mods." + i, bx, ry, bw, 23f, () -> {
				modsOpen = false;
				try {
					entry.action().run();
				} catch (Throwable t) {
					System.err.println("[Pane] Mod button failed: " + entry.label() + ": " + t);
					t.printStackTrace();
					say(entry.label() + " could not be opened");
				}
			}, null);
			float g = grow("pane.mods." + i, bx, ry, bw, 23f) * 0.6f;
			PaneUi.rrect(c, bx - g, ry - g, bw + 2 * g, 23f + 2 * g, 8f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.4f * hv));
			PaneUi.rrect(c, bx + 4f, ry + 2.5f, 18f, 18f, 5f, 0x30000000);
			PaneModButtons.icon(c, entry, bx + 5f, ry + 3.5f, 16f);
			PaneUi.text(c, tr, fit(tr, entry.label(), bw - 34f, 0.95f), bx + 28f + 1.5f * hv, ry + 7.2f, PaneUi.TEXT,
				0.95f, false, false);
		}
		endList(c);
		scrollBar(c, modsScroll, x + w - 10f, top, view);
		PaneUi.alpha = 1f;
		inert = false;
	}

	// ================================================================== scrolled lists and panels
	private void beginList(DrawContext c, float x, float y, float w, float h) {
		clip = new float[] {x, y, w, h};
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
	}

	private void endList(DrawContext c) {
		c.disableScissor();
		clip = null;
	}

	private void scrollBar(DrawContext c, PaneScroll scroll, float x, float y, float h) {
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
	private float[] panel(DrawContext c, TextRenderer tr, String title) {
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
	private float contentProgress() {
		if (!PaneAnim.enabled()) {
			return 1f;
		}
		float t = PaneAnim.clamp01((System.currentTimeMillis() - contentAt) / 260f);
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	/** New content slides in from the side of the tab that was picked and fades up, clipped to this box. */
	private void beginContent(DrawContext c, float x, float y, float w, float h) {
		float p = contentProgress();
		c.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * 22f * contentDir, 0f);
		PaneUi.alpha = PaneAnim.openProgress(0f, 260f) * p;
	}

	private void endContent(DrawContext c) {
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
			centered(c, tr, labels[i], cx + cell / 2f, y + 6f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on),
				0.85f, false);
		}
	}

	// ================================================================== mods tab
	private void modsPanel(DrawContext c, TextRenderer tr) {
		float[] r = panel(c, tr, "Mods");
		choice(c, tr, "pane.mods.tab", new String[] {"Client mods", "Installed"}, installedMods ? 1 : 0, r[0] + 10f,
			r[1] + 28f, 70f, i -> {
				if (installedMods != (i == 1)) {
					installedMods = i == 1;
					changeContent(i == 1 ? 1 : -1);
					listScroll.reset();
				}
			});
		if (!installedMods) {
			clientPanel(c, tr, r);
		} else {
			installedPanel(c, tr, r);
		}
		PaneUi.alpha = 1f;
	}

	private void toggle(DrawContext c, String id, float x, float y, boolean on) {
		float k = PaneAnim.approach(id.intern(), on ? 1f : 0f, 16f);
		PaneUi.rrect(c, x, y, 22f, 11f, 5.5f, PaneRender.lerp(0xFF3A4052, PaneUi.accent(), k));
		PaneUi.disc(c, x + 5.5f + 11f * k, y + 5.5f, 4f, 0xFFFFFFFF);
	}

	private void clientPanel(DrawContext c, TextRenderer tr, float[] r) {
		PaneConfig cfg = PaneConfig.get();
		float top = r[1] + 54f;
		float listW = Math.max(160f, r[2] * 0.42f);
		float x = r[0] + 10f;
		beginContent(c, r[0] + 1f, r[1] + 50f, listW - 2f, r[3] - 51f);
		float hv = area("pane.client.layers", x, top, listW - 16f, 38f, () -> { }, null);
		PaneUi.rrect(c, x, top, listW - 16f, 38f, 9f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.35f * hv));
		PaneUi.rrectBorder(c, x, top, listW - 16f, 38f, 9f, 1f, PaneUi.fade(PaneUi.accent(), 0.8f));
		PaneUi.text(c, tr, fit(tr, "3D Skin Layers", listW - 56f, 1f), x + 9f, top + 9f, PaneUi.TEXT, 1f, true, false);
		PaneUi.text(c, tr, cfg.skinLayers ? "On" : "Off", x + 9f, top + 23f, PaneUi.TEXT_DIM, 0.8f, false, false);
		float tx = x + listW - 46f;
		area("pane.client.layers.on", tx - 4f, top + 8f, 30f, 22f, () -> {
			cfg.skinLayers = !cfg.skinLayers;
			PaneConfig.save();
		}, null);
		toggle(c, "pane.client.layers.knob", tx, top + 13.5f, cfg.skinLayers);

		float qy = top + 44f;
		float qh = area("pane.client.quick", x, qy, listW - 16f, 38f,
			() -> this.client.setScreen(new PaneQuickScreen(this)), null);
		PaneUi.rrect(c, x, qy, listW - 16f, 38f, 9f, PaneUi.fade(0x40FFFFFF, 0.45f + 0.35f * qh));
		PaneUi.text(c, tr, fit(tr, "HUD & gameplay", listW - 34f, 1f), x + 9f, qy + 9f, PaneUi.TEXT, 1f, true, false);
		PaneUi.text(c, tr, fit(tr, "In game: Right Shift", listW - 34f, 0.8f), x + 9f, qy + 23f, PaneUi.TEXT_DIM, 0.8f,
			false, false);

		endContent(c);

		// settings of the selected mod; its own clip, so the rounded top stays whole
		float sx = r[0] + listW + 2f;
		float sw = r[2] - listW - 10f;
		beginContent(c, sx, r[1] + 8f, sw, r[3] - 16f);
		PaneUi.rrect(c, sx, r[1] + 8f, sw, r[3] - 16f, 10f, PaneUi.FIELD);
		PaneUi.text(c, tr, "Settings", sx + 10f, r[1] + 17f, PaneUi.TEXT, 1f, true, false);
		float view = r[3] - 48f;
		float y0 = r[1] + 34f;
		listScroll.update(6 * 20f, view, dt);
		beginList(c, sx + 2f, y0, sw - 4f, view);
		float y = y0 - listScroll.pos;
		y = settingSlider(c, tr, "pane.layers.depth", "Thickness", Math.round(cfg.layersDepth * 100) + "%", sx, y, sw,
			cfg.layersDepth - 1f, v -> cfg.layersDepth = 1f + Math.round(v * 10f) / 10f);
		y = settingSlider(c, tr, "pane.layers.range", "Distance", cfg.layersDistance + " blocks", sx, y, sw,
			(cfg.layersDistance - 8) / 56f, v -> cfg.layersDistance = 8 + Math.round(v * 56f));
		y = settingSwitch(c, tr, "pane.layers.hat", "Hat", sx, y, sw, cfg.layersHat, () -> cfg.layersHat = !cfg.layersHat);
		y = settingSwitch(c, tr, "pane.layers.jacket", "Jacket", sx, y, sw, cfg.layersJacket,
			() -> cfg.layersJacket = !cfg.layersJacket);
		y = settingSwitch(c, tr, "pane.layers.sleeves", "Sleeves", sx, y, sw, cfg.layersSleeves,
			() -> cfg.layersSleeves = !cfg.layersSleeves);
		settingSwitch(c, tr, "pane.layers.pants", "Pants", sx, y, sw, cfg.layersPants,
			() -> cfg.layersPants = !cfg.layersPants);
		endList(c);
		scrollBar(c, listScroll, sx + sw - 5f, y0, view);
		endContent(c);
	}

	private float settingSlider(DrawContext c, TextRenderer tr, String id, String label, String value, float x, float y,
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
		});
		return y + 20f;
	}

	private float settingSwitch(DrawContext c, TextRenderer tr, String id, String label, float x, float y, float w,
			boolean on, Runnable flip) {
		float hv = area(id, x + 5f, y + 1f, w - 14f, 18f, () -> {
			flip.run();
			PaneConfig.save();
		}, null);
		PaneUi.rrect(c, x + 5f, y + 1f, w - 14f, 18f, 6f, PaneUi.fade(0x20FFFFFF, hv));
		PaneUi.text(c, tr, label, x + 10f, y + 6f, PaneUi.TEXT, 0.85f, false, false);
		toggle(c, id + ".knob", x + w - 36f, y + 4.5f, on);
		return y + 20f;
	}

	private void installedPanel(DrawContext c, TextRenderer tr, float[] r) {
		List<PaneMods.Info> mods = PaneMods.list().stream().filter(m -> showLibraries || !m.library()).toList();
		float listW = Math.max(150f, r[2] * 0.5f);
		float top = r[1] + 54f;
		float view = r[1] + r[3] - 6f - top;
		float bx = r[0] + 166f;
		float bv = area("pane.mods.libs", bx, r[1] + 30f, 58f, 16f, () -> {
			showLibraries = !showLibraries;
			listScroll.reset();
		}, null);
		PaneUi.rrect(c, bx, r[1] + 30f, 58f, 16f, 8f,
			showLibraries ? PaneUi.fade(PaneUi.accent(), 0.5f) : PaneUi.fade(0x30FFFFFF, 0.5f + 0.5f * bv));
		centered(c, tr, "Libraries", bx + 29f, r[1] + 34f, PaneUi.TEXT, 0.75f, false);

		PaneMods.Info picked = mods.stream().filter(m -> m.id().equals(selectedMod)).findFirst()
			.orElse(mods.isEmpty() ? null : mods.get(0));
		beginContent(c, r[0] + 1f, top, listW - 2f, view);
		listScroll.update(mods.size() * 31f, view, dt);
		beginList(c, r[0] + 6f, top, listW - 12f, view);
		for (int i = 0; i < mods.size(); i++) {
			PaneMods.Info mod = mods.get(i);
			float y = top + i * 31f - listScroll.pos;
			if (y + 31f < top || y > top + view) {
				continue;
			}
			modRow(c, tr, mod, r[0] + 10f, y + 1f, listW - 24f, mod == picked);
		}
		endList(c);
		scrollBar(c, listScroll, r[0] + listW - 9f, top, view);
		endContent(c);

		float dx = r[0] + listW + 2f;
		float dw = r[2] - listW - 10f;
		beginContent(c, dx, r[1] + 8f, dw, r[3] - 16f);
		if (picked == null) {
			PaneUi.rrect(c, dx, r[1] + 8f, dw, r[3] - 16f, 10f, PaneUi.FIELD);
			centered(c, tr, "No mods to show", dx + dw / 2f, r[1] + r[3] / 2f, PaneUi.TEXT_DIM, 0.85f, false);
		} else {
			float in = PaneAnim.enabled() ? PaneAnim.easeOut((System.currentTimeMillis() - detailAt) / 260f) : 1f;
			float alpha = PaneUi.alpha;
			PaneUi.alpha = alpha * in;
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(0f, (1f - in) * 14f);
			modDetails(c, tr, picked, dx, r[1] + 8f, dw, r[3] - 16f);
			c.getMatrices().popMatrix();
			PaneUi.alpha = alpha;
		}
		endContent(c);
	}

	/** A row whose icon fills its whole left end, with the icon's colour fading out towards the right. */
	private void modRow(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float w, boolean on) {
		float h = 28f;
		float hv = area("pane.mod." + mod.id(), x, y, w, h, () -> {
			if (!mod.id().equals(selectedMod)) {
				detailAt = System.currentTimeMillis();
			}
			selectedMod = mod.id();
		}, null);
		int color = PaneMods.color(mod.id()) & 0xFFFFFF;
		PaneUi.rrect(c, x, y, w, h, 7f, PaneUi.fade(0x40FFFFFF, 0.3f + 0.35f * hv));
		float strength = on ? 0.62f : 0.32f + 0.14f * hv;
		fadeRight(c, x + h, y, (w - h) * (on ? 0.92f : 0.75f), h, color, strength);
		modTile(c, tr, mod, x, y, h, 7f, false);
		float nudge = 2f * hv;
		PaneUi.text(c, tr, fit(tr, mod.name(), w - h - 12f, 0.9f), x + h + 7f + nudge, y + 5f, PaneUi.TEXT, 0.9f, on, false);
		PaneUi.text(c, tr, fit(tr, mod.version(), w - h - 12f, 0.7f), x + h + 7f + nudge, y + 18f,
			PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on ? 0.6f : 0f), 0.7f, false, false);
		if (on) {
			PaneUi.rrectBorder(c, x, y, w, h, 7f, 1.2f * PaneUi.px, 0xFF000000 | color);
		}
	}

	/** A sideways gradient from the colour to nothing, drawn as thin strips. */
	private void fadeRight(DrawContext c, float x, float y, float w, float h, int rgb, float strength) {
		int steps = 32;
		for (int i = 0; i < steps; i++) {
			float left = x + w * i / steps;
			float rest = 1f - (i + 0.5f) / steps;
			PaneUi.rrect(c, left, y, x + w * (i + 1) / steps - left, h, 0f,
				((int) (255 * strength * rest) << 24) | rgb);
		}
	}

	private void modTile(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float size, float radius,
			boolean all) {
		PaneImages.Tex tile = PaneMods.tile(mod.id(),
			Math.max(8, Math.round(size * PaneUi.px)), Math.round(radius * PaneUi.px), all);
		if (tile != null) {
			tile.draw(c, x, y, size, size);
			return;
		}
		PaneUi.rrect(c, x, y, size, size, radius, PaneUi.fade(PaneUi.accent(), 0.55f));
		centered(c, tr, mod.name().isEmpty() ? "?" : mod.name().substring(0, 1), x + size / 2f, y + size / 2f - 4.5f,
			PaneUi.TEXT, 1f, true);
	}

	/** The card of the picked mod: a header in the icon's colour, the facts, and the settings button. */
	private void modDetails(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float w, float h) {
		int color = PaneMods.color(mod.id()) & 0xFFFFFF;
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.FIELD);
		// header: fades downwards, following the rounded top corners
		float head = 62f;
		PaneUi.topFade(c, x, y, w, head, 10f, 0xAA000000 | color);
		float icon = 40f;
		modTile(c, tr, mod, x + 9f, y + 10f, icon, 9f, true);
		float tx = x + 9f + icon + 9f;
		float tw = x + w - 8f - tx;
		PaneUi.text(c, tr, fit(tr, mod.name(), tw, 1.15f), tx, y + 17f, PaneUi.TEXT, 1.15f, true, false);
		PaneUi.text(c, tr, fit(tr, mod.authors().isEmpty() ? "Unknown author" : "by " + mod.authors(), tw, 0.75f), tx,
			y + 34f, PaneUi.TEXT, 0.75f, false, false);

		float cx = chip(c, tr, fit(tr, mod.version(), w * 0.5f, 0.7f), x + 9f, y + 60f);
		cx = chip(c, tr, mod.library() ? "Library" : "Mod", cx, y + 60f);
		if (PaneUi.width(tr, mod.id(), 0.7f, false) + 12f < x + w - 9f - cx) {
			chip(c, tr, mod.id(), cx, y + 60f);
		}

		float ty = y + 79f;
		float max = y + h - 46f;
		String description = mod.description().isBlank() ? "No description." : mod.description();
		StringBuilder line = new StringBuilder();
		for (String word : description.split("\\s+")) {
			if (line.length() > 0 && PaneUi.width(tr, line + " " + word, 0.8f, false) > w - 18f) {
				if (ty + 11f > max) {
					line.append("...");
					break;
				}
				PaneUi.text(c, tr, line.toString(), x + 9f, ty, PaneUi.TEXT_DIM, 0.8f, false, false);
				ty += 11f;
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		if (ty <= max) {
			PaneUi.text(c, tr, fit(tr, line.toString(), w - 18f, 0.8f), x + 9f, ty, PaneUi.TEXT_DIM, 0.8f, false, false);
		}

		String site = PaneMods.website(mod.id());
		float by = y + h - 30f;
		float bw = w - 16f - (site != null ? 28f : 0f);
		settingsButton(c, tr, mod, x + 8f, by, bw);
		if (site != null) {
			float g = grow("pane.mods.web.bg", x + w - 30f, by, 22f, 22f);
			PaneUi.rrect(c, x + w - 30f - g, by - g, 22f + 2f * g, 22f + 2f * g, 7f + g, PaneUi.FIELD);
			iconButton(c, "pane.mods.web", x + w - 30f, by, 22f, () -> Util.getOperatingSystem().open(URI.create(site)), null,
				(d, ix, iy, col) -> PaneUi.iconGlobe(d, ix, iy, 6f, col), PaneUi.TEXT);
		}
	}

	private float chip(DrawContext c, TextRenderer tr, String label, float x, float y) {
		float w = PaneUi.width(tr, label, 0.7f, false) + 10f;
		PaneUi.rrect(c, x, y, w, 12f, 6f, 0x26FFFFFF);
		PaneUi.text(c, tr, label, x + 5f, y + 3f, PaneUi.TEXT, 0.7f, false, false);
		return x + w + 4f;
	}

	/** A gear and "Open settings" when there is something to open; otherwise a dead button that says why not. */
	private void settingsButton(DrawContext c, TextRenderer tr, PaneMods.Info mod, float x, float y, float w) {
		boolean has = PaneMods.hasConfig(mod.id(), this);
		String label = has ? "Open settings"
			: !PaneMods.modMenu() ? "Needs Mod Menu" : mod.library() ? "Library: no settings" : "No settings";
		float hv = has ? area("pane.mods.config", x, y, w, 22f, () -> {
			if (mod.id().equals("pane")) {
				openPaneSettings();
				return;
			}
			Screen screen = PaneMods.config(mod.id(), this);
			if (screen != null) {
				this.client.setScreen(screen);
			} else {
				say("Could not open these settings");
			}
		}, null) : 0f;
		if (has) {
			float g = grow("pane.mods.config", x, y, w, 22f);
			PaneUi.rrect(c, x - g, y - g, w + 2f * g, 22f + 2f * g, 7f + g,
				PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.14f * hv));
		} else {
			PaneUi.rrect(c, x, y, w, 22f, 7f, 0x14FFFFFF);
			PaneUi.rrectBorder(c, x, y, w, 22f, 7f, 1f, 0x2AFFFFFF);
		}
		int col = has ? 0xFFFFFFFF : PaneUi.TEXT_DIM;
		label = fit(tr, label, w - 24f, 0.9f);
		float total = 17f + PaneUi.width(tr, label, 0.9f, has);
		float left = x + (w - total) / 2f;
		PaneUi.iconScale = 1f + 0.2f * hv;
		PaneUi.iconGear(c, left + 5f, y + 11f, col);
		PaneUi.iconScale = 1f;
		if (!has) {
			// struck through: there is no gear to turn here
			PaneUi.line(c, left - 1f, y + 17f, left + 11f, y + 5f, 1.4f, PaneUi.RED);
		}
		PaneUi.text(c, tr, label, left + 17f, y + 6.5f, col, 0.9f, has, false);
	}

	private float[] columnsArea;

	private void click(float pitch) {
		this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
	}

	private void setColumns(int cols) {
		PaneConfig cfg = PaneConfig.get();
		int next = Math.max(3, Math.min(6, cols));
		if (next == cfg.shotColumns) {
			return;
		}
		cfg.shotColumns = next;
		PaneConfig.save();
		listScroll.reset();
		shotColumnsAt = System.currentTimeMillis();
		// a little higher for every step, so you can hear which way you went
		click(0.85f + (next - 3) * 0.18f);
	}

	/**
	 * 3 4 5 6 per row: a pill that springs to the pick and stretches while it travels, a tiny picture of the
	 * grid under each number, a ripple on the new pick and a click that rises with the number. Scrolling over
	 * it steps through.
	 */
	private void columnsControl(DrawContext c, TextRenderer tr, float x, float y, int cols) {
		float cell = 26f;
		float h = 22f;
		columnsArea = new float[] {x, y, cell * 4 + 4f, h};
		int accent = PaneUi.accent();
		PaneUi.rrect(c, x, y, cell * 4 + 4f, h, 8f, PaneUi.FIELD);
		PaneUi.rrectBorder(c, x, y, cell * 4 + 4f, h, 8f, 1f, 0x1CFFFFFF);
		float index = cols - 3;
		float pos = PaneAnim.spring("shots.pill", index);
		float stretch = Math.min(8f, Math.abs(index - pos) * 9f);
		float px = x + 2f + pos * cell - stretch / 2f;
		PaneUi.rrect(c, px - 1f, y + 1f, cell + stretch + 2f, h - 2f, 7f, PaneUi.fade(accent, 0.22f));
		PaneUi.rrect(c, px, y + 2f, cell + stretch, h - 4f, 6f, PaneUi.fade(accent, 0.75f));
		float ripple = (System.currentTimeMillis() - shotColumnsAt) / 420f;
		if (ripple < 1f && PaneAnim.enabled()) {
			float grow = PaneAnim.easeOut(ripple) * 6f;
			PaneUi.rrectBorder(c, x + 2f + index * cell - grow, y + 2f - grow, cell + 2 * grow, h - 4f + 2 * grow,
				6f + grow, 1.5f, PaneUi.fade(accent, 1f - ripple));
		}
		for (int i = 0; i < 4; i++) {
			final int count = i + 3;
			float cx = x + 2f + i * cell;
			float hv = area("pane.shots.cols" + i, cx, y + 2f, cell, h - 4f, () -> {
				ownSound = true;
				setColumns(count);
			}, null);
			float squeeze = over(cx, y + 2f, cell, h - 4f) && mouseDown ? 0.8f : 0f;
			boolean active = count == cols;
			int col = active ? PaneUi.TEXT : PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, hv);
			centered(c, tr, Integer.toString(count), cx + cell / 2f, y + 3.5f + squeeze - 0.8f * hv, col, 0.9f, true);
			float bar = 16f;
			float dot = (bar - (count - 1)) / count;
			for (int d = 0; d < count; d++) {
				PaneUi.rrect(c, cx + (cell - bar) / 2f + d * (dot + 1f), y + 15f + squeeze, dot, 2.5f, 0.8f,
					PaneUi.fade(col, active ? 0.95f : 0.45f + 0.4f * hv));
			}
		}
	}

	private void shotsPanel(DrawContext c, TextRenderer tr) {
		float[] r = panel(c, tr, "Screenshots (" + shots.size() + ")");
		PaneConfig cfg = PaneConfig.get();
		int cols = Math.max(3, Math.min(6, cfg.shotColumns));
		folderButton(c, "pane.shots.folder", r[0] + r[2] - 28f, r[1] + 7f, PaneShots.folder());
		columnsControl(c, tr, r[0] + r[2] - 34f - 108f, r[1] + 6f, cols);
		float top = r[1] + 34f;
		float view = r[3] - 40f;
		beginContent(c, r[0] + 1f, top - 2f, r[2] - 2f, r[3] - 35f);
		if (shots.isEmpty()) {
			centered(c, tr, "Press F2 in a world to take your first screenshot", r[0] + r[2] / 2f, r[1] + r[3] / 2f,
				PaneUi.TEXT_DIM, 0.9f, false);
		} else {
			float cellW = (r[2] - 26f - (cols - 1) * 6f) / cols;
			float cellH = cellW * 9f / 16f;
			int rows = (shots.size() + cols - 1) / cols;
			listScroll.update(rows * (cellH + 6f), view, dt);
			beginList(c, r[0] + 8f, top, r[2] - 20f, view);
			for (int i = 0; i < shots.size(); i++) {
				File file = shots.get(i);
				float tx = r[0] + 10f + (i % cols) * (cellW + 6f);
				float ty = 1f + (i / cols) * (cellH + 6f);
				float[] card = shotCards.computeIfAbsent(file, f -> new float[] {tx, ty, cellW});
				card[0] = ease(card[0], tx, 14f);
				card[1] = ease(card[1], ty, 14f);
				card[2] = ease(card[2], cellW, 14f);
				float x = card[0];
				float y = top + card[1] - listScroll.pos;
				float w = card[2];
				float h = w * 9f / 16f;
				if (y + h < top || y > top + view) {
					continue;
				}
				float hv = area("pane.shot." + i, x, y, w, h,
					() -> openViewer(file), () -> openShotMenu(file));
				boolean armed = shotArmed(file);
				float shake = armed ? shotShake() : 0f;
				c.getMatrices().pushMatrix();
				c.getMatrices().translate(shake, 0f);
				PaneShots.draw(c, file, x, y, w, h, cellW, cellH, 6f);
				if (hv > 0.02f || armed) {
					PaneUi.rrect(c, x, y, w, h, 6f, PaneUi.fade(0x66000000, armed ? 1f : hv));
					if (!armed) {
						centered(c, tr, "View", x + w / 2f, y + h / 2f - 4.5f, PaneUi.fade(PaneUi.TEXT, hv), 1f, true);
					}
					if (armed || over(x, y, w, h) && clip != null && over(clip[0], clip[1], clip[2], clip[3])) {
						// the same pencil and bin as on a skin card
						cardButton(c, "pane.shot.qedit" + i, x + w - 31f, y + 3f, false, () -> editShot(file));
						cardButton(c, "pane.shot.qdel" + i, x + w - 16f, y + 3f, true, () -> deleteShot(file));
					}
					if (armed) {
						float pill = Math.min(w - 8f, 56f);
						PaneUi.rrect(c, x + (w - pill) / 2f, y + h / 2f - 6f, pill, 12f, 5f, 0xE6B42828);
						centered(c, tr, "Click again", x + w / 2f, y + h / 2f - 3f, 0xFFFFFFFF, 0.65f, true);
						PaneUi.rrect(c, x + (w - pill) / 2f + 2f, y + h / 2f + 8f, (pill - 4f) * shotArmedLeft(), 1.5f,
							0.75f, PaneUi.RED);
					}
				}
				PaneUi.rrectBorder(c, x, y, w, h, 6f, Math.max(1f, PaneUi.px * 0.8f),
					armed ? PaneUi.RED : PaneUi.fade(0xFFFFFFFF, 0.12f + 0.75f * hv));
				c.getMatrices().popMatrix();
			}
			deletedShot(c);
			endList(c);
			scrollBar(c, listScroll, r[0] + r[2] - 9f, top, view);
		}
		endContent(c);
		PaneUi.alpha = 1f;
	}

	private void openViewer(File file) {
		this.client.setScreen(new PaneViewerScreen(this, file).from(shotRect(file)));
	}

	/** Where the thumbnail of a screenshot is on screen, {x, y, w, h} in GUI pixels; null when it is not. */
	float[] shotRect(File file) {
		float[] card = shotCards.get(file);
		if (card == null || tab != TAB_SHOTS) {
			return null;
		}
		float top = 80f;
		float view = vh - 96f;
		float y = top + card[1] - listScroll.pos;
		float h = card[2] * 9f / 16f;
		if (y + h < top || y > top + view) {
			return null;
		}
		return new float[] {card[0] * k, y * k, card[2] * k, h * k};
	}

	private void openShotMenu(File file) {
		shotMenu = file;
		shotMenuX = mx;
		shotMenuY = my;
		shotMenuAt = System.currentTimeMillis();
		shotArmed = null;
	}

	private boolean shotArmed(File file) {
		return file.equals(shotArmed) && System.currentTimeMillis() < shotArmedUntil;
	}

	private float shotArmedLeft() {
		return PaneAnim.clamp01((shotArmedUntil - System.currentTimeMillis()) / 3000f);
	}

	private float shotShake() {
		float t = PaneMenu.since(shotArmedUntil - 3000L, 380f);
		return (float) Math.sin(t * Math.PI * 7) * 2.5f * (1f - t);
	}

	/** Two clicks, like deleting a skin; true when the file is gone. */
	private boolean deleteShot(File file) {
		if (!shotArmed(file)) {
			shotArmed = file;
			shotArmedUntil = System.currentTimeMillis() + 3000L;
			return false;
		}
		shotArmed = null;
		float[] card = shotCards.get(file);
		if (!file.delete()) {
			say("Could not delete this file");
			return false;
		}
		if (card != null) {
			shotGhost = file;
			shotGhostAt = card.clone();
			shotGhostSince = System.currentTimeMillis();
		}
		this.shots = PaneShots.list();
		shotCards.keySet().retainAll(shots);
		say("Screenshot deleted");
		return true;
	}

	/** The deleted screenshot spins, shrinks away and bursts into red dots. */
	private void deletedShot(DrawContext c) {
		if (shotGhost == null) {
			return;
		}
		float t = PaneMenu.since(shotGhostSince, 450f);
		if (t >= 1f) {
			shotGhost = null;
			return;
		}
		float w = shotGhostAt[2];
		float h = w * 9f / 16f;
		float cx = shotGhostAt[0] + w / 2f;
		float cy = 80f + shotGhostAt[1] - listScroll.pos + h / 2f;
		float size = 1f - t * t;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx, cy);
		c.getMatrices().rotate(t * t * 0.5f);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-cx, -cy);
		PaneShots.drawLast(c, shotGhost, cx - w / 2f, cy - h / 2f, w, h);
		PaneUi.rrect(c, cx - w / 2f, cy - h / 2f, w, h, 6f, PaneUi.fade(0x80F87171, 1f - t));
		c.getMatrices().popMatrix();
		float out = PaneAnim.easeOut(t);
		for (int i = 0; i < 10; i++) {
			double angle = i * Math.PI / 5;
			PaneUi.disc(c, cx + (float) Math.cos(angle) * w * 0.55f * out, cy + (float) Math.sin(angle) * h * 0.7f * out,
				2.5f * (1f - t), PaneUi.fade(PaneUi.RED, 1f - t));
		}
	}

	private void editShot(File file) {
		try {
			this.client.setScreen(new PaneEditorScreen(new PaneViewerScreen(this, file), file,
				PaneImages.copy(PaneImages.read(file))));
		} catch (Exception e) {
			say("This picture could not be opened");
		}
	}

	private void shotContextMenu(DrawContext c, TextRenderer tr) {
		if (shotMenu != null && tab != TAB_SHOTS) {
			shotMenu = null;
		}
		float open = PaneAnim.approach("pane.shot.ctx", shotMenu != null ? 1f : 0f, 18f);
		if (shotMenu != null) {
			shotMenuShown = shotMenu;
		}
		if (open < 0.02f || shotMenuShown == null) {
			return;
		}
		File file = shotMenuShown;
		boolean live = shotMenu != null;
		float w = 118f;
		float h = 5 * 20f + 8f;
		float x = Math.max(4f, Math.min(shotMenuX, vw - w - 4f));
		float y = Math.max(4f, Math.min(shotMenuY, vh - h - 4f));
		if (live) {
			block(0, 0, vw, vh, () -> shotMenu = null);
			block(x, y, w, h, () -> { });
		}
		inert = !live;
		PaneMenu.begin(c, shotMenuX, shotMenuY, x, y, w, h, shotMenuAt, live, open);
		PaneMenu.item(this, c, tr, shotMenuAt, live, open, 0, PaneMenu.Icon.VIEW, "pane.shot.m.view", "View", x, y + 4f, w,
			-1f, 0f, () -> {
				shotMenu = null;
				openViewer(file);
			});
		PaneMenu.item(this, c, tr, shotMenuAt, live, open, 1, PaneMenu.Icon.EDIT, "pane.shot.m.edit", "Edit", x, y + 24f, w,
			-1f, 0f, () -> {
				shotMenu = null;
				editShot(file);
			});
		PaneMenu.item(this, c, tr, shotMenuAt, live, open, 2, PaneMenu.Icon.OPEN, "pane.shot.m.open", "Open file", x, y + 44f,
			w, -1f, 0f, () -> {
				shotMenu = null;
				Util.getOperatingSystem().open(file);
			});
		PaneMenu.item(this, c, tr, shotMenuAt, live, open, 3, PaneMenu.Icon.FOLDER, "pane.shot.m.folder", "Show in folder", x,
			y + 64f, w, -1f, 0f, () -> {
				shotMenu = null;
				Util.getOperatingSystem().open(PaneShots.folder());
			});
		boolean waiting = shotArmed(file);
		PaneMenu.item(this, c, tr, shotMenuAt, live, open, 4, PaneMenu.Icon.DELETE, "pane.shot.m.del",
			waiting ? "Click again" : "Delete", x, y + 84f, w, waiting ? shotArmedLeft() : -1f, shotShake(), () -> {
				if (deleteShot(file)) {
					shotMenu = null;
				}
			});
		PaneMenu.end(c);
		inert = false;
	}

	void loadLooks() {
		this.looksSignature = PaneWardrobe.signature(ownWardrobe);
		this.looks = ownWardrobe ? PaneWardrobe.own() : PaneWardrobe.launcher();
	}

	/** Reloads the list when a file changed, and finishes an Essential import that was waiting. */
	private void refreshWardrobe() {
		long now = System.currentTimeMillis();
		if (now - looksChecked > 1000L) {
			looksChecked = now;
			if (!PaneWardrobe.signature(ownWardrobe).equals(looksSignature)) {
				loadLooks();
			}
		}
		if (essentialPending && !importing && now - essentialChecked > 1500L) {
			essentialChecked = now;
			if (PaneWardrobe.essentialCount() > 0) {
				importEssential();
			}
		}
	}

	private void importEssential() {
		if (importing) {
			return;
		}
		if (PaneWardrobe.essentialCount() == 0) {
			essentialPending = true;
			say("Essential has not loaded your skins yet");
			return;
		}
		essentialPending = false;
		importing = true;
		say("Importing from Essential...");
		PaneWardrobe.importEssential(message -> {
			importing = false;
			say(message);
			listScroll.reset();
			loadLooks();
			PaneNotify.add("import", "Essential import", message, TAB_WARDROBE);
		});
	}

	private void wardrobePanel(DrawContext c, TextRenderer tr) {
		refreshWardrobe();
		float[] r = panel(c, tr, "Wardrobe");
		float previewW = Math.max(130f, Math.min(230f, r[2] * 0.42f));
		float listW = r[2] - previewW - 8f;
		choice(c, tr, "pane.ward.tab", new String[] {"Launcher", "Pane"}, ownWardrobe ? 1 : 0, r[0] + 10f, r[1] + 28f,
			48f, i -> {
				if (ownWardrobe != (i == 1)) {
					changeContent(i == 1 ? 1 : -1);
					ownWardrobe = i == 1;
					listScroll.reset();
					cardAt.clear();
					loadLooks();
				}
			});
		float bx = r[0] + listW - 20f;
		refreshButton(c, bx, r[1] + 28f);
		if (ownWardrobe) {
			folderButton(c, "pane.ward.folder", bx - 23f, r[1] + 28f, PaneWardrobe.folder());
		}
		beginContent(c, r[0] + 1f, r[1] + 50f, listW, r[3] - 51f);
		wardrobeList(c, tr, r, listW);
		endContent(c);
		// the preview is the same on both tabs, so it stays still
		preview(c, tr, r[0] + listW + 2f, r[1] + 8f, previewW - 2f, r[3] - 16f);
		PaneUi.alpha = 1f;
	}

	/** Add a skin, and bring over Essential's. Returns the height used. */
	private float wardrobeTools(DrawContext c, TextRenderer tr, float x, float y, float w) {
		float used = smallButton(c, tr, "pane.ward.add", "Add skin", x, y, false, skins::openAdd);
		if (!PaneEssential.present()) {
			return 24f;
		}
		long last = PaneWardrobe.essentialImported();
		String label = importing ? "Importing..." : last > 0 ? "Essential imported" : "Import Essential";
		smallButton(c, tr, "pane.ward.import", label, x + used + 5f, y, last > 0 && !importing, this::importEssential);
		if (last <= 0) {
			return 24f;
		}
		String when = new java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date(last));
		PaneUi.text(c, tr, fit(tr, "Last import " + when + ". Importing again only adds new skins.", w, 0.7f), x + 2f,
			y + 21f, PaneUi.TEXT_DIM, 0.7f, false, false);
		return 33f;
	}

	/** A compact button that is as wide as its words, with a plus, a download arrow or a tick in front. */
	private float smallButton(DrawContext c, TextRenderer tr, String id, String label, float x, float y, boolean done,
			Runnable action) {
		float w = PaneUi.width(tr, label, 0.8f, false) + 27f;
		hint(id, x, y, w, 17f);
		float hv = area(id, x, y, w, 17f, action, null);
		PaneUi.rrect(c, x, y, w, 17f, 6f, PaneUi.fade(PaneUi.accent(), (done ? 0.16f : 0.32f) + 0.3f * hv));
		PaneUi.rrectBorder(c, x, y, w, 17f, 6f, 1f, PaneUi.fade(done ? PaneUi.GREEN : PaneUi.accent(), 0.65f));
		float ix = x + 11f;
		float iy = y + 8.5f;
		if (done) {
			PaneUi.line(c, ix - 3.5f, iy, ix - 1f, iy + 2.5f, 1.2f, PaneUi.GREEN);
			PaneUi.line(c, ix - 1f, iy + 2.5f, ix + 3.5f, iy - 2.5f, 1.2f, PaneUi.GREEN);
		} else if (id.equals("pane.ward.add")) {
			PaneUi.iconPlus(c, ix, iy, 7f, PaneUi.TEXT);
		} else {
			PaneUi.line(c, ix, iy - 4f, ix, iy + 1.5f, 1.2f, PaneUi.TEXT);
			PaneUi.line(c, ix - 2.5f, iy - 1f, ix, iy + 1.5f, 1.2f, PaneUi.TEXT);
			PaneUi.line(c, ix + 2.5f, iy - 1f, ix, iy + 1.5f, 1.2f, PaneUi.TEXT);
			PaneUi.line(c, ix - 3.5f, iy + 4f, ix + 3.5f, iy + 4f, 1.2f, PaneUi.TEXT);
		}
		PaneUi.text(c, tr, label, x + 19f, y + 4.8f, PaneUi.TEXT, 0.8f, false, false);
		return w;
	}

	private void wardrobeList(DrawContext c, TextRenderer tr, float[] r, float listW) {
		float top = r[1] + 54f;
		if (ownWardrobe) {
			top += wardrobeTools(c, tr, r[0] + 10f, top, listW - 16f);
			if (essentialPending && PaneEssential.present()) {
				float iw = listW - 16f;
				PaneUi.rrect(c, r[0] + 8f, top, iw, 46f, 8f, PaneUi.fade(PaneUi.YELLOW, 0.14f));
				PaneUi.rrectBorder(c, r[0] + 8f, top, iw, 46f, 8f, 1f, PaneUi.fade(PaneUi.YELLOW, 0.6f));
				centered(c, tr, fit(tr, "Open Essential once, then come back", iw - 10f, 0.85f), r[0] + 8f + iw / 2f,
					top + 7f, PaneUi.TEXT, 0.85f, false);
				float half = (iw - 18f) / 2f;
				popupButton(c, tr, "pane.ward.essential", "Open Essential", r[0] + 14f, top + 20f, half, true, () -> {
					resumeWardrobe = !inGame();
					PaneEssential.openWardrobe(this::say);
				});
				popupButton(c, tr, "pane.ward.retry", "Refresh now", r[0] + 20f + half, top + 20f, half, false, () -> {
					loadLooks();
					importEssential();
				});
				top += 52f;
			}
		}
		float view = r[1] + r[3] - 6f - top;
		if (looks.isEmpty()) {
			float cx = r[0] + listW / 2f;
			String first = ownWardrobe ? "No skins here yet"
				: PaneWardrobe.launcherFound() ? "No saved skins in the launcher" : "Launcher skin file not found";
			String second = ownWardrobe ? "Press Add skin to get started"
				: "Save a skin in the launcher, it shows up here";
			centered(c, tr, fit(tr, first, listW - 16f, 0.95f), cx, top + view / 2f - 12f, PaneUi.TEXT, 0.95f, false);
			centered(c, tr, fit(tr, second, listW - 16f, 0.8f), cx, top + view / 2f + 2f, PaneUi.TEXT_DIM, 0.8f, false);
			float cw = (listW - 22f - 5f * Math.max(0, (int) ((listW - 18f) / 60f) - 1))
				/ Math.max(1, (int) ((listW - 18f) / 60f));
			deletedCard(c, r[0] + 8f, top + 1f, cw, 98f);
			return;
		}
		int cols = Math.max(1, (int) ((listW - 18f) / 60f));
		float cellW = (listW - 22f - (cols - 1) * 5f) / cols;
		float cellH = 98f;
		int rows = (looks.size() + cols - 1) / cols;
		listScroll.update(rows * (cellH + 5f), view, dt);
		Identifier wornNow = PaneWardrobe.worn(username);
		beginList(c, r[0] + 6f, top, listW - 14f, view);
		for (int i = 0; i < looks.size(); i++) {
			PaneWardrobe.Look look = looks.get(i);
			float tx = (i % cols) * (cellW + 5f);
			float ty = (i / cols) * (cellH + 5f);
			// cards glide to their new place; a new one pops in
			boolean first = cardAt.isEmpty();
			float[] at = cardAt.computeIfAbsent(cardKey(look, i), key -> new float[] {tx, ty, first ? 1f : 0f});
			at[0] = ease(at[0], tx, 12f);
			at[1] = ease(at[1], ty, 12f);
			at[2] = ease(at[2], 1f, 9f);
			float x = r[0] + 8f + at[0];
			float y = top + 1f + at[1] - listScroll.pos;
			if (y + cellH < top || y > top + view) {
				continue;
			}
			boolean editable = look.file() != null;
			float hv = area("pane.look." + i, x, y, cellW, cellH, () -> PaneWardrobe.wear(look, this::say),
				editable ? () -> skins.openMenu(look, mx, my) : null);
			float picked = PaneAnim.approach(("pane.look.pick." + i).intern(), skins.menuFor(look) ? 1f : 0f, 14f);
			float flash = skins.savedFlash(look);
			boolean armed = skins.armed(look);
			float size = (0.5f + 0.5f * PaneAnim.easeOutBack(at[2]))
				* (1f + 0.06f * picked + 0.08f * (float) Math.sin(flash * Math.PI));
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(x + cellW / 2f + (armed ? skins.shake() : 0f), y + cellH / 2f);
			c.getMatrices().scale(size, size);
			c.getMatrices().translate(-x - cellW / 2f, -y - cellH / 2f);
			PaneUi.rrect(c, x, y, cellW, cellH, 8f, PaneUi.fade(0x30FFFFFF, 0.4f + 0.6f * Math.max(hv, picked)));
			if (armed) {
				PaneUi.rrect(c, x, y, cellW, cellH, 8f, 0x40F87171);
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.RED);
			}
			if (picked > 0.01f) {
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.fade(0xFFFFFFFF, picked));
			}
			if (flash > 0f) {
				PaneUi.rrect(c, x, y, cellW, cellH, 8f, PaneUi.fade(0x664ADE80, flash));
				PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 2f, PaneUi.fade(PaneUi.GREEN, flash));
			}
			Identifier skinId = PaneWardrobe.texture(look);
			if (skinId != null) {
				cardModel.layers = false;
				cardModel.model(c, skinId, look.slim(), x + cellW / 2f, y + cellH - 19f - 2f * hv, 2.15f + 0.1f * hv,
					0.45f + 0.25f * hv, 0.2f);
				if (skinId.equals(wornNow)) {
					PaneUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, PaneUi.accent());
				}
			}
			centered(c, tr, fit(tr, look.name(), cellW - 6f, 0.75f), x + cellW / 2f, y + cellH - 11f,
				PaneUi.TEXT, 0.75f, false);
			if (editable && (over(x, y, cellW, cellH) && clip != null && over(clip[0], clip[1], clip[2], clip[3])
					|| skins.armed(look))) {
				cardButton(c, "pane.look.edit." + i, x + cellW - 31f, y + 3f, false, () -> skins.openEdit(look));
				cardButton(c, "pane.look.del." + i, x + cellW - 16f, y + 3f, true, () -> skins.delete(look));
				if (skins.armed(look)) {
					PaneUi.rrect(c, x + 3f, y + 19f, cellW - 6f, 12f, 5f, 0xE6B42828);
					centered(c, tr, "Click again", x + cellW / 2f, y + 22f, 0xFFFFFFFF, 0.65f, true);
					PaneUi.rrect(c, x + 5f, y + 33f, (cellW - 10f) * skins.armedLeft(), 1.5f, 0.75f, PaneUi.RED);
				}
			}
			c.getMatrices().popMatrix();
		}
		deletedCard(c, r[0] + 8f, top + 1f - listScroll.pos, cellW, cellH);
		endList(c);
		scrollBar(c, listScroll, r[0] + listW - 5f, top, view);
	}

	private static String cardKey(PaneWardrobe.Look look, int i) {
		return look.file() != null ? look.file().getName() : "launcher." + i;
	}

	/** A deleted skin spins, shrinks away and bursts into red dots. */
	private void deletedCard(DrawContext c, float left, float top, float w, float h) {
		PaneWardrobe.Look gone = skins.ghost();
		float[] at = gone == null ? null : cardAt.get(cardKey(gone, 0));
		if (at == null) {
			return;
		}
		float t = skins.ghostProgress();
		float cx = left + at[0] + w / 2f;
		float cy = top + at[1] + h / 2f;
		float size = 1f - t * t;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx, cy);
		c.getMatrices().rotate(t * t * 0.5f);
		c.getMatrices().scale(size, size);
		c.getMatrices().translate(-cx, -cy);
		PaneUi.rrect(c, cx - w / 2f, cy - h / 2f, w, h, 8f, PaneUi.fade(0x80F87171, 1f - t));
		Identifier skinId = PaneWardrobe.texture(gone);
		if (skinId != null) {
			cardModel.layers = false;
			cardModel.model(c, skinId, gone.slim(), cx, cy + h / 2f - 19f, 2.15f, 0.45f + t * 3f, 0.2f);
		}
		c.getMatrices().popMatrix();
		float out = PaneAnim.easeOut(t);
		for (int i = 0; i < 10; i++) {
			double angle = i * Math.PI / 5;
			PaneUi.disc(c, cx + (float) Math.cos(angle) * 36f * out, cy + (float) Math.sin(angle) * 46f * out,
				2.5f * (1f - t), PaneUi.fade(PaneUi.RED, 1f - t));
		}
	}

	/** The small pencil and bin in the corner of a skin card. */
	private void cardButton(DrawContext c, String id, float x, float y, boolean bin, Runnable action) {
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

	private void refreshButton(DrawContext c, float x, float y) {
		PaneUi.rrect(c, x, y, 20f, 20f, 6f, PaneUi.FIELD);
		iconButton(c, "pane.ward.refresh", x, y, 20f, () -> {
			refreshedAt = System.currentTimeMillis();
			loadLooks();
			say("List refreshed");
		}, null, (d, cx, cy, col) -> {
			// an open circle, clockwise, with a head that points along the circle; one turn after a click
			float t = PaneAnim.enabled() ? PaneAnim.clamp01((System.currentTimeMillis() - refreshedAt) / 500f) : 1f;
			double turn = (1f - (1f - t) * (1f - t)) * Math.PI * 2;
			float rad = 4.6f * PaneUi.iconScale;
			double from = turn + Math.toRadians(20);
			double to = turn + Math.toRadians(300);
			float lx = cx + rad * (float) Math.cos(from);
			float ly = cy + rad * (float) Math.sin(from);
			for (int i = 1; i <= 18; i++) {
				double a = from + (to - from) * i / 18;
				float nx = cx + rad * (float) Math.cos(a);
				float ny = cy + rad * (float) Math.sin(a);
				PaneUi.line(d, lx, ly, nx, ny, 1.3f, col);
				lx = nx;
				ly = ny;
			}
			float ax = (float) -Math.sin(to);
			float ay = (float) Math.cos(to);
			float tipX = lx + ax * 3.2f;
			float tipY = ly + ay * 3.2f;
			for (int i = -3; i <= 3; i++) {
				float side = i / 3f * 2.6f;
				PaneUi.line(d, lx + (float) Math.cos(to) * side, ly + (float) Math.sin(to) * side, tipX, tipY, 0.9f, col);
			}
		}, PaneUi.TEXT);
	}

	/** Your current skin, large. Drag to turn it; the switch keeps it turning. */
	private void preview(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.FIELD);
		centered(c, tr, "Current skin", x + w / 2f, y + 8f, PaneUi.TEXT_DIM, 0.85f, false);
		PaneConfig cfg = PaneConfig.get();
		if (cfg.previewSpin && drag != Drag.PREVIEW) {
			previewYaw = (previewYaw + dt * 0.9f) % ((float) Math.PI * 2f);
		}
		// gliding back to the start position
		if (System.currentTimeMillis() - previewResetAt < 600L && drag != Drag.PREVIEW) {
			float full = (float) Math.PI * 2f;
			float off = ((previewYaw - 0.45f) % full + full * 1.5f) % full - full / 2f;
			previewYaw = 0.45f + ease(off, 0f, 12f);
			previewPitch = ease(previewPitch, 0.2f, 12f);
		}
		float stageH = h - 64f;
		area("pane.ward.turn", x + 2f, y + 18f, w - 4f, stageH, () -> {
			drag = Drag.PREVIEW;
			previewResetAt = 0L;
			ownSound = true;
		}, null);
		float unit = Math.max(1.5f, Math.min((stageH - 12f) / 36f, (w - 12f) / 19f));
		float feet = y + 18f + stageH / 2f + 16f * unit;
		PaneUi.ellipse(c, x + w / 2f, feet + unit, 9f * unit, 2.6f * unit, 0x55000000);
		try {
			Identifier picked = PaneWardrobe.worn(username);
			Identifier id = picked;
			boolean slim = PaneWardrobe.wornSlim(username);
			if (id == null && skin != null) {
				SkinTextures textures = skin.get();
				id = textures.body().texturePath();
				slim = textures.model() == PlayerSkinType.SLIM;
			}
			if (id != null) {
				previewModel.model(c, id, slim, x + w / 2f, feet, unit, previewYaw, previewPitch);
			}
		} catch (Throwable t) {
			skin = null;
		}
		// back to the start position
		PaneUi.rrect(c, x + w - 23f, y + 5f, 18f, 18f, 6f, PaneUi.FIELD);
		iconButton(c, "pane.ward.reset", x + w - 23f, y + 5f, 18f, () -> {
			previewResetAt = System.currentTimeMillis();
			cfg.previewSpin = false;
			PaneConfig.save();
		}, null, (d, cx, cy, col) -> {
			PaneUi.circleRing(d, cx, cy, 3.6f, 1.1f, col);
			PaneUi.disc(d, cx, cy, 1.2f, col);
			PaneUi.line(d, cx - 6f, cy, cx - 3.6f, cy, 1.1f, col);
			PaneUi.line(d, cx + 3.6f, cy, cx + 6f, cy, 1.1f, col);
			PaneUi.line(d, cx, cy - 6f, cx, cy - 3.6f, 1.1f, col);
			PaneUi.line(d, cx, cy + 3.6f, cx, cy + 6f, 1.1f, col);
		}, PaneUi.TEXT);
		// 3D layers and auto rotate switches
		settingSwitch(c, tr, "pane.ward.layers", "3D layers", x + 1f, y + h - 42f, w + 3f, cfg.skinLayers,
			() -> cfg.skinLayers = !cfg.skinLayers);
		float sy = y + h - 22f;
		float hv = area("pane.ward.spin", x + 6f, sy, w - 12f, 16f, () -> {
			cfg.previewSpin = !cfg.previewSpin;
			PaneConfig.save();
		}, null);
		float on = PaneAnim.approach("pane.ward.spin.knob", cfg.previewSpin ? 1f : 0f, 16f);
		PaneUi.rrect(c, x + 6f, sy, w - 12f, 16f, 6f, PaneUi.fade(0x26FFFFFF, 0.3f + 0.7f * hv));
		PaneUi.text(c, tr, "Auto rotate", x + 12f, sy + 4.2f, PaneUi.TEXT, 0.85f, false, false);
		float tx = x + w - 34f;
		PaneUi.rrect(c, tx, sy + 2.5f, 22f, 11f, 5.5f, PaneRender.lerp(0xFF3A4052, PaneUi.accent(), on));
		PaneUi.disc(c, tx + 5.5f + 11f * on, sy + 8f, 4f, 0xFFFFFFFF);
	}

	private void newsPanel(DrawContext c, TextRenderer tr) {
		float[] r = panel(c, tr, "News");
		float top = r[1] + 32f;
		float view = r[3] - 38f;
		float content = 0f;
		for (PaneNews.Item item : PaneNews.ITEMS) {
			content += 30f + item.lines().size() * 12f;
		}
		listScroll.update(content, view, dt);
		beginContent(c, r[0] + 1f, top, r[2] - 2f, view);
		beginList(c, r[0] + 8f, top, r[2] - 20f, view);
		float y = top - listScroll.pos;
		for (PaneNews.Item item : PaneNews.ITEMS) {
			float h = 24f + item.lines().size() * 12f;
			float x = r[0] + 10f;
			float w = r[2] - 26f;
			PaneUi.rrect(c, x, y, w, h, 8f, PaneUi.FIELD);
			PaneUi.text(c, tr, item.title(), x + 9f, y + 7f, PaneUi.TEXT, 1f, true, false);
			float vw2 = PaneUi.width(tr, item.version(), 0.75f, false);
			PaneUi.text(c, tr, item.version(), x + w - 9f - vw2, y + 8f,
				PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.4f), 0.75f, false, false);
			float ly = y + 21f;
			for (String line : item.lines()) {
				PaneUi.text(c, tr, fit(tr, line, w - 18f, 0.85f), x + 9f, ly, PaneUi.TEXT_DIM, 0.85f, false, false);
				ly += 12f;
			}
			y += h + 6f;
		}
		endList(c);
		scrollBar(c, listScroll, r[0] + r[2] - 9f, top, view);
		endContent(c);
		PaneUi.alpha = 1f;
	}

	// ================================================================== notifications
	private void notesPopup(DrawContext c, TextRenderer tr) {
		float open = fadeTo("pane.notes", notesOpen);
		if (open < 0.02f) {
			return;
		}
		List<PaneNotify.Note> notes = PaneNotify.list();
		float row = 30f;
		float view = Math.max(1, Math.min(5, notes.size())) * row;
		float w = 196f;
		float h = 30f + view;
		float x = Math.max(10f, bellRight + 40f - w);
		float y = 42f - (1f - open) * 10f;
		if (notesOpen) {
			hits.add(new Hit(0, 0, vw, vh, () -> notesOpen = false, null));
			hits.add(new Hit(x, y, w, h, () -> { }, null));
		}
		inert = !notesOpen;
		PaneUi.alpha = open;
		PaneUi.glass(c, x, y, w, h, 10f, 0xF8151821, 0x30FFFFFF);
		PaneUi.text(c, tr, "Notifications", x + 11f, y + 10f, PaneUi.TEXT, 0.95f, true, false);
		if (!notes.isEmpty()) {
			float hv = area("pane.notes.clear", x + w - 52f, y + 5f, 45f, 16f, PaneNotify::clear, null);
			PaneUi.rrect(c, x + w - 52f, y + 5f, 45f, 16f, 6f, PaneUi.fade(0x30FFFFFF, hv));
			centered(c, tr, "Clear all", x + w - 29.5f, y + 9.5f, PaneUi.TEXT_DIM, 0.75f, false);
		}
		float top = y + 25f;
		if (notes.isEmpty()) {
			centered(c, tr, "Nothing new", x + w / 2f, top + 11f, PaneUi.TEXT_DIM, 0.85f, false);
		} else {
			notesScroll.update(notes.size() * row, view, dt);
			beginList(c, x + 4f, top, w - 8f, view);
			for (int i = 0; i < notes.size(); i++) {
				PaneNotify.Note note = notes.get(i);
				float ry = top + i * row - notesScroll.pos;
				float hv = area("pane.note." + i, x + 6f, ry + 1f, w - 16f, row - 2f, () -> {
					notesOpen = false;
					tab = note.tab;
					listScroll.reset();
				}, null);
				PaneUi.rrect(c, x + 6f, ry + 1f, w - 16f, row - 2f, 7f, PaneUi.fade(0x30FFFFFF, 0.3f + 0.7f * hv));
				if (i < notesFresh) {
					PaneUi.disc(c, x + 13f, ry + row / 2f, 2.2f, PaneUi.accent());
				}
				PaneUi.text(c, tr, fit(tr, note.title, w - 40f, 0.85f), x + 20f, ry + 6f, PaneUi.TEXT, 0.85f, false, false);
				PaneUi.text(c, tr, fit(tr, note.text, w - 40f, 0.72f), x + 20f, ry + 18f, PaneUi.TEXT_DIM, 0.72f, false, false);
			}
			endList(c);
			scrollBar(c, notesScroll, x + w - 8f, top, view);
		}
		PaneUi.alpha = 1f;
		inert = false;
	}

	// ================================================================== bottom-left stack
	private void leftStack(DrawContext c, TextRenderer tr) {
		float p = PaneAnim.openProgress(90f, 380f);
		PaneUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * -26f, 0f);

		float x = 10f;
		float w = 158f;
		float yTele = vh - 10f - 18f;
		float yMusic = yTele - 4f - 92f;
		musicCard(c, tr, x, yMusic, w, 92f);
		telemetry(c, tr, x, yTele, w, 18f);

		c.getMatrices().popMatrix();
	}

	private void seek(float fraction) {
		PaneMedia.Now now = media();
		if (now != null) {
			PaneMedia.seek(fraction * now.length());
		} else {
			PaneMusic.seek(fraction);
		}
	}

	/** The media playing on the PC, or null when the card controls Pane's own music. */
	private PaneMedia.Now media() {
		return PaneConfig.get().menuMusicOnly ? null : PaneMedia.current();
	}

	private void setVolume(float v) {
		if (media() != null) {
			PaneMedia.volume(PaneAnim.clamp01(v));
		} else {
			PaneMusic.setVolume(v);
		}
	}

	private void releaseVolume() {
		if (media() == null) {
			PaneConfig.save();
		}
	}

	private void musicCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		int accent = PaneUi.accent();
		PaneUi.glass(c, x, y, w, h, 10f);
		PaneMedia.Now now = media();
		boolean pc = now != null;

		// thumbnail: opens your music folder
		float tx = x + 8f;
		float ty = y + 7f;
		hint("pane.music.folder", tx, ty, 26f, 26f);
		float th0 = area("pane.music.folder", tx, ty, 26f, 26f, () -> {
			if (media() != null) {
				PaneMedia.focus();
			} else {
				Util.getOperatingSystem().open(PaneMusic.folder());
			}
		}, null);
		float g = grow("pane.music.folder", tx, ty, 26f, 26f);
		PaneUi.rrect(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, PaneRender.lerp(accent, 0xFF000000, 0.55f));
		PaneUi.iconScale = 1f + 0.18f * th0;
		if (!pc || !PaneCover.draw(c, now.art(), tx - g, ty - g, 26f + 2 * g, 26f, 6f)) {
			PaneUi.iconNote(c, tx + 13f, ty + 13f, PaneUi.fade(0xFFFFFFFF, 0.85f));
		}
		PaneUi.iconScale = 1f;
		PaneUi.rrectBorder(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, 1f, 0x30FFFFFF);

		// small button in the corner of the cover: full screen player
		float shown = fadeTo("pane.cover.expand", over(tx - 2f, ty - 2f, 30f, 30f));
		if (shown > 0.02f) {
			float ex = tx + 15f;
			float ey = ty + 15f;
			hint("pane.cover.full", ex, ey, 13f, 13f);
			float eh = area("pane.cover.full", ex, ey, 13f, 13f,
				() -> this.client.setScreen(new PaneMediaScreen(this)), null);
			float before = PaneUi.alpha;
			PaneUi.alpha = before * shown;
			PaneUi.rrect(c, ex - eh, ey - eh, 13f + 2 * eh, 13f + 2 * eh, 4f,
				PaneRender.lerp(0xE0151821, 0xFF000000 | accent, eh));
			for (int s = -1; s <= 1; s += 2) {
				roundCorner(c, ex + 6.5f + s * 3.2f, ey + 6.5f - s * 3.2f, -s * 2.8f, s * 2.8f, 0.6f, 1.1f, PaneUi.TEXT);
			}
			PaneUi.alpha = before;
		}

		float textX = x + 40f;
		float maxW = x + w - 8f - textX;
		String title = pc ? now.title() : PaneMusic.title();
		String artist = pc ? (now.artist().isEmpty() ? now.app() : now.artist()) : PaneMusic.artist();
		PaneUi.text(c, tr, fit(tr, title, maxW, 1f), textX, y + 8f, PaneUi.TEXT, 1f, true, false);
		PaneUi.text(c, tr, fit(tr, artist, maxW, 0.8f), textX, y + 19f, PaneUi.TEXT_DIM, 0.8f, false, false);

		// where the sound comes from; click to switch when the PC is playing something
		boolean other = PaneMedia.current() != null;
		String source = pc ? "PC: " + now.app() : (other ? "Menu music - show PC" : "Menu music");
		float sh = 0f;
		if (other) {
			sh = area("pane.music.source", textX, y + 27f, maxW, 9f, () -> {
				PaneConfig cfg = PaneConfig.get();
				cfg.menuMusicOnly = !cfg.menuMusicOnly;
				PaneConfig.save();
			}, null);
		}
		PaneUi.text(c, tr, fit(tr, source, maxW, 0.7f), textX, y + 28f,
			PaneRender.lerp(PaneRender.lerp(accent, 0xFFFFFFFF, 0.3f), PaneUi.TEXT, sh), 0.7f, false, false);

		// previous / play / next
		float bcx = x + w / 2f;
		float bcy = y + 47f;
		iconButton(c, "pane.music.prev", bcx - 33f, bcy - 8f, 16f, () -> {
			if (media() != null) {
				PaneMedia.previous();
			} else {
				PaneMusic.skip(-1);
			}
		}, null, (d, cx, cy, col) -> PaneUi.iconSkip(d, cx, cy, true, col), PaneUi.TEXT);
		iconButton(c, "pane.music.next", bcx + 17f, bcy - 8f, 16f, () -> {
			if (media() != null) {
				PaneMedia.next();
			} else {
				PaneMusic.skip(1);
			}
		}, null, (d, cx, cy, col) -> PaneUi.iconSkip(d, cx, cy, false, col), PaneUi.TEXT);
		hint("pane.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		float hv = area("pane.music.play", bcx - 9f, bcy - 9f, 18f, 18f, () -> {
			if (media() != null) {
				PaneMedia.toggle();
			} else {
				PaneMusic.toggle();
			}
		}, null);
		float pg = grow("pane.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		PaneUi.disc(c, bcx, bcy, 8.5f + 0.8f * pg, PaneRender.lerp(0xFFE6E9F2, 0xFFFFFFFF, hv));
		int dark = 0xFF14161C;
		if (pc ? now.playing() : PaneMusic.playing()) {
			PaneUi.iconPause(c, bcx, bcy, dark);
		} else {
			PaneUi.iconPlay(c, bcx, bcy, dark);
		}

		// scrubber
		float ts = 0.75f;
		float ry = y + 60f;
		float length = pc ? now.length() : PaneMusic.length();
		float position = pc ? now.position() : PaneMusic.position();
		float frac = drag == Drag.SCRUB ? scrub : (length > 0f ? PaneAnim.clamp01(position / length) : 0f);
		String cur = time(frac * length);
		String tot = time(length);
		float slotW = PaneUi.width(tr, "00:00", ts, false);
		PaneUi.text(c, tr, cur, x + 8f, ry, PaneUi.TEXT_DIM, ts, false, false);
		PaneUi.text(c, tr, tot, x + w - 8f - PaneUi.width(tr, tot, ts, false), ry, PaneUi.TEXT_DIM, ts, false, false);
		barX = x + 8f + slotW + 4f;
		barW = x + w - 8f - slotW - 4f - barX;
		slider(c, "pane.music.bar", barX, ry + 3.5f, barW, frac, drag == Drag.SCRUB, () -> {
			drag = Drag.SCRUB;
			scrub = PaneAnim.clamp01((mx - barX) / barW);
		});

		// volume: speaker mutes, the bar sets the level
		float vy = y + 80f;
		float level = pc ? Math.max(0f, now.volume()) : (PaneMusic.muted() ? 0f : PaneMusic.volumeLevel());
		iconButton(c, "pane.mute", x + 8f, vy - 7f, 14f, () -> {
			PaneMedia.Now m = media();
			if (m == null) {
				PaneMusic.toggleMute();
			} else if (m.volume() > 0.001f) {
				unmuted = m.volume();
				PaneMedia.volume(0f);
			} else {
				PaneMedia.volume(unmuted);
			}
		}, null, (d, cx, cy, col) -> PaneUi.iconSpeaker(d, cx, cy, level <= 0.001f, col), PaneUi.TEXT);
		volX = x + 32f;
		volW = w - 32f - 34f;
		slider(c, "pane.music.vol", volX, vy, volW, level, drag == Drag.VOLUME, () -> {
			drag = Drag.VOLUME;
			setVolume((mx - volX) / volW);
		});
		String pct = Math.round(level * 100f) + "%";
		PaneUi.text(c, tr, pct, x + w - 8f - PaneUi.width(tr, pct, ts, false), vy - 3.4f, PaneUi.TEXT_DIM, ts, false, false);
	}

	private void slider(DrawContext c, String id, float x, float mid, float w, float frac, boolean held, Runnable press) {
		area(id, x - 4f, mid - 6f, w + 8f, 12f, press, null);
		float fat = fadeTo(id + ".fat", held || over(x - 4f, mid - 6f, w + 8f, 12f));
		float th = 2.6f + 1.4f * fat;
		PaneUi.rrect(c, x, mid - th / 2f, w, th, th / 2f, 0x2EFFFFFF);
		PaneUi.rrect(c, x, mid - th / 2f, Math.max(th, w * frac), th, th / 2f, PaneUi.accent());
		PaneUi.disc(c, x + w * frac, mid, 2.2f + 1.6f * fat, 0xFFFFFFFF);
	}

	/** FPS in the theme colour when it is good, orange when it is mediocre and red when it is bad. */
	private void telemetry(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.glass(c, x, y, w, h, 6f);
		int fps = this.client.getCurrentFps();
		int bars = fps >= 60 ? 3 : (fps >= 30 ? 2 : 1);
		int col = bars == 3 ? PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.3f) : (bars == 2 ? 0xFFFB923C : PaneUi.RED);
		float cy = y + h / 2f;
		for (int i = 0; i < 3; i++) {
			float bh = 3f + 2.5f * i;
			PaneUi.rrect(c, x + 8f + i * 3.6f, cy + 4f - bh, 2.4f, bh, 1f, i < bars ? col : 0x2EFFFFFF);
		}
		float used = PaneUi.text(c, tr, Integer.toString(fps), x + 22f, cy - 4f, col, 0.9f, true, false);
		PaneUi.text(c, tr, "FPS", x + 22f + used + 3f, cy - 3.4f, PaneUi.TEXT_FAINT, 0.75f, false, false);
		float mid = x + w / 2f + 6f;
		PaneUi.rrect(c, mid, y + 5f, 1f / PaneUi.px, 8f, 0f, 0x26FFFFFF);
		PaneUi.text(c, tr, "PING", mid + 9f, cy - 3.4f, PaneUi.TEXT_FAINT, 0.75f, false, false);
		PaneUi.text(c, tr, "-- ms", mid + 9f + 24f, cy - 4f, PaneUi.TEXT_DIM, 0.9f, false, false);
	}

	// ================================================================== bottom-right play card
	private void playCard(DrawContext c, TextRenderer tr) {
		float p = PaneAnim.openProgress(150f, 380f);
		PaneUi.alpha = p * contentProgress();
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * 26f, 0f);

		int accent = PaneUi.accent();
		float cardW = 176f;
		float cardH = 172f;
		float x = vw - 10f - cardW;
		float y = vh - 10f - cardH;
		PaneUi.glass(c, x, y, cardW, cardH, 10f);

		// ---- segmented toggle
		float sx = x + 10f;
		float sy = y + 10f;
		float sw = cardW - 20f;
		float sh = 20f;
		PaneUi.rrect(c, sx, sy, sw, sh, 8f, PaneUi.FIELD);
		PaneUi.rrectBorder(c, sx, sy, sw, sh, 8f, 1f, 0x1CFFFFFF);
		segX = sx + 2f;
		segW = (sw - 4f) / 2f;
		// no bounce: the pill glides, or follows the cursor while it is held
		boolean sliding = drag == Drag.SEGMENT && dragMoved;
		segPos = ease(segPos, sliding ? segDrag : (multiplayer ? 1f : 0f), sliding ? 30f : 12f);
		float held = fadeTo("pane.segheld", drag == Drag.SEGMENT);
		float pillX = segX + segPos * segW;
		PaneUi.rrect(c, pillX, sy + 2f, segW, sh - 4f, 6f, PaneUi.fade(accent, 0.38f + 0.17f * held));
		PaneUi.rrectBorder(c, pillX, sy + 2f, segW, sh - 4f, 6f, 1f, PaneUi.fade(accent, 0.9f));
		String[] labels = {"Singleplayer", "Multiplayer"};
		for (int i = 0; i < 2; i++) {
			final boolean mp = i == 1;
			float cellX = sx + 2f + i * segW;
			area("pane.seg." + i, cellX, sy, segW, sh, () -> {
				if (multiplayer != mp) {
					multiplayer = mp;
					return;
				}
				drag = Drag.SEGMENT;
				segPressed = mp;
				segDrag = segPos;
				pressX = mx;
				dragMoved = false;
			}, null);
			float on = i == 0 ? 1f - segPos : segPos;
			float lw = PaneUi.width(tr, labels[i], 0.95f, false);
			PaneUi.text(c, tr, labels[i], cellX + (segW - lw) / 2f, sy + sh / 2f - 4.3f,
				PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, on), 0.95f, false, false);
		}

		// ---- center display
		float icx = x + cardW / 2f;
		float icy = y + 50f;
		PaneUi.disc(c, icx, icy, 17f, PaneUi.fade(accent, 0.14f));
		PaneUi.circleRing(c, icx, icy, 17f, 1f / PaneUi.px, PaneUi.fade(accent, 0.35f));
		if (multiplayer) {
			PaneUi.iconGlobe(c, icx, icy, 11f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.45f));
		} else {
			PaneUi.iconPerson(c, icx, icy, 10f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.45f));
		}

		String last = multiplayer ? PaneConfig.get().lastServerName : lastWorldName;
		String status;
		String sub;
		if (multiplayer) {
			status = savedServers == 0 ? "No servers yet" : savedServers + (savedServers == 1 ? " server" : " servers");
		} else {
			status = "Your worlds";
		}
		if (last != null) {
			sub = fit(tr, "Last: " + last, cardW - 30f, 0.8f);
		} else if (multiplayer) {
			sub = savedServers == 0 ? "Add one to get started" : fit(tr, firstServer == null ? "" : firstServer,
				cardW - 30f, 0.8f);
		} else {
			sub = "Jump back into your adventure";
		}
		float stW = PaneUi.width(tr, status, 1f, true);
		PaneUi.text(c, tr, status, icx - stW / 2f, y + 70f, PaneUi.TEXT, 1f, true, false);
		float subW = PaneUi.width(tr, sub, 0.8f, false);
		PaneUi.text(c, tr, sub, icx - subW / 2f, y + 82f, PaneUi.TEXT_DIM, 0.8f, false, false);

		// + Add server (opens the server list, where servers are added)
		// the plus is drawn as a shape, so it is exactly centred next to the label
		String addLabel = multiplayer ? "Add server" : "New world";
		float lw = PaneUi.width(tr, addLabel, 0.85f, false);
		// same size for both labels, so the two buttons look and hover exactly alike
		float aw = 84f;
		float ax = icx - aw / 2f;
		float ay = y + 94f;
		float ah = 14f;
		float plus = ax + (aw - lw - 11f) / 2f;
		float av = area("pane.add", ax, ay, aw, ah, this::openAdd, null);
		float ag = grow("pane.add", ax, ay, aw, ah);
		PaneUi.rrect(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, PaneUi.fade(0x30FFFFFF, 0.5f + 0.5f * av));
		PaneUi.rrectBorder(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, 1f, 0x26FFFFFF);
		int addColor = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, av);
		PaneUi.iconPlus(c, plus + 3f, ay + ah / 2f, 6f, addColor);
		PaneUi.text(c, tr, addLabel, plus + 11f, ay + ah / 2f - 3.9f, addColor, 0.85f, false, false);

		// ---- primary button
		float bx = x + 10f;
		float by = y + 114f;
		float bw = cardW - 20f;
		float bh = 26f;
		float hv = area("pane.cta", bx, by, bw, bh, this::play, null);
		float cg = grow("pane.cta", bx, by, bw, bh);
		bx -= cg;
		by -= cg;
		bw += 2 * cg;
		bh += 2 * cg;
		PaneUi.rrect(c, bx - 3f, by - 3f, bw + 6f, bh + 6f, 12f, PaneUi.fade(accent, 0.07f + 0.10f * hv));
		PaneUi.rrect(c, bx - 1f, by - 1f, bw + 2f, bh + 2f, 10f, PaneUi.fade(accent, 0.16f + 0.16f * hv));
		PaneUi.rrect(c, bx, by, bw, bh, 9f, PaneRender.lerp(accent, 0xFFFFFFFF, 0.12f * hv));
		PaneUi.rrect(c, bx + 9f, by + 1f / PaneUi.px, bw - 18f, 1f / PaneUi.px, 0f, 0x38FFFFFF);
		String cta = multiplayer ? "Server list" : "World list";
		float cw = PaneUi.width(tr, cta, 1f, true);
		PaneUi.text(c, tr, cta, bx + (bw - cw) / 2f, by + bh / 2f - 4.5f, 0xFFFFFFFF, 1f, true, false);

		// ---- play last played
		boolean can = multiplayer ? PaneConfig.get().lastServerAddress != null : lastWorld != null;
		float lx = x + 10f;
		float ly = y + 145f;
		float lwide = cardW - 20f;
		float lh = 20f;
		float fh = area("pane.last", lx, ly, lwide, lh, can ? this::playLast : null, null);
		PaneUi.rrect(c, lx, ly, lwide, lh, 8f, PaneUi.fade(0x30FFFFFF, can ? 0.5f + 0.5f * fh : 0.25f));
		PaneUi.rrectBorder(c, lx, ly, lwide, lh, 8f, 1f, 0x26FFFFFF);
		int fcol = can ? PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, fh) : PaneUi.TEXT_FAINT;
		String lastLabel = can ? "Play last played" : "Nothing played yet";
		float llw = PaneUi.width(tr, lastLabel, 0.85f, false);
		float start = lx + (lwide - llw - (can ? 11f : 0f)) / 2f;
		if (can) {
			PaneUi.iconPlay(c, start + 3f, ly + lh / 2f, fcol);
			start += 11f;
		}
		PaneUi.text(c, tr, lastLabel, start, ly + lh / 2f - 3.9f, fcol, 0.85f, false, false);

		c.getMatrices().popMatrix();
	}

	private void play() {
		if (multiplayer) {
			this.client.setScreen(new MultiplayerScreen(this));
		} else {
			this.client.setScreen(new SelectWorldScreen(this));
		}
	}

	/** Both buttons go straight to the screen that creates the thing. */
	private void openAdd() {
		if (!multiplayer) {
			CreateWorldScreen.show(this.client, () -> this.client.setScreen(this));
			return;
		}
		ServerInfo info = new ServerInfo(I18n.translate("selectServer.defaultName"), "", ServerInfo.ServerType.OTHER);
		this.client.setScreen(new AddServerScreen(this, Text.translatable("manageServer.add.title"), confirmed -> {
			if (confirmed) {
				ServerList list = new ServerList(this.client);
				list.loadFile();
				list.add(info, false);
				list.saveFile();
			}
			this.client.setScreen(this);
		}, info));
	}
}
