package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;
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
 * CoolMenu main menu: dark glassmorphic HUD (top bar, media card bottom-left, play card bottom-right) over
 * the miniature world, with your own skin standing in it.
 *
 * Immediate-mode UI: every frame the draw methods register clickable rectangles ({@link #area}), and
 * {@link #mouseClicked} runs the action of the topmost one. Layout is done in "layout units" and the
 * whole HUD is scaled down uniformly on small windows / high GUI scales ({@link #k}).
 */
public class CoolTitleScreen extends Screen {
	private static final String[] TABS = {"Play", "Wardrobe", "Screenshots", "Mods", "News"};
	private static final int TAB_WARDROBE = 1;
	private static final int TAB_SHOTS = 2;
	private static final int TAB_MODS = 3;
	private static final int TAB_NEWS = 4;
	/** Put your invite link here; the Discord button does nothing while this is empty. */
	private static final String DISCORD_URL = "";

	/** Layout is designed for at least this many units; below that everything is scaled down. */
	private static final float MIN_W = 600f;
	private static final float MIN_H = 300f;

	/** What the held mouse button is dragging. */
	private enum Drag {
		NONE, SCRUB, VOLUME, SEGMENT, NAV, PLAYER, PREVIEW, BAR, SETTING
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
	private Drag drag = Drag.NONE;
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
	private List<CoolModButtons.Entry> modButtons = List.of();
	private List<File> shots = List.of();
	private List<CoolWardrobe.Look> looks = List.of();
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
	private final CoolPlayer cardModel = new CoolPlayer();
	private final CoolPlayer previewModel = new CoolPlayer();
	private float previewYaw = 0.45f;
	private float previewPitch = 0.2f;
	// mods tab: our own client mods, and everything that is installed
	private boolean installedMods;
	private boolean showLibraries;
	private String selectedMod;
	private long modsShownAt;
	private int shownTab = -1;
	private java.util.function.Consumer<Float> setting;
	private float settingX;
	private float settingW = 1f;
	private final Map<String, Float> pills = new HashMap<>();
	// screenshot grid: cards glide to their new place when the number per row changes
	private final Map<File, float[]> shotCards = new HashMap<>();
	private long shotColumnsAt;
	/** Set by an action that plays its own sound. */
	private boolean ownSound;
	private final CoolScroll modsScroll = new CoolScroll();
	private final CoolScroll listScroll = new CoolScroll();
	private CoolScroll barDrag;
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
	private boolean inert;
	private float vw;
	private float vh;
	private float mx;
	private float my;
	private float dt = 0.016f;
	private long lastFrame = System.nanoTime();

	private boolean anchored;
	private float feetX;
	private float feetY;
	private float block;

	// ---- smoothed values
	private float segPos = Float.NaN;
	private float parX = Float.NaN;
	private float parY = Float.NaN;
	private final CoolPlayer player = new CoolPlayer();
	private float ulX = Float.NaN;
	private float ulW = Float.NaN;

	public CoolTitleScreen() {
		super(Text.literal("CoolMenu"));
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
		CoolMedia.start();
		CoolMusic.init();
		this.shots = CoolShots.list();
		shotCards.keySet().retainAll(shots);
		loadLooks();
		try {
			this.skin = this.client.getSkinProvider().supplySkinTextures(this.client.getGameProfile(), false);
		} catch (Throwable t) {
			this.skin = null;
		}
		try {
			ServerList list = new ServerList(this.client);
			list.loadFile();
			this.savedServers = list.size();
			this.firstServer = this.savedServers > 0 ? list.get(0).name : null;
		} catch (Throwable t) {
			this.savedServers = 0;
			this.firstServer = null;
		}
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false; // like the vanilla title screen
	}

	/**
	 * The village covers the whole screen, so vanilla's panorama is only drawn when the
	 * "Background" setting is off.
	 */
	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		if (!CoolConfig.get().overlay) {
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
		CoolUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		hits.clear();
		tip = null;
		CoolUi.alpha = 1f;
		if (tab != shownTab) {
			shownTab = tab;
			modsShownAt = System.currentTimeMillis();
		}

		TextRenderer tr = this.textRenderer;
		parX = ease(parX, CoolAnim.clamp01(mouseX / (float) Math.max(1, this.width)) * 2f - 1f, 4f);
		parY = ease(parY, CoolAnim.clamp01(mouseY / (float) Math.max(1, this.height)) * 2f - 1f, 4f);

		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		boolean village = CoolConfig.get().overlay;
		if (village) {
			CoolScene.draw(c, vw, vh, parX, parY);
		}
		// where the player stands: in the village, or simply in the middle of the vanilla background
		anchored = !village || CoolScene.ready;
		feetX = village ? CoolScene.playerX : vw / 2f;
		feetY = village ? CoolScene.playerY : vh * 0.66f;
		block = village ? CoolScene.block : Math.max(vw / 42f, vh / 24f);
		if (tab == 0) {
			figure(c);
		}
		if (village) {
			CoolScene.snow(c, vw, vh);
		}
		// soft dark gradients so the HUD stays readable
		c.fillGradient(0, 0, (int) Math.ceil(vw), (int) (vh * 0.2f), 0x90070918, 0x00070918);
		c.fillGradient(0, (int) (vh * 0.75f), (int) Math.ceil(vw), (int) Math.ceil(vh), 0x00070918, 0x90070918);

		// while the popup or dropdown is open nothing underneath may react to the mouse
		float realX = mx;
		float realY = my;
		if (popup || menuOpen || modsOpen) {
			mx = -1000f;
			my = -1000f;
		}

		nameTag(c, tr);
		topBar(c, tr);
		leftStack(c, tr);
		if (tab == 0) {
			playCard(c, tr);
		} else if (tab == TAB_SHOTS) {
			shotsPanel(c, tr);
		} else if (tab == TAB_WARDROBE) {
			wardrobePanel(c, tr);
		} else if (tab == TAB_NEWS) {
			newsPanel(c, tr);
		} else if (tab == TAB_MODS) {
			modsPanel(c, tr);
		}
		mx = realX;
		my = realY;
		accountMenu(c, tr);
		modsPopup(c, tr);
		accountPopup(c, tr);
		toast(c, tr);
		tooltip(c, tr);
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
	}

	/** Smoothly follows 0 or 1; used for everything that needs a way in AND a way out without bouncing. */
	private float fadeTo(String id, boolean on) {
		return CoolAnim.approach(id.intern(), on ? 1f : 0f, 14f);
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
		if (!popup && !menuOpen && !modsOpen) {
			area("cm.figure", px - 9f * unit, py - 32f * unit, 18f * unit, 34f * unit, () -> {
				drag = Drag.PLAYER;
				pressX = mx;
				dragMoved = false;
			}, null);
		}
		try {
			SkinTextures textures = skin.get();
			Identifier picked = CoolWardrobe.worn(username);
			player.draw(c, picked != null ? picked : textures.body().texturePath(),
				picked != null ? CoolWardrobe.wornSlim() : textures.model() == PlayerSkinType.SLIM, px, py, unit,
				(mx - vw / 2f) / (vw * 0.55f), (my - vh / 2f) / vh, dt);
		} catch (Throwable t) {
			skin = null; // never let a broken skin take the menu down
		}
	}

	/** Dark pill above the player's head: [Username] [You]. */
	private void nameTag(DrawContext c, TextRenderer tr) {
		float p = Math.min(fadeTo("cm.tag", tab == 0), CoolAnim.openProgress(220f, 420f));
		if (p < 0.02f || !anchored || skin == null) {
			return;
		}
		int accent = CoolUi.accent();
		CoolUi.alpha = p;
		String name = fit(tr, username, 130f, 1f);
		float nameW = CoolUi.width(tr, name, 1f, true);
		float youW = CoolUi.width(tr, "You", 0.8f, false);
		float h = 17f;
		float w = 9f + nameW + 6f + youW + 10f + 4f;
		float x = feetX - w / 2f;
		float y = feetY - 31f * block * 0.115f - 20f + (1f - p) * 6f;
		CoolUi.glass(c, x, y, w, h, 8.5f, 0xD00F1117, 0x2EFFFFFF);
		CoolUi.text(c, tr, name, x + 9f, y + h / 2f - 4.5f, CoolUi.TEXT, 1f, true, false);
		float px0 = x + 9f + nameW + 6f;
		CoolUi.rrect(c, px0, y + 3.5f, youW + 10f, h - 7f, 5f, CoolUi.fade(accent, 0.30f));
		CoolUi.rrectBorder(c, px0, y + 3.5f, youW + 10f, h - 7f, 5f, 1f, CoolUi.fade(accent, 0.85f));
		CoolUi.text(c, tr, "You", px0 + 5f, y + h / 2f - 3.6f, CoolRender.lerp(accent, 0xFFFFFFFF, 0.6f), 0.8f, false, false);
		CoolUi.alpha = 1f;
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
			case SCRUB -> scrub = CoolAnim.clamp01((x - barX) / barW);
			case VOLUME -> setVolume((x - volX) / volW);
			case SEGMENT -> {
				segDrag = CoolAnim.clamp01((x - segX - segW / 2f) / segW);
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
			case SETTING -> setting.accept(CoolAnim.clamp01((x - settingX) / settingW));
			case BAR -> barDrag.drag((float) click.y() / k, barGrab);
			case PREVIEW -> {
				previewYaw += (float) deltaX / k * 0.03f;
				previewPitch = Math.max(-0.1f, Math.min(0.65f, previewPitch + (float) deltaY / k * 0.01f));
			}
			case PLAYER -> player.yaw += (float) deltaX / k * 0.03f;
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
			case BAR, PREVIEW -> {
			}
			case SETTING -> CoolConfig.save();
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
		if (tab == TAB_SHOTS && columnsArea != null
			&& over(columnsArea[0], columnsArea[1], columnsArea[2], columnsArea[3])) {
			setColumns(CoolConfig.get().shotColumns - (int) Math.signum(vertical));
			return true;
		}
		if (tab == TAB_SHOTS || tab == TAB_WARDROBE || tab == TAB_NEWS || tab == TAB_MODS) {
			listScroll.wheel(vertical);
			return true;
		}
		return super.mouseScrolled(x, y, horizontal, vertical);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.isEscape() && popup) {
			closePopup();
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
		if (input.isEscape()) {
			openOptions();
			return true;
		}
		return super.keyPressed(input);
	}

	// ================================================================== accounts
	private void toggleMenu() {
		menuOpen = !menuOpen;
		menuScroll = 0;
	}

	private void accountMenu(DrawContext c, TextRenderer tr) {
		float open = fadeTo("cm.menu", menuOpen);
		if (open < 0.02f) {
			return;
		}
		List<CoolAccounts.Account> saved = CoolAccounts.data().accounts;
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
		CoolUi.alpha = open;
		CoolUi.glass(c, x, y, w, h, 10f, 0xF5151821, 0x30FFFFFF);

		float ry = y + 4f;
		accountRow(c, tr, "cm.acc.launch", CoolAccounts.launchName(), CoolFace.skin(CoolAccounts.launchUuid()), x + 4f, ry, w - 8f, () -> {
			CoolAccounts.useLaunchAccount();
			menuOpen = false;
			say("Now playing as " + CoolAccounts.launchName());
			clearAndInit();
		}, null);
		ry += 22f;
		for (int i = menuScroll; i < menuScroll + visible; i++) {
			CoolAccounts.Account account = saved.get(i);
			accountRow(c, tr, "cm.acc." + account.uuid, account.name, CoolFace.skin(account.uuid), x + 4f, ry, w - 8f, () -> {
				if (!busy) {
					busy = true;
					menuOpen = false;
					say("Signing in as " + account.name + "...");
					CoolAccounts.switchTo(account, listener(++attempt));
				}
			}, () -> CoolAccounts.remove(account));
			ry += 22f;
		}

		CoolUi.rrect(c, x + 8f, ry + 2f, w - 16f, 1f / CoolUi.px, 0f, 0x22FFFFFF);
		float hv = area("cm.acc.add", x + 4f, ry + 5f, w - 8f, 20f, this::addAccount, null);
		CoolUi.rrect(c, x + 4f, ry + 5f, w - 8f, 20f, 7f, CoolUi.fade(CoolUi.accent(), 0.18f + 0.30f * hv));
		float tw = CoolUi.width(tr, "Add account", 0.9f, false);
		float left = x + (w - tw - 11f) / 2f;
		CoolUi.iconPlus(c, left + 3.5f, ry + 15f, 7f, CoolUi.TEXT);
		CoolUi.text(c, tr, "Add account", left + 11f, ry + 11f, CoolUi.TEXT, 0.9f, false, false);
		CoolUi.alpha = 1f;
		inert = false;
	}

	private void accountRow(DrawContext c, TextRenderer tr, String id, String name, Supplier<SkinTextures> face,
			float x, float y, float w, Runnable pick, Runnable remove) {
		float hv = area(id, x, y, w, 21f, pick, null);
		CoolUi.rrect(c, x, y, w, 21f, 7f, CoolUi.fade(0x26FFFFFF, hv));
		float nudge = CoolAnim.spring(("row." + id).intern(), over(x, y, w, 21f) ? 2f : 0f);
		// the face of the signed-in account is already loaded for the top bar
		head(c, name.equals(username) && skin != null ? skin : face, x + 5f + nudge, y + 3.5f, 14f);
		CoolUi.text(c, tr, fit(tr, name, w - 42f, 0.95f), x + 23f + nudge, y + 6.2f, CoolUi.TEXT, 0.95f, false, false);
		if (name.equals(username)) {
			int tick = CoolRender.lerp(CoolUi.accent(), 0xFFFFFFFF, 0.35f);
			CoolUi.line(c, x + w - 13f, y + 10.5f, x + w - 10.8f, y + 12.8f, 1.2f, tick);
			CoolUi.line(c, x + w - 10.8f, y + 12.8f, x + w - 6.5f, y + 8.2f, 1.2f, tick);
		} else if (remove != null && over(x, y, w, 21f)) {
			float rh = area(id + ".x", x + w - 17f, y + 3f, 15f, 15f, remove, null);
			CoolUi.text(c, tr, "x", x + w - 12f, y + 5.8f, CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.RED, rh), 1f, false, false);
		}
	}

	private void addAccount() {
		menuOpen = false;
		popup = true;
		busy = true;
		code = null;
		status = "";
		int mine = ++attempt;
		CoolAccounts.addAccount((user, url) -> this.client.execute(() -> {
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

	private void say(String message) {
		status = message;
		statusUntil = System.currentTimeMillis() + 5000L;
	}

	private void closePopup() {
		attempt++;
		popup = false;
		busy = false;
	}

	private void accountPopup(DrawContext c, TextRenderer tr) {
		float open = fadeTo("cm.popup", popup);
		if (open < 0.02f) {
			return;
		}
		if (popup) {
			hits.add(new Hit(0, 0, vw, vh, () -> { }, null));
		}
		inert = !popup;
		CoolUi.alpha = open;
		CoolUi.rrect(c, 0, 0, vw, vh, 0f, 0x99000000);
		float w = 230f;
		float h = 156f;
		float x = Math.round((vw - w) / 2f);
		float y = (vh - h) / 2f + (1f - open) * 14f;
		CoolUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		centered(c, tr, "Add account", x + w / 2f, y + 12f, CoolUi.TEXT, 1.15f, true);

		if (code != null) {
			centered(c, tr, "Enter this code on the Microsoft website", x + w / 2f, y + 32f, CoolUi.TEXT_DIM, 0.85f, false);
			CoolUi.rrect(c, x + 12f, y + 48f, w - 24f, 30f, 8f, CoolUi.FIELD);
			centered(c, tr, code, x + w / 2f, y + 56f, CoolRender.lerp(CoolUi.accent(), 0xFFFFFFFF, 0.55f), 1.6f, true);
			copyButton(c, x + w - 38f, y + 52f);
			popupButton(c, tr, "cm.pop.open", "Open website", x + 12f, y + 100f, w - 24f, true,
				() -> Util.getOperatingSystem().open(URI.create(website)));
			popupButton(c, tr, "cm.pop.cancel", "Cancel", x + 12f, y + 130f, w - 24f, false, this::closePopup);
		} else {
			centered(c, tr, fit(tr, status.isEmpty() ? "Contacting Microsoft..." : status, w - 20f, 0.9f), x + w / 2f, y + 58f,
				busy ? CoolUi.TEXT_DIM : CoolUi.YELLOW, 0.9f, false);
			if (!busy) {
				popupButton(c, tr, "cm.pop.retry", "Try again", x + 12f, y + 106f, w - 24f, true, this::addAccount);
			}
			popupButton(c, tr, "cm.pop.cancel", "Cancel", x + 12f, y + 130f, w - 24f, false, this::closePopup);
		}
		CoolUi.alpha = 1f;
		inert = false;
	}

	private void copyButton(DrawContext c, float x, float y) {
		boolean copied = System.currentTimeMillis() - copiedAt < 1800L;
		iconButton(c, "cm.pop.copy", x, y, 22f, () -> {
			this.client.keyboard.setClipboard(code);
			copiedAt = System.currentTimeMillis();
		}, null, (d, cx, cy, col) -> {
			if (copied) {
				CoolUi.line(d, cx - 4f, cy, cx - 1f, cy + 3f, 1.4f, CoolUi.GREEN);
				CoolUi.line(d, cx - 1f, cy + 3f, cx + 4.5f, cy - 3f, 1.4f, CoolUi.GREEN);
			} else {
				CoolUi.rrectBorder(d, cx - 1.5f, cy - 5f, 6.5f, 8f, 1.8f, Math.max(1f, CoolUi.px), col);
				CoolUi.rrect(d, cx - 5f, cy - 2f, 6.5f, 8f, 1.8f, CoolUi.HOLE);
				CoolUi.rrectBorder(d, cx - 5f, cy - 2f, 6.5f, 8f, 1.8f, Math.max(1f, CoolUi.px), col);
			}
		}, CoolUi.TEXT);
	}

	private void folderButton(DrawContext c, String id, float x, float y, java.io.File folder) {
		CoolUi.rrect(c, x, y, 20f, 20f, 6f, CoolUi.FIELD);
		iconButton(c, id, x, y, 20f, () -> Util.getOperatingSystem().open(folder), null, (d, cx, cy, col) -> {
			CoolUi.rrect(d, cx - 6f, cy - 5f, 6f, 4f, 1.2f, col);
			CoolUi.rrect(d, cx - 6f, cy - 3f, 12f, 8f, 1.6f, col);
		}, CoolUi.TEXT);
	}

	private void popupButton(DrawContext c, TextRenderer tr, String id, String label, float x, float y, float w,
			boolean primary, Runnable action) {
		float hv = area(id, x, y, w, 20f, action, null);
		float g = grow(id, x, y, w, 20f);
		int fill = primary ? CoolRender.lerp(CoolUi.accent(), 0xFFFFFFFF, 0.12f * hv) : CoolUi.fade(0x40FFFFFF, 0.45f + 0.4f * hv);
		CoolUi.rrect(c, x - g, y - g, w + 2 * g, 20f + 2 * g, 8f, fill);
		centered(c, tr, label, x + w / 2f, y + 5.6f, 0xFFFFFFFF, 0.95f, primary);
	}

	private void toast(DrawContext c, TextRenderer tr) {
		float open = fadeTo("cm.toast", !popup && System.currentTimeMillis() < statusUntil);
		if (open < 0.02f) {
			return;
		}
		CoolUi.alpha = open;
		float w = CoolUi.width(tr, status, 0.9f, false) + 24f;
		float x = (vw - w) / 2f;
		float y = 26f + 18f * open;
		CoolUi.glass(c, x, y, w, 18f, 9f, 0xF0151821, 0x30FFFFFF);
		CoolUi.text(c, tr, status, x + 12f, y + 5f, CoolUi.TEXT, 0.9f, false, false);
		CoolUi.alpha = 1f;
	}

	private void centered(DrawContext c, TextRenderer tr, String s, float cx, float y, int color, float scale, boolean bold) {
		CoolUi.text(c, tr, s, cx - CoolUi.width(tr, s, scale, bold) / 2f, y, color, scale, bold, false);
	}

	/** Extra size for a button background: bounces out on hover and squeezes while pressed. */
	private float grow(String id, float x, float y, float w, float h) {
		boolean hot = over(x, y, w, h);
		return CoolAnim.spring(("grow." + id).intern(), hot ? (mouseDown ? -1.2f : 1.6f) : 0f);
	}

	// ================================================================== helpers
	private float ease(float cur, float target, float speed) {
		if (Float.isNaN(cur) || !CoolAnim.enabled()) {
			return target;
		}
		return cur + (target - cur) * (1f - (float) Math.exp(-dt * speed));
	}

	private boolean over(float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** Registers a clickable rectangle and returns its smoothed hover amount (0..1). */
	private float area(String id, float x, float y, float w, float h, Runnable left, Runnable right) {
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
		return CoolAnim.approach(id.intern(), hot ? 1f : 0f, 16f);
	}

	private String fit(TextRenderer tr, String s, float maxW, float scale) {
		if (CoolUi.width(tr, s, scale, false) <= maxW) {
			return s;
		}
		int end = s.length();
		while (end > 0 && CoolUi.width(tr, s.substring(0, end) + "...", scale, false) > maxW) {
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
		if (textures != null) {
			try {
				CoolFace.draw(c, textures.get().body().texturePath(), x, y, size, 4f);
				return;
			} catch (Throwable ignored) {
			}
		}
		CoolUi.rrect(c, x, y, size, size, 4f, 0xFF3A4156);
	}

	private String tip;
	private float tipX;
	private float tipY;

	private String tipFor(String id) {
		return switch (id) {
			case "cm.discord" -> "Discord";
			case "cm.bell" -> "Notifications";
			case "cm.mods" -> "Mod buttons";
			case "cm.settings" -> "Options (right-click: CoolMenu)";
			case "cm.full" -> this.client.getWindow().isFullscreen() ? "Exit fullscreen" : "Fullscreen";
			case "cm.quit" -> "Quit game";
			case "cm.mute" -> "Mute / unmute";
			case "cm.cover.full" -> "Full screen";
			case "cm.music.prev" -> "Previous";
			case "cm.music.next" -> "Next";
			case "cm.music.play" -> "Play / pause";
			case "cm.music.folder" -> media() != null ? "Show where it plays" : "Open music folder";
			case "cm.shots.folder" -> "Open screenshots folder";
			case "cm.ward.folder" -> "Open skin folder";
			case "cm.ward.refresh" -> "Refresh the list";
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
		float w = CoolUi.width(tr, tip, 0.8f, false) + 10f;
		float x = Math.max(2f, Math.min(vw - w - 2f, tipX - w / 2f));
		float y = tipY + 16f > vh ? tipY - 36f : tipY + 5f;
		CoolUi.rrect(c, x, y, w, 14f, 5f, 0xF0151821);
		centered(c, tr, tip, x + w / 2f, y + 3.5f, CoolUi.TEXT, 0.8f, false);
	}

	private void iconButton(DrawContext c, String id, float x, float y, float size, Runnable left, Runnable right,
			IconPainter painter, int hoverColor) {
		hint(id, x, y, size, size);
		float h = area(id, x, y, size, size, left, right);
		float g = grow(id, x, y, size, size);
		CoolUi.rrect(c, x - g, y - g, size + 2 * g, size + 2 * g, 6f + g, CoolUi.fade(0x2AFFFFFF, h));
		int col = CoolRender.lerp(CoolUi.TEXT_DIM, hoverColor, h);
		CoolUi.iconScale = 1f + 0.22f * h;
		painter.paint(c, x + size / 2f, y + size / 2f, col);
		CoolUi.iconScale = 1f;
	}

	// ================================================================== top bar
	private void topBar(DrawContext c, TextRenderer tr) {
		float p = CoolAnim.openProgress(0f, 380f);
		CoolUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(0f, (1f - p) * -16f);

		int accent = CoolUi.accent();
		float bx = 10f;
		float by = 8f;
		float bw = vw - 20f;
		float bh = 30f;
		float cy = by + bh / 2f;
		CoolUi.glass(c, bx, by, bw, bh, 10f);

		// ---- left: logo + brand (TODO: swap the generated logo for a texture when you have one)
		float lx = bx + 8f;
		float ly = cy - 9f;
		CoolUi.rrect(c, lx, ly, 18f, 18f, 6f, accent);
		CoolUi.rrectBorder(c, lx, ly, 18f, 18f, 6f, 1f, 0x44FFFFFF);
		float cw = CoolUi.width(tr, "C", 1f, true);
		CoolUi.text(c, tr, "C", lx + 9f - cw / 2f, cy - 4.5f, 0xFFFFFFFF, 1f, true, false);
		float brandX = lx + 18f + 6f;
		float brandW = CoolUi.text(c, tr, "CoolMenu", brandX, cy - 4.5f, CoolUi.TEXT, 1f, true, false);
		float leftEnd = brandX + brandW + 14f;

		// ---- right cluster geometry
		String name = fit(tr, username, 62f, 0.95f);
		float nameW = CoolUi.width(tr, name, 0.95f, false);
		float pillW = 5f + 14f + 5f + nameW + 6f + 8f + 7f;
		float iconsW = 4 * 18f + 3 * 3f;
		float winW = 2 * 18f + 3f;
		float rightW = iconsW + 8f + pillW + 8f + winW;
		float rx = bx + bw - 8f - rightW;

		// ---- center: tabs
		float[] tw = new float[TABS.length];
		float sum = 0f;
		for (int i = 0; i < TABS.length; i++) {
			tw[i] = CoolUi.width(tr, TABS[i], 1f, false);
			sum += tw[i];
		}
		float avail = (rx - 8f) - leftEnd;
		float pad = Math.max(4f, Math.min(11f, (avail - sum) / (2f * TABS.length)));
		float total = sum + 2f * pad * TABS.length;
		float tabsX = Math.max(leftEnd, Math.min(vw / 2f - total / 2f, rx - 8f - total));
		float tx = tabsX;
		if (!Float.isNaN(ulX)) {
			CoolUi.rrect(c, ulX - pad + 2f, by + 5f, ulW + 2f * pad - 4f, bh - 10f, 7f, 0x1CFFFFFF);
		}
		for (int i = 0; i < TABS.length; i++) {
			float cellW = tw[i] + 2f * pad;
			final int index = i;
			tabCenter[i] = tx + cellW / 2f;
			tabWidth[i] = tw[i];
			// pressing anywhere on an item grabs the underline
			float hv = area("cm.tab." + i, tx, by + 2f, cellW, bh - 4f, () -> {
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
			int col = CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, Math.max(hv, on));
			CoolUi.text(c, tr, TABS[i], tx + pad, cy - 5f - (tab == i ? 0f : hv), col, 1f, false, false);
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
			float f = CoolAnim.clamp01((navDrag - tabCenter[i]) / Math.max(1f, tabCenter[i + 1] - tabCenter[i]));
			uw = tabWidth[i] + (tabWidth[i + 1] - tabWidth[i]) * f;
			ux = navDrag - uw / 2f;
			ulX = ease(ulX, ux, 30f);
			ulW = ease(ulW, uw, 30f);
		} else {
			ulX = ease(ulX, ux, 12f);
			ulW = ease(ulW, uw, 12f);
		}
		float held = fadeTo("cm.navheld", drag == Drag.NAV);
		float uy = by + bh - 6f;
		c.fillGradient(Math.round(ulX), Math.round(uy) - 9, Math.round(ulX + ulW), Math.round(uy),
			CoolUi.a(accent & 0xFFFFFF), CoolUi.a((0x38 << 24) | (accent & 0xFFFFFF)));
		CoolUi.rrect(c, ulX - 4f - held, uy - 2f - held, ulW + 8f + 2f * held, 6f + 2f * held, 3f + held,
			CoolUi.fade(accent, 0.22f + 0.2f * held));
		CoolUi.rrect(c, ulX, uy, ulW, 2f, 1f, accent);

		// ---- right: quick actions
		float ix0 = rx;
		float iy = cy - 9f;
		iconButton(c, "cm.discord", ix0, iy, 18f, this::openDiscord, null, CoolUi::iconChat, CoolUi.TEXT);
		iconButton(c, "cm.bell", ix0 + 21f, iy, 18f, () -> { }, null, CoolUi::iconBell, CoolUi.TEXT);
		CoolUi.disc(c, ix0 + 21f + 13.5f, iy + 4.5f, 2.2f, accent);
		iconButton(c, "cm.mods", ix0 + 42f, iy, 18f, () -> {
			openModButtons();
		}, null, (d, midX, midY, col) -> {
			float s = 4.6f * CoolUi.iconScale;
			for (int gx = -1; gx <= 0; gx++) {
				for (int gy = -1; gy <= 0; gy++) {
					CoolUi.rrect(d, midX + gx * (s + 1.4f) + 0.7f, midY + gy * (s + 1.4f) + 0.7f, s, s, 1.3f, col);
				}
			}
		}, CoolUi.TEXT);
		iconButton(c, "cm.settings", ix0 + 63f, iy, 18f, this::openOptions, this::openCoolSettings, CoolUi::iconGear, CoolUi.TEXT);

		// profile pill
		float pxl = ix0 + iconsW + 8f;
		float pill = area("cm.profile", pxl, cy - 10f, pillW, 20f, this::toggleMenu, null);
		pillRight = pxl + pillW;
		CoolUi.glass(c, pxl, cy - 10f, pillW, 20f, 8f, CoolUi.fade(0x2AFFFFFF, 0.6f + 0.4f * pill), 0x26FFFFFF);
		head(c, skin, pxl + 5f, cy - 7f, 14f);
		CoolUi.text(c, tr, name, pxl + 5f + 14f + 5f, cy - 4.3f, CoolUi.TEXT, 0.95f, false, false);
		// arrow: points down when closed and turns upside down as the menu opens
		double turn = fadeTo("cm.arrow", menuOpen) * Math.PI;
		float ax = pxl + pillW - 9.5f;
		float cos = (float) Math.cos(turn);
		float sin = (float) Math.sin(turn);
		int arrow = CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, menuOpen ? 1f : pill);
		CoolUi.line(c, ax - 2.8f * cos + 1.4f * sin, cy - 2.8f * sin - 1.4f * cos, ax - 1.4f * sin, cy + 1.4f * cos, 1.2f, arrow);
		CoolUi.line(c, ax - 1.4f * sin, cy + 1.4f * cos, ax + 2.8f * cos + 1.4f * sin, cy + 2.8f * sin - 1.4f * cos, 1.2f, arrow);

		// window controls
		float wx = pxl + pillW + 8f;
		iconButton(c, "cm.full", wx, iy, 18f, this::toggleFullscreen, null, (d, midX, midY, col) -> {
			// corners point outwards to go fullscreen, inwards to leave it
			boolean full = this.client.getWindow().isFullscreen();
			float grow = CoolUi.iconScale;
			float corner = (full ? 2f : 5f) * grow;
			float arm = (full ? 3f : -3f) * grow;
			for (int sx = -1; sx <= 1; sx += 2) {
				for (int sy = -1; sy <= 1; sy += 2) {
					float ex = midX + sx * corner;
					float ey = midY + sy * corner;
					roundCorner(d, ex, ey, sx * arm, sy * arm, 2.4f * grow, 1.4f * grow, col);
				}
			}
		}, CoolUi.TEXT);
		iconButton(c, "cm.quit", wx + 21f, iy, 18f, () -> this.client.scheduleStop(), null, CoolUi::iconPower, CoolUi.RED);

		// animated line under the bar
		CoolRender.drawSweep(c, (int) (bx + 14f), (int) (by + bh), (int) (bw - 28f), 1,
			CoolUi.a(CoolUi.fade(accent, 0.35f)), CoolUi.a(CoolUi.fade(0xFFFFFFFF, 0.55f)), 5200L, 120);

		c.getMatrices().popMatrix();
	}

	/** An L shape from (x + armX, y) via a rounded corner to (x, y + armY). */
	private void roundCorner(DrawContext c, float x, float y, float armX, float armY, float radius, float thick, int color) {
		float dx = Math.signum(armX);
		float dy = Math.signum(armY);
		float r = Math.min(radius, Math.abs(armX));
		CoolUi.line(c, x + armX, y, x + dx * r, y, thick, color);
		float lastX = x + dx * r;
		float lastY = y;
		for (int i = 1; i <= 5; i++) {
			double a = Math.PI / 2 * i / 5;
			float nx = x + dx * r * (1f - (float) Math.sin(a));
			float ny = y + dy * r * (1f - (float) Math.cos(a));
			CoolUi.line(c, lastX, lastY, nx, ny, thick, color);
			lastX = nx;
			lastY = ny;
		}
		CoolUi.line(c, x, y + dy * r, x, y + armY, thick, color);
	}

	private void openDiscord() {
		if (!DISCORD_URL.isEmpty()) {
			Util.getOperatingSystem().open(URI.create(DISCORD_URL));
		}
	}

	private void openOptions() {
		this.client.setScreen(new OptionsScreen(this, this.client.options));
	}

	private void openCoolSettings() {
		this.client.setScreen(new CoolSettingsScreen(this));
	}

	private void toggleFullscreen() {
		MinecraftClient mc = this.client;
		mc.getWindow().toggleFullscreen();
		mc.options.getFullscreen().setValue(mc.getWindow().isFullscreen());
	}

	// ================================================================== mod buttons popup
	private void openModButtons() {
		this.modButtons = CoolModButtons.collect(this.client, () -> {
			menuOpen = true;
			menuScroll = 0;
		}, this::say);
		modsOpen = true;
		menuOpen = false;
		modsScroll.reset();
	}

	private void modsPopup(DrawContext c, TextRenderer tr) {
		float open = fadeTo("cm.mods.popup", modsOpen);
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
		CoolUi.alpha = open;
		CoolUi.rrect(c, 0, 0, vw, vh, 0f, 0x88000000);
		CoolUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		centered(c, tr, "Mod buttons", x + w / 2f, y + 12f, CoolUi.TEXT, 1.15f, true);
		float top = y + 32f;
		if (count == 0) {
			centered(c, tr, "No other mod added a button here", x + w / 2f, top + 7f, CoolUi.TEXT_DIM, 0.85f, false);
		}
		modsScroll.update(count * row, view, dt);
		beginList(c, x + 6f, top, w - 18f, view);
		for (int i = 0; i < count; i++) {
			float ry = top + i * row - modsScroll.pos + 1f;
			if (ry + row < top || ry > top + view) {
				continue;
			}
			CoolModButtons.Entry entry = modButtons.get(i);
			float bx = x + 12f;
			float bw = w - 30f;
			float hv = area("cm.mods." + i, bx, ry, bw, 23f, () -> {
				modsOpen = false;
				entry.action().run();
			}, null);
			float g = grow("cm.mods." + i, bx, ry, bw, 23f) * 0.6f;
			CoolUi.rrect(c, bx - g, ry - g, bw + 2 * g, 23f + 2 * g, 8f, CoolUi.fade(0x40FFFFFF, 0.45f + 0.4f * hv));
			CoolUi.rrect(c, bx + 4f, ry + 2.5f, 18f, 18f, 5f, 0x30000000);
			CoolModButtons.icon(c, entry, bx + 5f, ry + 3.5f, 16f);
			CoolUi.text(c, tr, fit(tr, entry.label(), bw - 34f, 0.95f), bx + 28f + 1.5f * hv, ry + 7.2f, CoolUi.TEXT,
				0.95f, false, false);
		}
		endList(c);
		scrollBar(c, modsScroll, x + w - 10f, top, view);
		CoolUi.alpha = 1f;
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

	private void scrollBar(DrawContext c, CoolScroll scroll, float x, float y, float h) {
		scroll.bar(c, x, y, h, drag == Drag.BAR && barDrag == scroll);
		if (scroll.max > 0f) {
			area("cm.bar." + (int) x, x - 4f, y, 11f, h, () -> {
				drag = Drag.BAR;
				barDrag = scroll;
				barGrab = scroll.grab(my);
				scroll.drag(my, barGrab);
			}, null);
		}
	}

	/** The panel right of the music card; returns {x, y, w, h}. */
	private float[] panel(DrawContext c, TextRenderer tr, String title) {
		float[] r = {178f, 46f, vw - 188f, vh - 56f};
		CoolUi.alpha = CoolAnim.openProgress(0f, 260f);
		CoolUi.glass(c, r[0], r[1], r[2], r[3], 10f);
		CoolUi.text(c, tr, title, r[0] + 12f, r[1] + 12f, CoolUi.TEXT, 1.15f, true, false);
		return r;
	}

	/** A segmented control with a pill that glides to the chosen item. */
	private void choice(DrawContext c, TextRenderer tr, String id, String[] labels, int active, float x, float y,
			float cell, java.util.function.IntConsumer pick) {
		float w = cell * labels.length + 4f;
		CoolUi.rrect(c, x, y, w, 20f, 10f, CoolUi.FIELD);
		CoolUi.rrectBorder(c, x, y, w, 20f, 10f, 1f, 0x1CFFFFFF);
		float pos = ease(pills.getOrDefault(id, (float) active), active, 14f);
		pills.put(id, pos);
		// the pill stretches a little while it is under way
		float stretch = Math.min(7f, Math.abs(active - pos) * 14f);
		float px = x + 2f + pos * cell - stretch / 2f;
		int accent = CoolUi.accent();
		CoolUi.rrect(c, px - 1f, y + 1f, cell + stretch + 2f, 18f, 9f, CoolUi.fade(accent, 0.22f));
		CoolUi.rrect(c, px, y + 2f, cell + stretch, 16f, 8f, CoolUi.fade(accent, 0.8f));
		CoolUi.rrect(c, px + 7f, y + 2.5f, cell + stretch - 14f, 1f / CoolUi.px, 0f, 0x40FFFFFF);
		for (int i = 0; i < labels.length; i++) {
			final int index = i;
			float cx = x + 2f + i * cell;
			float hv = area(id + i, cx, y + 2f, cell, 16f, () -> pick.accept(index), null);
			float on = CoolAnim.clamp01(1f - Math.abs(pos - i));
			if (on < 0.5f) {
				CoolUi.rrect(c, cx, y + 2f, cell, 16f, 8f, CoolUi.fade(0x20FFFFFF, hv));
			}
			centered(c, tr, labels[i], cx + cell / 2f, y + 6f - (1f - on) * hv * 0.8f,
				CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, Math.max(on, hv)), 0.85f, false);
		}
	}

	// ================================================================== mods tab
	private void modsPanel(DrawContext c, TextRenderer tr) {
		float[] r = panel(c, tr, "Mods");
		choice(c, tr, "cm.mods.tab", new String[] {"Client mods", "Installed"}, installedMods ? 1 : 0, r[0] + 10f,
			r[1] + 28f, 70f, i -> {
				if (installedMods != (i == 1)) {
					installedMods = i == 1;
					modsShownAt = System.currentTimeMillis();
					listScroll.reset();
				}
			});
		if (installedMods) {
			installedPanel(c, tr, r);
		} else {
			clientPanel(c, tr, r);
		}
		CoolUi.alpha = 1f;
	}

	/** 0..1 slide-in of the n-th row after switching tabs. */
	private float entrance(int n) {
		if (!CoolAnim.enabled()) {
			return 1f;
		}
		float t = CoolAnim.clamp01((System.currentTimeMillis() - modsShownAt - Math.min(n, 10) * 30L) / 220f);
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	private void toggle(DrawContext c, String id, float x, float y, boolean on) {
		float k = CoolAnim.approach(id.intern(), on ? 1f : 0f, 16f);
		CoolUi.rrect(c, x, y, 22f, 11f, 5.5f, CoolRender.lerp(0xFF3A4052, CoolUi.accent(), k));
		CoolUi.disc(c, x + 5.5f + 11f * k, y + 5.5f, 4f, 0xFFFFFFFF);
	}

	private void clientPanel(DrawContext c, TextRenderer tr, float[] r) {
		CoolConfig cfg = CoolConfig.get();
		float top = r[1] + 54f;
		float listW = Math.max(130f, r[2] * 0.42f);
		float in = entrance(0);
		float x = r[0] + 10f - (1f - in) * 12f;
		float hv = area("cm.client.layers", x, top, listW - 16f, 38f, () -> { }, null);
		CoolUi.rrect(c, x, top, listW - 16f, 38f, 9f, CoolUi.fade(0x40FFFFFF, 0.45f + 0.35f * hv));
		CoolUi.rrectBorder(c, x, top, listW - 16f, 38f, 9f, 1f, CoolUi.fade(CoolUi.accent(), 0.8f));
		CoolUi.text(c, tr, fit(tr, "3D Skin Layers", listW - 56f, 1f), x + 9f, top + 9f, CoolUi.TEXT, 1f, true, false);
		CoolUi.text(c, tr, cfg.skinLayers ? "On" : "Off", x + 9f, top + 23f, CoolUi.TEXT_DIM, 0.8f, false, false);
		float tx = x + listW - 46f;
		area("cm.client.layers.on", tx - 4f, top + 8f, 30f, 22f, () -> {
			cfg.skinLayers = !cfg.skinLayers;
			CoolConfig.save();
		}, null);
		toggle(c, "cm.client.layers.knob", tx, top + 13.5f, cfg.skinLayers);

		// settings of the selected mod
		float sx = r[0] + listW + 2f;
		float sw = r[2] - listW - 10f;
		CoolUi.rrect(c, sx, r[1] + 8f, sw, r[3] - 16f, 10f, CoolUi.FIELD);
		CoolUi.text(c, tr, "Settings", sx + 10f, r[1] + 17f, CoolUi.TEXT, 1f, true, false);
		float view = r[3] - 48f;
		float y0 = r[1] + 34f;
		listScroll.update(6 * 20f, view, dt);
		beginList(c, sx + 2f, y0, sw - 4f, view);
		float y = y0 - listScroll.pos;
		y = settingSlider(c, tr, "cm.layers.depth", "Thickness", Math.round(cfg.layersDepth * 100) + "%", sx, y, sw,
			cfg.layersDepth - 1f, v -> cfg.layersDepth = 1f + Math.round(v * 10f) / 10f);
		y = settingSlider(c, tr, "cm.layers.range", "Distance", cfg.layersDistance + " blocks", sx, y, sw,
			(cfg.layersDistance - 8) / 56f, v -> cfg.layersDistance = 8 + Math.round(v * 56f));
		y = settingSwitch(c, tr, "cm.layers.hat", "Hat", sx, y, sw, cfg.layersHat, () -> cfg.layersHat = !cfg.layersHat);
		y = settingSwitch(c, tr, "cm.layers.jacket", "Jacket", sx, y, sw, cfg.layersJacket,
			() -> cfg.layersJacket = !cfg.layersJacket);
		y = settingSwitch(c, tr, "cm.layers.sleeves", "Sleeves", sx, y, sw, cfg.layersSleeves,
			() -> cfg.layersSleeves = !cfg.layersSleeves);
		settingSwitch(c, tr, "cm.layers.pants", "Pants", sx, y, sw, cfg.layersPants,
			() -> cfg.layersPants = !cfg.layersPants);
		endList(c);
		scrollBar(c, listScroll, sx + sw - 5f, y0, view);
	}

	private float settingSlider(DrawContext c, TextRenderer tr, String id, String label, String value, float x, float y,
			float w, float frac, java.util.function.Consumer<Float> set) {
		CoolUi.text(c, tr, label, x + 10f, y + 6f, CoolUi.TEXT, 0.85f, false, false);
		float bx = x + 66f;
		float bw = Math.max(20f, w - 122f);
		CoolUi.text(c, tr, value, bx + bw + 8f, y + 6f, CoolUi.TEXT_DIM, 0.75f, false, false);
		slider(c, id, bx, y + 10f, bw, CoolAnim.clamp01(frac), drag == Drag.SETTING, () -> {
			drag = Drag.SETTING;
			setting = set;
			settingX = bx;
			settingW = bw;
			set.accept(CoolAnim.clamp01((mx - bx) / bw));
		});
		return y + 20f;
	}

	private float settingSwitch(DrawContext c, TextRenderer tr, String id, String label, float x, float y, float w,
			boolean on, Runnable flip) {
		float hv = area(id, x + 5f, y + 1f, w - 14f, 18f, () -> {
			flip.run();
			CoolConfig.save();
		}, null);
		CoolUi.rrect(c, x + 5f, y + 1f, w - 14f, 18f, 6f, CoolUi.fade(0x20FFFFFF, hv));
		CoolUi.text(c, tr, label, x + 10f, y + 6f, CoolUi.TEXT, 0.85f, false, false);
		toggle(c, id + ".knob", x + w - 36f, y + 4.5f, on);
		return y + 20f;
	}

	private void modIcon(DrawContext c, TextRenderer tr, CoolMods.Info mod, float x, float y, float size) {
		CoolMods.Icon icon = CoolMods.icon(mod.id());
		if (icon != null) {
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(x, y);
			c.getMatrices().scale(size / icon.width(), size / icon.height());
			c.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, icon.id(), 0, 0, 0f, 0f, icon.width(),
				icon.height(), icon.width(), icon.height(), CoolUi.a(0xFFFFFFFF));
			c.getMatrices().popMatrix();
			return;
		}
		CoolUi.rrect(c, x, y, size, size, 5f, CoolUi.fade(CoolUi.accent(), 0.45f));
		centered(c, tr, mod.name().isEmpty() ? "?" : mod.name().substring(0, 1), x + size / 2f, y + size / 2f - 4.5f,
			CoolUi.TEXT, 1f, true);
	}

	private void installedPanel(DrawContext c, TextRenderer tr, float[] r) {
		List<CoolMods.Info> mods = CoolMods.list().stream().filter(m -> showLibraries || !m.library()).toList();
		float listW = Math.max(150f, r[2] * 0.54f);
		float top = r[1] + 54f;
		float view = r[1] + r[3] - 6f - top;
		float bx = r[0] + 162f;
		float bv = area("cm.mods.libs", bx, r[1] + 30f, 72f, 16f, () -> {
			showLibraries = !showLibraries;
			listScroll.reset();
		}, null);
		CoolUi.rrect(c, bx, r[1] + 30f, 72f, 16f, 8f,
			showLibraries ? CoolUi.fade(CoolUi.accent(), 0.5f) : CoolUi.fade(0x30FFFFFF, 0.5f + 0.5f * bv));
		centered(c, tr, "Libraries", bx + 36f, r[1] + 34f, CoolUi.TEXT, 0.75f, false);

		CoolMods.Info picked = mods.stream().filter(m -> m.id().equals(selectedMod)).findFirst()
			.orElse(mods.isEmpty() ? null : mods.get(0));
		listScroll.update(mods.size() * 29f, view, dt);
		beginList(c, r[0] + 6f, top, listW - 12f, view);
		for (int i = 0; i < mods.size(); i++) {
			CoolMods.Info mod = mods.get(i);
			float y = top + i * 29f - listScroll.pos;
			if (y + 29f < top || y > top + view) {
				continue;
			}
			float in = entrance(i);
			float x = r[0] + 10f - (1f - in) * 14f;
			float w = listW - 24f;
			float hv = area("cm.mod." + mod.id(), x, y + 1f, w, 26f, () -> selectedMod = mod.id(), null);
			boolean on = mod == picked;
			CoolUi.rrect(c, x, y + 1f, w, 26f, 8f,
				on ? CoolUi.fade(CoolUi.accent(), 0.35f * in) : CoolUi.fade(0x40FFFFFF, (0.35f + 0.4f * hv) * in));
			modIcon(c, tr, mod, x + 4f, y + 4f, 20f);
			float nudge = 2f * hv;
			CoolUi.text(c, tr, fit(tr, mod.name(), w - 36f, 0.9f), x + 30f + nudge, y + 5f, CoolUi.TEXT, 0.9f, false, false);
			CoolUi.text(c, tr, fit(tr, mod.version(), w - 36f, 0.7f), x + 30f + nudge, y + 17f, CoolUi.TEXT_DIM, 0.7f,
				false, false);
		}
		endList(c);
		scrollBar(c, listScroll, r[0] + listW - 9f, top, view);

		float dx = r[0] + listW + 2f;
		float dw = r[2] - listW - 10f;
		CoolUi.rrect(c, dx, r[1] + 8f, dw, r[3] - 16f, 10f, CoolUi.FIELD);
		if (picked == null) {
			centered(c, tr, "No mods to show", dx + dw / 2f, r[1] + r[3] / 2f, CoolUi.TEXT_DIM, 0.85f, false);
			return;
		}
		modIcon(c, tr, picked, dx + 10f, r[1] + 18f, 30f);
		CoolUi.text(c, tr, fit(tr, picked.name(), dw - 54f, 1f), dx + 46f, r[1] + 22f, CoolUi.TEXT, 1f, true, false);
		CoolUi.text(c, tr, fit(tr, picked.authors(), dw - 54f, 0.75f), dx + 46f, r[1] + 36f, CoolUi.TEXT_DIM, 0.75f,
			false, false);
		float ty = r[1] + 56f;
		float max = r[1] + r[3] - 36f;
		StringBuilder line = new StringBuilder();
		for (String word : picked.description().split("\\s+")) {
			if (line.length() > 0 && CoolUi.width(tr, line + " " + word, 0.8f, false) > dw - 20f) {
				if (ty > max) {
					break;
				}
				CoolUi.text(c, tr, line.toString(), dx + 10f, ty, CoolUi.TEXT_DIM, 0.8f, false, false);
				ty += 11f;
				line.setLength(0);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		if (ty <= max) {
			CoolUi.text(c, tr, fit(tr, line.toString(), dw - 20f, 0.8f), dx + 10f, ty, CoolUi.TEXT_DIM, 0.8f, false, false);
		}
		popupButton(c, tr, "cm.mods.config", "Settings", dx + 10f, r[1] + r[3] - 32f, dw - 20f, true, () -> {
			if (picked.id().equals("coolmenu")) {
				openCoolSettings();
				return;
			}
			Screen screen = CoolMods.config(picked.id(), this);
			if (screen != null) {
				this.client.setScreen(screen);
			} else {
				say("No settings screen (most mods need Mod Menu for this)");
			}
		});
	}

	private float[] columnsArea;

	private void click(float pitch) {
		this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, pitch));
	}

	private void setColumns(int cols) {
		CoolConfig cfg = CoolConfig.get();
		int next = Math.max(3, Math.min(6, cols));
		if (next == cfg.shotColumns) {
			return;
		}
		cfg.shotColumns = next;
		CoolConfig.save();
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
		int accent = CoolUi.accent();
		CoolUi.rrect(c, x, y, cell * 4 + 4f, h, 8f, CoolUi.FIELD);
		CoolUi.rrectBorder(c, x, y, cell * 4 + 4f, h, 8f, 1f, 0x1CFFFFFF);
		float index = cols - 3;
		float pos = CoolAnim.spring("shots.pill", index);
		float stretch = Math.min(8f, Math.abs(index - pos) * 9f);
		float px = x + 2f + pos * cell - stretch / 2f;
		CoolUi.rrect(c, px - 1f, y + 1f, cell + stretch + 2f, h - 2f, 7f, CoolUi.fade(accent, 0.22f));
		CoolUi.rrect(c, px, y + 2f, cell + stretch, h - 4f, 6f, CoolUi.fade(accent, 0.75f));
		float ripple = (System.currentTimeMillis() - shotColumnsAt) / 420f;
		if (ripple < 1f && CoolAnim.enabled()) {
			float grow = CoolAnim.easeOut(ripple) * 6f;
			CoolUi.rrectBorder(c, x + 2f + index * cell - grow, y + 2f - grow, cell + 2 * grow, h - 4f + 2 * grow,
				6f + grow, 1.5f, CoolUi.fade(accent, 1f - ripple));
		}
		for (int i = 0; i < 4; i++) {
			final int count = i + 3;
			float cx = x + 2f + i * cell;
			float hv = area("cm.shots.cols" + i, cx, y + 2f, cell, h - 4f, () -> {
				ownSound = true;
				setColumns(count);
			}, null);
			float squeeze = over(cx, y + 2f, cell, h - 4f) && mouseDown ? 0.8f : 0f;
			boolean active = count == cols;
			int col = active ? CoolUi.TEXT : CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, hv);
			centered(c, tr, Integer.toString(count), cx + cell / 2f, y + 3.5f + squeeze - 0.8f * hv, col, 0.9f, true);
			float bar = 16f;
			float dot = (bar - (count - 1)) / count;
			for (int d = 0; d < count; d++) {
				CoolUi.rrect(c, cx + (cell - bar) / 2f + d * (dot + 1f), y + 15f + squeeze, dot, 2.5f, 0.8f,
					CoolUi.fade(col, active ? 0.95f : 0.45f + 0.4f * hv));
			}
		}
	}

	private void shotsPanel(DrawContext c, TextRenderer tr) {
		float[] r = panel(c, tr, "Screenshots (" + shots.size() + ")");
		CoolConfig cfg = CoolConfig.get();
		int cols = Math.max(3, Math.min(6, cfg.shotColumns));
		folderButton(c, "cm.shots.folder", r[0] + r[2] - 28f, r[1] + 7f, CoolShots.folder());
		columnsControl(c, tr, r[0] + r[2] - 34f - 108f, r[1] + 6f, cols);
		float top = r[1] + 34f;
		float view = r[3] - 40f;
		if (shots.isEmpty()) {
			centered(c, tr, "Press F2 in a world to take your first screenshot", r[0] + r[2] / 2f, r[1] + r[3] / 2f,
				CoolUi.TEXT_DIM, 0.9f, false);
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
				float hv = area("cm.shot." + i, x, y, w, h,
					() -> this.client.setScreen(new CoolViewerScreen(this, file)), null);
				CoolShots.draw(c, file, x, y, w, h, cellW, cellH, 6f);
				if (hv > 0.02f) {
					CoolUi.rrect(c, x, y, w, h, 6f, CoolUi.fade(0x66000000, hv));
					centered(c, tr, "View", x + w / 2f, y + h / 2f - 4.5f, CoolUi.fade(CoolUi.TEXT, hv), 1f, true);
				}
				CoolUi.rrectBorder(c, x, y, w, h, 6f, Math.max(1f, CoolUi.px * 0.8f),
					CoolUi.fade(0xFFFFFFFF, 0.12f + 0.75f * hv));
			}
			endList(c);
			scrollBar(c, listScroll, r[0] + r[2] - 9f, top, view);
		}
		CoolUi.alpha = 1f;
	}

	private void loadLooks() {
		this.looksSignature = CoolWardrobe.signature(ownWardrobe);
		this.looks = ownWardrobe ? CoolWardrobe.own() : CoolWardrobe.launcher();
	}

	/** Reloads the list when a file changed, and finishes an Essential import that was waiting. */
	private void refreshWardrobe() {
		long now = System.currentTimeMillis();
		if (now - looksChecked > 1000L) {
			looksChecked = now;
			if (!CoolWardrobe.signature(ownWardrobe).equals(looksSignature)) {
				loadLooks();
			}
		}
		if (essentialPending && !importing && now - essentialChecked > 1500L) {
			essentialChecked = now;
			if (CoolWardrobe.essentialCount() > 0) {
				importEssential();
			}
		}
	}

	private void importEssential() {
		if (importing) {
			return;
		}
		if (CoolWardrobe.essentialCount() == 0) {
			essentialPending = true;
			say("Essential has not loaded your skins yet");
			return;
		}
		essentialPending = false;
		importing = true;
		say("Importing from Essential...");
		CoolWardrobe.importEssential(message -> {
			importing = false;
			say(message);
			listScroll.reset();
			loadLooks();
		});
	}

	private void wardrobePanel(DrawContext c, TextRenderer tr) {
		refreshWardrobe();
		float[] r = panel(c, tr, "Wardrobe");
		float previewW = Math.max(130f, Math.min(230f, r[2] * 0.42f));
		float listW = r[2] - previewW - 8f;
		choice(c, tr, "cm.ward.tab", new String[] {"Launcher", "CoolMenu"}, ownWardrobe ? 1 : 0, r[0] + 10f, r[1] + 28f,
			48f, i -> {
				ownWardrobe = i == 1;
				listScroll.reset();
				loadLooks();
			});
		float bx = r[0] + listW - 20f;
		refreshButton(c, bx, r[1] + 28f);
		if (ownWardrobe) {
			folderButton(c, "cm.ward.folder", bx - 23f, r[1] + 28f, CoolWardrobe.folder());
		}
		float top = r[1] + 54f;
		if (ownWardrobe && CoolEssential.present()) {
			float iw = listW - 16f;
			if (essentialPending) {
				CoolUi.rrect(c, r[0] + 8f, top, iw, 46f, 8f, CoolUi.fade(CoolUi.YELLOW, 0.14f));
				CoolUi.rrectBorder(c, r[0] + 8f, top, iw, 46f, 8f, 1f, CoolUi.fade(CoolUi.YELLOW, 0.6f));
				centered(c, tr, fit(tr, "Open Essential once, then come back", iw - 10f, 0.85f), r[0] + 8f + iw / 2f,
					top + 7f, CoolUi.TEXT, 0.85f, false);
				float half = (iw - 18f) / 2f;
				popupButton(c, tr, "cm.ward.essential", "Open Essential", r[0] + 14f, top + 20f, half, true, () -> {
					resumeWardrobe = true;
					CoolEssential.openWardrobe(this::say);
				});
				popupButton(c, tr, "cm.ward.retry", "Refresh now", r[0] + 20f + half, top + 20f, half, false, () -> {
					loadLooks();
					importEssential();
				});
				top += 52f;
			} else {
				popupButton(c, tr, "cm.ward.import", importing ? "Importing..." : "Import from Essential", r[0] + 8f, top,
					iw, true, this::importEssential);
				top += 26f;
			}
		}
		float view = r[1] + r[3] - 6f - top;
		if (looks.isEmpty()) {
			float cx = r[0] + listW / 2f;
			String first = ownWardrobe ? "No skins here yet"
				: CoolWardrobe.launcherFound() ? "No saved skins in the launcher" : "Launcher skin file not found";
			String second = ownWardrobe ? "Import them or add PNG files to the folder"
				: "Save a skin in the launcher, it shows up here";
			centered(c, tr, fit(tr, first, listW - 16f, 0.95f), cx, top + view / 2f - 12f, CoolUi.TEXT, 0.95f, false);
			centered(c, tr, fit(tr, second, listW - 16f, 0.8f), cx, top + view / 2f + 2f, CoolUi.TEXT_DIM, 0.8f, false);
		} else {
			int cols = Math.max(1, (int) ((listW - 18f) / 60f));
			float cellW = (listW - 22f - (cols - 1) * 5f) / cols;
			float cellH = 98f;
			int rows = (looks.size() + cols - 1) / cols;
			listScroll.update(rows * (cellH + 5f), view, dt);
			Identifier wornNow = CoolWardrobe.worn(username);
			beginList(c, r[0] + 6f, top, listW - 14f, view);
			for (int i = 0; i < looks.size(); i++) {
				float x = r[0] + 8f + (i % cols) * (cellW + 5f);
				float y = top + 1f + (i / cols) * (cellH + 5f) - listScroll.pos;
				if (y + cellH < top || y > top + view) {
					continue;
				}
				CoolWardrobe.Look look = looks.get(i);
				float hv = area("cm.look." + i, x, y, cellW, cellH, () -> CoolWardrobe.wear(look, this::say), null);
				CoolUi.rrect(c, x, y, cellW, cellH, 8f, CoolUi.fade(0x30FFFFFF, 0.4f + 0.6f * hv));
				Identifier skinId = CoolWardrobe.texture(look);
				if (skinId != null) {
					cardModel.layers = false;
					cardModel.model(c, skinId, look.slim(), x + cellW / 2f, y + cellH - 19f - 2f * hv, 2.15f + 0.1f * hv,
						0.45f + 0.25f * hv, 0.2f);
					if (skinId.equals(wornNow)) {
						CoolUi.rrectBorder(c, x, y, cellW, cellH, 8f, 1.5f, CoolUi.accent());
					}
				}
				centered(c, tr, fit(tr, look.name(), cellW - 6f, 0.75f), x + cellW / 2f, y + cellH - 11f,
					CoolUi.TEXT, 0.75f, false);
			}
			endList(c);
			scrollBar(c, listScroll, r[0] + listW - 5f, top, view);
		}
		preview(c, tr, r[0] + listW + 2f, r[1] + 8f, previewW - 2f, r[3] - 16f);
		CoolUi.alpha = 1f;
	}

	private void refreshButton(DrawContext c, float x, float y) {
		CoolUi.rrect(c, x, y, 20f, 20f, 6f, CoolUi.FIELD);
		iconButton(c, "cm.ward.refresh", x, y, 20f, () -> {
			loadLooks();
			say("List refreshed");
		}, null, (d, cx, cy, col) -> {
			// three quarters of a circle with an arrow head
			float lx = cx + 4.5f;
			float ly = cy;
			for (int i = 1; i <= 14; i++) {
				double a = i * Math.PI * 1.6 / 14;
				float nx = cx + 4.5f * (float) Math.cos(a);
				float ny = cy + 4.5f * (float) Math.sin(a);
				CoolUi.line(d, lx, ly, nx, ny, 1.3f, col);
				lx = nx;
				ly = ny;
			}
			CoolUi.line(d, lx, ly, lx - 3.2f, ly - 0.6f, 1.3f, col);
			CoolUi.line(d, lx, ly, lx + 0.2f, ly + 3.2f, 1.3f, col);
		}, CoolUi.TEXT);
	}

	/** Your current skin, large. Drag to turn it; the switch keeps it turning. */
	private void preview(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		CoolUi.rrect(c, x, y, w, h, 10f, CoolUi.FIELD);
		centered(c, tr, "Current skin", x + w / 2f, y + 8f, CoolUi.TEXT_DIM, 0.85f, false);
		CoolConfig cfg = CoolConfig.get();
		if (cfg.previewSpin && drag != Drag.PREVIEW) {
			previewYaw = (previewYaw + dt * 0.9f) % ((float) Math.PI * 2f);
		}
		float stageH = h - 64f;
		area("cm.ward.turn", x + 2f, y + 18f, w - 4f, stageH, () -> {
			drag = Drag.PREVIEW;
			ownSound = true;
		}, null);
		float unit = Math.max(1.5f, Math.min((stageH - 12f) / 36f, (w - 12f) / 19f));
		float feet = y + 18f + stageH / 2f + 16f * unit;
		CoolUi.ellipse(c, x + w / 2f, feet + unit, 9f * unit, 2.6f * unit, 0x55000000);
		try {
			Identifier picked = CoolWardrobe.worn(username);
			Identifier id = picked;
			boolean slim = CoolWardrobe.wornSlim();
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
		// 3D layers and auto rotate switches
		settingSwitch(c, tr, "cm.ward.layers", "3D layers", x + 1f, y + h - 42f, w + 3f, cfg.skinLayers,
			() -> cfg.skinLayers = !cfg.skinLayers);
		float sy = y + h - 22f;
		float hv = area("cm.ward.spin", x + 6f, sy, w - 12f, 16f, () -> {
			cfg.previewSpin = !cfg.previewSpin;
			CoolConfig.save();
		}, null);
		float on = CoolAnim.approach("cm.ward.spin.knob", cfg.previewSpin ? 1f : 0f, 16f);
		CoolUi.rrect(c, x + 6f, sy, w - 12f, 16f, 6f, CoolUi.fade(0x26FFFFFF, 0.3f + 0.7f * hv));
		CoolUi.text(c, tr, "Auto rotate", x + 12f, sy + 4.2f, CoolUi.TEXT, 0.85f, false, false);
		float tx = x + w - 34f;
		CoolUi.rrect(c, tx, sy + 2.5f, 22f, 11f, 5.5f, CoolRender.lerp(0xFF3A4052, CoolUi.accent(), on));
		CoolUi.disc(c, tx + 5.5f + 11f * on, sy + 8f, 4f, 0xFFFFFFFF);
	}

	private void newsPanel(DrawContext c, TextRenderer tr) {
		float[] r = panel(c, tr, "News");
		float top = r[1] + 32f;
		float view = r[3] - 38f;
		float content = 0f;
		for (CoolNews.Item item : CoolNews.ITEMS) {
			content += 30f + item.lines().size() * 12f;
		}
		listScroll.update(content, view, dt);
		beginList(c, r[0] + 8f, top, r[2] - 20f, view);
		float y = top - listScroll.pos;
		for (CoolNews.Item item : CoolNews.ITEMS) {
			float h = 24f + item.lines().size() * 12f;
			float x = r[0] + 10f;
			float w = r[2] - 26f;
			CoolUi.rrect(c, x, y, w, h, 8f, CoolUi.FIELD);
			CoolUi.text(c, tr, item.title(), x + 9f, y + 7f, CoolUi.TEXT, 1f, true, false);
			float vw2 = CoolUi.width(tr, item.version(), 0.75f, false);
			CoolUi.text(c, tr, item.version(), x + w - 9f - vw2, y + 8f,
				CoolRender.lerp(CoolUi.accent(), 0xFFFFFFFF, 0.4f), 0.75f, false, false);
			float ly = y + 21f;
			for (String line : item.lines()) {
				CoolUi.text(c, tr, fit(tr, line, w - 18f, 0.85f), x + 9f, ly, CoolUi.TEXT_DIM, 0.85f, false, false);
				ly += 12f;
			}
			y += h + 6f;
		}
		endList(c);
		scrollBar(c, listScroll, r[0] + r[2] - 9f, top, view);
		CoolUi.alpha = 1f;
	}

	// ================================================================== bottom-left stack
	private void leftStack(DrawContext c, TextRenderer tr) {
		float p = CoolAnim.openProgress(90f, 380f);
		CoolUi.alpha = p;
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
		CoolMedia.Now now = media();
		if (now != null) {
			CoolMedia.seek(fraction * now.length());
		} else {
			CoolMusic.seek(fraction);
		}
	}

	/** The media playing on the PC, or null when the card controls CoolMenu's own music. */
	private CoolMedia.Now media() {
		return CoolConfig.get().menuMusicOnly ? null : CoolMedia.current();
	}

	private void setVolume(float v) {
		if (media() != null) {
			CoolMedia.volume(CoolAnim.clamp01(v));
		} else {
			CoolMusic.setVolume(v);
		}
	}

	private void releaseVolume() {
		if (media() == null) {
			CoolConfig.save();
		}
	}

	private void musicCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		int accent = CoolUi.accent();
		CoolUi.glass(c, x, y, w, h, 10f);
		CoolMedia.Now now = media();
		boolean pc = now != null;

		// thumbnail: opens your music folder
		float tx = x + 8f;
		float ty = y + 7f;
		hint("cm.music.folder", tx, ty, 26f, 26f);
		float th0 = area("cm.music.folder", tx, ty, 26f, 26f, () -> {
			if (media() != null) {
				CoolMedia.focus();
			} else {
				Util.getOperatingSystem().open(CoolMusic.folder());
			}
		}, null);
		float g = grow("cm.music.folder", tx, ty, 26f, 26f);
		CoolUi.rrect(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, CoolRender.lerp(accent, 0xFF000000, 0.55f));
		CoolUi.iconScale = 1f + 0.18f * th0;
		if (!pc || !CoolCover.draw(c, now.art(), tx - g, ty - g, 26f + 2 * g, 26f, 6f)) {
			CoolUi.iconNote(c, tx + 13f, ty + 13f, CoolUi.fade(0xFFFFFFFF, 0.85f));
		}
		CoolUi.iconScale = 1f;
		CoolUi.rrectBorder(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, 1f, 0x30FFFFFF);

		// small button in the corner of the cover: full screen player
		float shown = fadeTo("cm.cover.expand", over(tx - 2f, ty - 2f, 30f, 30f));
		if (shown > 0.02f) {
			float ex = tx + 15f;
			float ey = ty + 15f;
			hint("cm.cover.full", ex, ey, 13f, 13f);
			float eh = area("cm.cover.full", ex, ey, 13f, 13f,
				() -> this.client.setScreen(new CoolMediaScreen(this)), null);
			float before = CoolUi.alpha;
			CoolUi.alpha = before * shown;
			CoolUi.rrect(c, ex - eh, ey - eh, 13f + 2 * eh, 13f + 2 * eh, 4f,
				CoolRender.lerp(0xE0151821, 0xFF000000 | accent, eh));
			for (int s = -1; s <= 1; s += 2) {
				roundCorner(c, ex + 6.5f + s * 3.2f, ey + 6.5f - s * 3.2f, -s * 2.8f, s * 2.8f, 0.6f, 1.1f, CoolUi.TEXT);
			}
			CoolUi.alpha = before;
		}

		float textX = x + 40f;
		float maxW = x + w - 8f - textX;
		String title = pc ? now.title() : CoolMusic.title();
		String artist = pc ? (now.artist().isEmpty() ? now.app() : now.artist()) : CoolMusic.artist();
		CoolUi.text(c, tr, fit(tr, title, maxW, 1f), textX, y + 8f, CoolUi.TEXT, 1f, true, false);
		CoolUi.text(c, tr, fit(tr, artist, maxW, 0.8f), textX, y + 19f, CoolUi.TEXT_DIM, 0.8f, false, false);

		// where the sound comes from; click to switch when the PC is playing something
		boolean other = CoolMedia.current() != null;
		String source = pc ? "PC: " + now.app() : (other ? "Menu music - show PC" : "Menu music");
		float sh = 0f;
		if (other) {
			sh = area("cm.music.source", textX, y + 27f, maxW, 9f, () -> {
				CoolConfig cfg = CoolConfig.get();
				cfg.menuMusicOnly = !cfg.menuMusicOnly;
				CoolConfig.save();
			}, null);
		}
		CoolUi.text(c, tr, fit(tr, source, maxW, 0.7f), textX, y + 28f,
			CoolRender.lerp(CoolRender.lerp(accent, 0xFFFFFFFF, 0.3f), CoolUi.TEXT, sh), 0.7f, false, false);

		// previous / play / next
		float bcx = x + w / 2f;
		float bcy = y + 47f;
		iconButton(c, "cm.music.prev", bcx - 33f, bcy - 8f, 16f, () -> {
			if (media() != null) {
				CoolMedia.previous();
			} else {
				CoolMusic.skip(-1);
			}
		}, null, (d, cx, cy, col) -> CoolUi.iconSkip(d, cx, cy, true, col), CoolUi.TEXT);
		iconButton(c, "cm.music.next", bcx + 17f, bcy - 8f, 16f, () -> {
			if (media() != null) {
				CoolMedia.next();
			} else {
				CoolMusic.skip(1);
			}
		}, null, (d, cx, cy, col) -> CoolUi.iconSkip(d, cx, cy, false, col), CoolUi.TEXT);
		hint("cm.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		float hv = area("cm.music.play", bcx - 9f, bcy - 9f, 18f, 18f, () -> {
			if (media() != null) {
				CoolMedia.toggle();
			} else {
				CoolMusic.toggle();
			}
		}, null);
		float pg = grow("cm.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		CoolUi.disc(c, bcx, bcy, 8.5f + 0.8f * pg, CoolRender.lerp(0xFFE6E9F2, 0xFFFFFFFF, hv));
		int dark = 0xFF14161C;
		if (pc ? now.playing() : CoolMusic.playing()) {
			CoolUi.iconPause(c, bcx, bcy, dark);
		} else {
			CoolUi.iconPlay(c, bcx, bcy, dark);
		}

		// scrubber
		float ts = 0.75f;
		float ry = y + 60f;
		float length = pc ? now.length() : CoolMusic.length();
		float position = pc ? now.position() : CoolMusic.position();
		float frac = drag == Drag.SCRUB ? scrub : (length > 0f ? CoolAnim.clamp01(position / length) : 0f);
		String cur = time(frac * length);
		String tot = time(length);
		float slotW = CoolUi.width(tr, "00:00", ts, false);
		CoolUi.text(c, tr, cur, x + 8f, ry, CoolUi.TEXT_DIM, ts, false, false);
		CoolUi.text(c, tr, tot, x + w - 8f - CoolUi.width(tr, tot, ts, false), ry, CoolUi.TEXT_DIM, ts, false, false);
		barX = x + 8f + slotW + 4f;
		barW = x + w - 8f - slotW - 4f - barX;
		slider(c, "cm.music.bar", barX, ry + 3.5f, barW, frac, drag == Drag.SCRUB, () -> {
			drag = Drag.SCRUB;
			scrub = CoolAnim.clamp01((mx - barX) / barW);
		});

		// volume: speaker mutes, the bar sets the level
		float vy = y + 80f;
		float level = pc ? Math.max(0f, now.volume()) : (CoolMusic.muted() ? 0f : CoolMusic.volumeLevel());
		iconButton(c, "cm.mute", x + 8f, vy - 7f, 14f, () -> {
			CoolMedia.Now m = media();
			if (m == null) {
				CoolMusic.toggleMute();
			} else if (m.volume() > 0.001f) {
				unmuted = m.volume();
				CoolMedia.volume(0f);
			} else {
				CoolMedia.volume(unmuted);
			}
		}, null, (d, cx, cy, col) -> CoolUi.iconSpeaker(d, cx, cy, level <= 0.001f, col), CoolUi.TEXT);
		volX = x + 32f;
		volW = w - 32f - 34f;
		slider(c, "cm.music.vol", volX, vy, volW, level, drag == Drag.VOLUME, () -> {
			drag = Drag.VOLUME;
			setVolume((mx - volX) / volW);
		});
		String pct = Math.round(level * 100f) + "%";
		CoolUi.text(c, tr, pct, x + w - 8f - CoolUi.width(tr, pct, ts, false), vy - 3.4f, CoolUi.TEXT_DIM, ts, false, false);
	}

	private void slider(DrawContext c, String id, float x, float mid, float w, float frac, boolean held, Runnable press) {
		area(id, x - 4f, mid - 6f, w + 8f, 12f, press, null);
		float fat = fadeTo(id + ".fat", held || over(x - 4f, mid - 6f, w + 8f, 12f));
		float th = 2.6f + 1.4f * fat;
		CoolUi.rrect(c, x, mid - th / 2f, w, th, th / 2f, 0x2EFFFFFF);
		CoolUi.rrect(c, x, mid - th / 2f, Math.max(th, w * frac), th, th / 2f, CoolUi.accent());
		CoolUi.disc(c, x + w * frac, mid, 2.2f + 1.6f * fat, 0xFFFFFFFF);
	}

	/** FPS in the theme colour when it is good, orange when it is mediocre and red when it is bad. */
	private void telemetry(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		CoolUi.glass(c, x, y, w, h, 6f);
		int fps = this.client.getCurrentFps();
		int bars = fps >= 60 ? 3 : (fps >= 30 ? 2 : 1);
		int col = bars == 3 ? CoolRender.lerp(CoolUi.accent(), 0xFFFFFFFF, 0.3f) : (bars == 2 ? 0xFFFB923C : CoolUi.RED);
		float cy = y + h / 2f;
		for (int i = 0; i < 3; i++) {
			float bh = 3f + 2.5f * i;
			CoolUi.rrect(c, x + 8f + i * 3.6f, cy + 4f - bh, 2.4f, bh, 1f, i < bars ? col : 0x2EFFFFFF);
		}
		float used = CoolUi.text(c, tr, Integer.toString(fps), x + 22f, cy - 4f, col, 0.9f, true, false);
		CoolUi.text(c, tr, "FPS", x + 22f + used + 3f, cy - 3.4f, CoolUi.TEXT_FAINT, 0.75f, false, false);
		float mid = x + w / 2f + 6f;
		CoolUi.rrect(c, mid, y + 5f, 1f / CoolUi.px, 8f, 0f, 0x26FFFFFF);
		CoolUi.text(c, tr, "PING", mid + 9f, cy - 3.4f, CoolUi.TEXT_FAINT, 0.75f, false, false);
		CoolUi.text(c, tr, "-- ms", mid + 9f + 24f, cy - 4f, CoolUi.TEXT_DIM, 0.9f, false, false);
	}

	// ================================================================== bottom-right play card
	private void playCard(DrawContext c, TextRenderer tr) {
		float p = CoolAnim.openProgress(150f, 380f);
		CoolUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * 26f, 0f);

		int accent = CoolUi.accent();
		float cardW = 176f;
		float cardH = 172f;
		float x = vw - 10f - cardW;
		float y = vh - 10f - cardH;
		CoolUi.glass(c, x, y, cardW, cardH, 10f);

		// ---- segmented toggle
		float sx = x + 10f;
		float sy = y + 10f;
		float sw = cardW - 20f;
		float sh = 20f;
		CoolUi.rrect(c, sx, sy, sw, sh, 8f, CoolUi.FIELD);
		CoolUi.rrectBorder(c, sx, sy, sw, sh, 8f, 1f, 0x1CFFFFFF);
		segX = sx + 2f;
		segW = (sw - 4f) / 2f;
		// no bounce: the pill glides, or follows the cursor while it is held
		boolean sliding = drag == Drag.SEGMENT && dragMoved;
		segPos = ease(segPos, sliding ? segDrag : (multiplayer ? 1f : 0f), sliding ? 30f : 12f);
		float held = fadeTo("cm.segheld", drag == Drag.SEGMENT);
		float pillX = segX + segPos * segW;
		CoolUi.rrect(c, pillX, sy + 2f, segW, sh - 4f, 6f, CoolUi.fade(accent, 0.38f + 0.17f * held));
		CoolUi.rrectBorder(c, pillX, sy + 2f, segW, sh - 4f, 6f, 1f, CoolUi.fade(accent, 0.9f));
		String[] labels = {"Singleplayer", "Multiplayer"};
		for (int i = 0; i < 2; i++) {
			final boolean mp = i == 1;
			float cellX = sx + 2f + i * segW;
			area("cm.seg." + i, cellX, sy, segW, sh, () -> {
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
			float lw = CoolUi.width(tr, labels[i], 0.95f, false);
			CoolUi.text(c, tr, labels[i], cellX + (segW - lw) / 2f, sy + sh / 2f - 4.3f,
				CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, on), 0.95f, false, false);
		}

		// ---- center display
		float icx = x + cardW / 2f;
		float icy = y + 50f;
		CoolUi.disc(c, icx, icy, 17f, CoolUi.fade(accent, 0.14f));
		CoolUi.circleRing(c, icx, icy, 17f, 1f / CoolUi.px, CoolUi.fade(accent, 0.35f));
		if (multiplayer) {
			CoolUi.iconGlobe(c, icx, icy, 11f, CoolRender.lerp(accent, 0xFFFFFFFF, 0.45f));
		} else {
			CoolUi.iconPerson(c, icx, icy, 10f, CoolRender.lerp(accent, 0xFFFFFFFF, 0.45f));
		}

		String status;
		String sub;
		if (multiplayer) {
			status = savedServers == 0 ? "No servers yet" : "Ready to play";
			sub = savedServers == 0 ? "Add one to get started" : fit(tr, firstServer == null ? "" : firstServer, cardW - 30f, 0.8f);
		} else {
			status = "Your worlds";
			sub = "Jump back into your adventure";
		}
		float stW = CoolUi.width(tr, status, 1f, true);
		CoolUi.text(c, tr, status, icx - stW / 2f, y + 70f, CoolUi.TEXT, 1f, true, false);
		float subW = CoolUi.width(tr, sub, 0.8f, false);
		CoolUi.text(c, tr, sub, icx - subW / 2f, y + 82f, CoolUi.TEXT_DIM, 0.8f, false, false);

		// + Add server (opens the server list, where servers are added)
		// the plus is drawn as a shape, so it is exactly centred next to the label
		String addLabel = multiplayer ? "Add server" : "New world";
		float lw = CoolUi.width(tr, addLabel, 0.85f, false);
		// same size for both labels, so the two buttons look and hover exactly alike
		float aw = 84f;
		float ax = icx - aw / 2f;
		float ay = y + 94f;
		float ah = 14f;
		float plus = ax + (aw - lw - 11f) / 2f;
		float av = area("cm.add", ax, ay, aw, ah, this::openAdd, null);
		float ag = grow("cm.add", ax, ay, aw, ah);
		CoolUi.rrect(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, CoolUi.fade(0x30FFFFFF, 0.5f + 0.5f * av));
		CoolUi.rrectBorder(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, 1f, 0x26FFFFFF);
		int addColor = CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, av);
		CoolUi.iconPlus(c, plus + 3f, ay + ah / 2f, 6f, addColor);
		CoolUi.text(c, tr, addLabel, plus + 11f, ay + ah / 2f - 3.9f, addColor, 0.85f, false, false);

		// ---- primary button
		float bx = x + 10f;
		float by = y + 114f;
		float bw = cardW - 20f;
		float bh = 26f;
		float hv = area("cm.cta", bx, by, bw, bh, this::play, null);
		float cg = grow("cm.cta", bx, by, bw, bh);
		bx -= cg;
		by -= cg;
		bw += 2 * cg;
		bh += 2 * cg;
		CoolUi.rrect(c, bx - 3f, by - 3f, bw + 6f, bh + 6f, 12f, CoolUi.fade(accent, 0.07f + 0.10f * hv));
		CoolUi.rrect(c, bx - 1f, by - 1f, bw + 2f, bh + 2f, 10f, CoolUi.fade(accent, 0.16f + 0.16f * hv));
		CoolUi.rrect(c, bx, by, bw, bh, 9f, CoolRender.lerp(accent, 0xFFFFFFFF, 0.12f * hv));
		CoolUi.rrect(c, bx + 9f, by + 1f / CoolUi.px, bw - 18f, 1f / CoolUi.px, 0f, 0x38FFFFFF);
		String cta = multiplayer ? "Choose a server" : "Play World";
		float cw = CoolUi.width(tr, cta, 1f, true);
		CoolUi.text(c, tr, cta, bx + (bw - cw) / 2f, by + bh / 2f - 4.5f, 0xFFFFFFFF, 1f, true, false);

		// ---- footer
		float fy = y + 148f;
		CoolUi.rrect(c, x + 10f, fy, cardW - 20f, 1f / CoolUi.px, 0f, 0x1AFFFFFF);
		float fcy = fy + 9f;
		String left = multiplayer ? savedServers + " saved" : "Singleplayer";
		CoolUi.text(c, tr, left, x + 12f, fcy - 3.9f, CoolUi.TEXT_FAINT, 0.85f, false, false);
		String all = multiplayer ? "All servers" : "All worlds";
		float allW = CoolUi.width(tr, all, 0.85f, false);
		float rightX = x + cardW - 12f;
		float fh = area("cm.all", rightX - allW - 14f, fy + 2f, allW + 14f, 14f, this::play, null);
		int fcol = CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, fh);
		CoolUi.text(c, tr, all, rightX - 11f - allW, fcy - 3.9f, fcol, 0.85f, false, false);
		float ax1 = rightX - 8f;
		float ax2 = rightX;
		CoolUi.line(c, ax1, fcy, ax2, fcy, 1.1f, fcol);
		CoolUi.line(c, ax2 - 2.6f, fcy - 2.6f, ax2, fcy, 1.1f, fcol);
		CoolUi.line(c, ax2 - 2.6f, fcy + 2.6f, ax2, fcy, 1.1f, fcol);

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
