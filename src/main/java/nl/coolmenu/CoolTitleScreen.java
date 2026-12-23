package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.widget.PlayerSkinWidget;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * CoolMenu main menu, step 1: dark glassmorphic HUD (top bar, bottom-left widgets, bottom-right play card)
 * over a temporary gradient background. Steps 2 and 3 add the 3D player and the 3D world behind it.
 *
 * Immediate-mode UI: every frame the draw methods register clickable rectangles ({@link #area}), and
 * {@link #mouseClicked} runs the action of the topmost one. Layout is done in "layout units" and the
 * whole HUD is scaled down uniformly on small windows / high GUI scales ({@link #k}).
 */
public class CoolTitleScreen extends Screen {
	private static final String[] TABS = {"Play", "Wardrobe", "Marketplace", "Social", "Stats", "News"};
	private static final int TAB_SOCIAL = 3;
	/** Put your invite link here; the Discord button does nothing while this is empty. */
	private static final String DISCORD_URL = "";

	/** Layout is designed for at least this many units; below that everything is scaled down. */
	private static final float MIN_W = 600f;
	private static final float MIN_H = 300f;
	/** Top of the 3D player in layout units (leaves room for the nametag under the top bar). */
	private static final float MODEL_TOP = 76f;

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
	private boolean scrubbing;
	private float scrub;
	private float barX;
	private float barW = 1f;
	private boolean mouseDown;

	// account dropdown + "add account" popup
	private boolean menuOpen;
	private boolean menuFromTop;
	private int menuScroll;
	private boolean popup;
	private boolean busy;
	private String code;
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
	private float vw;
	private float vh;
	private float mx;
	private float my;
	private float dt = 0.016f;
	private long lastFrame = System.nanoTime();

	// ---- smoothed values
	private float segPos = Float.NaN;
	private float parX = Float.NaN;
	private float parY = Float.NaN;
	private PlayerSkinWidget model;
	private float ulX = Float.NaN;
	private float ulW = Float.NaN;

	public CoolTitleScreen() {
		super(Text.literal("CoolMenu"));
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
		this.username = this.client.getSession().getUsername();
		CoolMusic.init();
		try {
			this.skin = this.client.getSkinProvider().supplySkinTextures(this.client.getGameProfile(), false);
		} catch (Throwable t) {
			this.skin = null;
		}
		// 3D player: vanilla's PlayerSkinWidget renders a skin without a world and handles drag-rotation itself
		this.model = null;
		if (this.skin != null) {
			try {
				int h = Math.max(60, Math.round((vh - MODEL_TOP - 12f) * k));
				int w = Math.round(h * 0.9f);
				this.model = new PlayerSkinWidget(w, h, this.client.getLoadedEntityModels(), this.skin);
				this.addDrawableChild(this.model);
			} catch (Throwable t) {
				this.model = null;
			}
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
	 * The village covers the whole screen, so skip vanilla's panorama + blur behind it
	 * (it was rendered every frame and never visible).
	 */
	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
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
		CoolUi.alpha = 1f;

		TextRenderer tr = this.textRenderer;

		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		background(c);
		c.getMatrices().popMatrix();

		CoolRender.drawParticles(c, this.width, this.height);

		// the 3D player is drawn in plain GUI units (not the scaled HUD matrix) so its drag area matches the mouse
		drawModel(c, mouseX, mouseY, delta);

		// while the popup or dropdown is open nothing underneath may react to the mouse
		float realX = mx;
		float realY = my;
		if (popup || menuOpen) {
			mx = -1000f;
			my = -1000f;
		}

		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		if (tab != 0) {
			placeholder(c, tr);
		}
		nameTag(c, tr);
		topBar(c, tr);
		leftStack(c, tr);
		if (tab == 0) {
			playCard(c, tr);
		}
		mx = realX;
		my = realY;
		accountMenu(c, tr);
		accountPopup(c, tr);
		toast(c, tr);
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
	}

	/** Step 3 backdrop: real-block miniature village at dusk (see CoolScene). */
	private void background(DrawContext c) {
		CoolScene.draw(c, vw, vh, parX, parY);
	}

	private void placeholder(DrawContext c, TextRenderer tr) {
		CoolUi.alpha = CoolAnim.openProgress(0f, 300f);
		String t = TABS[tab] + " - coming soon";
		float tw = CoolUi.width(tr, t, 1f, false);
		float w = tw + 26f;
		float x = (vw - w) / 2f;
		CoolUi.glass(c, x, 46f, w, 18f, 9f);
		CoolUi.text(c, tr, t, x + 13f, 46f + 9f - 4.5f, CoolUi.TEXT_DIM, 1f, false, false);
	}

	/** Positions the 3D player with a smooth cursor parallax and draws it. Drag-rotation comes from the widget. */
	private void drawModel(DrawContext c, int mouseX, int mouseY, float delta) {
		float tx = (mouseX / (float) Math.max(1, this.width) - 0.5f) * 2f;
		float ty = (mouseY / (float) Math.max(1, this.height) - 0.5f) * 2f;
		parX = ease(parX, tx, 4f);
		parY = ease(parY, ty, 4f);
		if (model == null) {
			return;
		}
		float bob = CoolAnim.enabled() ? (float) Math.sin(System.currentTimeMillis() / 1400.0) * 1.2f : 0f;
		model.setX(Math.round((this.width - model.getWidth()) / 2f - parX * 9f * k));
		model.setY(Math.round((MODEL_TOP - parY * 5f + bob) * k));
		model.render(c, mouseX, mouseY, delta);
	}

	/** Dark pill above the player's head: [Username] [You]. Sways a little more than the model for depth. */
	private void nameTag(DrawContext c, TextRenderer tr) {
		if (tab != 0 || model == null) {
			return;
		}
		int accent = CoolUi.accent();
		float p = CoolAnim.openProgress(220f, 420f);
		CoolUi.alpha = p;
		String name = fit(tr, username, 130f, 1f);
		float nameW = CoolUi.width(tr, name, 1f, true);
		float youW = CoolUi.width(tr, "You", 0.8f, false);
		float h = 17f;
		float w = 9f + nameW + 6f + youW + 10f + 4f;
		float bob = CoolAnim.enabled() ? (float) Math.sin(System.currentTimeMillis() / 1400.0) * 1.2f : 0f;
		float x = vw / 2f - w / 2f - parX * 9f * 1.25f;
		float y = MODEL_TOP - 24f - parY * 5f * 1.25f + bob + (1f - p) * 8f;
		CoolUi.glass(c, x, y, w, h, 8.5f, 0xD00F1117, 0x2EFFFFFF);
		CoolUi.text(c, tr, name, x + 9f, y + h / 2f - 4.5f, CoolUi.TEXT, 1f, true, false);
		float px0 = x + 9f + nameW + 6f;
		CoolUi.rrect(c, px0, y + 3.5f, youW + 10f, h - 7f, 5f, CoolUi.fade(accent, 0.30f));
		CoolUi.rrectBorder(c, px0, y + 3.5f, youW + 10f, h - 7f, 5f, 1f, CoolUi.fade(accent, 0.85f));
		CoolUi.text(c, tr, "You", px0 + 5f, y + h / 2f - 3.6f, CoolRender.lerp(accent, 0xFFFFFFFF, 0.6f), 0.8f, false, false);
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
					this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0f));
					r.run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (scrubbing) {
			scrub = CoolAnim.clamp01(((float) click.x() / k - barX) / barW);
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		mouseDown = false;
		if (scrubbing) {
			scrubbing = false;
			CoolMusic.seek(scrub);
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (menuOpen) {
			menuScroll = Math.max(0, menuScroll - (int) Math.signum(vertical));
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
		if (input.isEscape() && menuOpen) {
			menuOpen = false;
			return true;
		}
		return super.keyPressed(input);
	}

	// ================================================================== accounts
	private void toggleMenu(boolean fromTop) {
		menuOpen = !menuOpen || menuFromTop != fromTop;
		menuFromTop = fromTop;
		menuScroll = 0;
	}

	private void accountMenu(DrawContext c, TextRenderer tr) {
		float open = CoolAnim.spring("cm.menu", menuOpen ? 1f : 0f);
		if (!menuOpen && open < 0.05f) {
			return;
		}
		List<CoolAccounts.Account> saved = CoolAccounts.data().accounts;
		int visible = Math.min(5, saved.size());
		menuScroll = Math.max(0, Math.min(menuScroll, saved.size() - visible));
		float w = 158f;
		float h = 8f + 22f * (visible + 1) + 26f;
		float x = menuFromTop ? vw - 18f - w : 10f;
		float y = menuFromTop ? 42f - (1f - open) * 14f : vh - 44f - h + (1f - open) * 14f;
		if (menuOpen) {
			// click outside closes it
			hits.add(new Hit(0, 0, vw, vh, () -> menuOpen = false, null));
			hits.add(new Hit(x, y, w, h, () -> { }, null));
		}
		CoolUi.alpha = CoolAnim.clamp01(open);
		CoolUi.glass(c, x, y, w, h, 10f, 0xF5151821, 0x30FFFFFF);

		float ry = y + 4f;
		accountRow(c, tr, "cm.acc.launch", CoolAccounts.launchName(), x + 4f, ry, w - 8f, () -> {
			CoolAccounts.useLaunchAccount();
			menuOpen = false;
			say("Now playing as " + CoolAccounts.launchName());
			clearAndInit();
		}, null);
		ry += 22f;
		for (int i = menuScroll; i < menuScroll + visible; i++) {
			CoolAccounts.Account account = saved.get(i);
			accountRow(c, tr, "cm.acc." + account.uuid, account.name, x + 4f, ry, w - 8f, () -> {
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
	}

	private void accountRow(DrawContext c, TextRenderer tr, String id, String name, float x, float y, float w,
			Runnable pick, Runnable remove) {
		float hv = area(id, x, y, w, 21f, pick, null);
		CoolUi.rrect(c, x, y, w, 21f, 7f, CoolUi.fade(0x26FFFFFF, hv));
		float nudge = CoolAnim.spring(("row." + id).intern(), over(x, y, w, 21f) ? 2f : 0f);
		CoolUi.disc(c, x + 12f + nudge, y + 10.5f, 7f, CoolRender.lerp(CoolUi.accent(), 0xFF000000, 0.35f));
		String initial = name.substring(0, Math.min(1, name.length())).toUpperCase(java.util.Locale.ROOT);
		CoolUi.text(c, tr, initial, x + 12f + nudge - CoolUi.width(tr, initial, 0.85f, true) / 2f, y + 6.6f,
			0xFFFFFFFF, 0.85f, true, false);
		CoolUi.text(c, tr, fit(tr, name, w - 42f, 0.95f), x + 23f + nudge, y + 6.2f, CoolUi.TEXT, 0.95f, false, false);
		if (name.equals(username)) {
			CoolUi.disc(c, x + w - 9f, y + 10.5f, 2.4f, CoolUi.GREEN);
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
				code = null;
				if (message.startsWith("Now playing")) {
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
		code = null;
		status = "";
	}

	private void accountPopup(DrawContext c, TextRenderer tr) {
		float open = CoolAnim.spring("cm.popup", popup ? 1f : 0f);
		if (!popup) {
			return;
		}
		hits.add(new Hit(0, 0, vw, vh, () -> { }, null));
		CoolUi.alpha = CoolAnim.clamp01(open);
		CoolUi.rrect(c, 0, 0, vw, vh, 0f, 0x99000000);
		float w = 230f;
		float h = 132f;
		float x = Math.round((vw - w) / 2f);
		float y = Math.round((vh - h) / 2f + (1f - open) * 30f);
		CoolUi.glass(c, x, y, w, h, 12f, 0xFA151821, 0x30FFFFFF);
		centered(c, tr, "Add account", x + w / 2f, y + 12f, CoolUi.TEXT, 1.15f, true);

		if (code != null) {
			centered(c, tr, "Enter this code on the Microsoft website", x + w / 2f, y + 32f, CoolUi.TEXT_DIM, 0.85f, false);
			CoolUi.rrect(c, x + 40f, y + 46f, w - 80f, 28f, 8f, CoolUi.FIELD);
			centered(c, tr, code, x + w / 2f, y + 53f, CoolUi.GREEN, 1.6f, true);
			popupButton(c, tr, "cm.pop.open", "Copy + open website", x + 12f, y + 82f, w - 24f, true, () -> {
				this.client.keyboard.setClipboard(code);
				Util.getOperatingSystem().open(URI.create(website));
			});
			popupButton(c, tr, "cm.pop.cancel", "Cancel", x + 12f, y + 106f, w - 24f, false, this::closePopup);
		} else {
			centered(c, tr, fit(tr, status.isEmpty() ? "Contacting Microsoft..." : status, w - 20f, 0.9f), x + w / 2f, y + 58f,
				busy ? CoolUi.TEXT_DIM : CoolUi.YELLOW, 0.9f, false);
			if (!busy) {
				popupButton(c, tr, "cm.pop.retry", "Try again", x + 12f, y + 82f, w - 24f, true, this::addAccount);
			}
			popupButton(c, tr, "cm.pop.cancel", "Cancel", x + 12f, y + 106f, w - 24f, false, this::closePopup);
		}
		CoolUi.alpha = 1f;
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
		float open = CoolAnim.spring("cm.toast", !popup && System.currentTimeMillis() < statusUntil ? 1f : 0f);
		if (open < 0.05f) {
			return;
		}
		CoolUi.alpha = CoolAnim.clamp01(open);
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
		boolean hot = over(x, y, w, h);
		if (left != null || right != null) {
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

	private void head(DrawContext c, float x, float y, int size) {
		boolean ok = false;
		if (skin != null) {
			try {
				PlayerSkinDrawer.draw(c, skin.get(), Math.round(x), Math.round(y), size);
				ok = true;
			} catch (Throwable ignored) {
			}
		}
		if (!ok) {
			CoolUi.rrect(c, x, y, size, size, 2f, 0xFF3A4156);
		}
	}

	private void iconButton(DrawContext c, String id, float x, float y, float size, Runnable left, Runnable right,
			IconPainter painter, int hoverColor) {
		float h = area(id, x, y, size, size, left, right);
		float g = grow(id, x, y, size, size);
		CoolUi.rrect(c, x - g, y - g, size + 2 * g, size + 2 * g, 6f + g, CoolUi.fade(0x2AFFFFFF, h));
		int col = CoolRender.lerp(CoolUi.TEXT_DIM, hoverColor, h);
		painter.paint(c, x + size / 2f, y + size / 2f - Math.max(0f, g) * 0.6f, col);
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
		float pillW = 5f + 14f + 5f + nameW + 9f;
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
		float activeX = tx;
		float activeW = tw[0];
		for (int i = 0; i < TABS.length; i++) {
			float cellW = tw[i] + 2f * pad;
			final int index = i;
			float hv = area("cm.tab." + i, tx, by + 2f, cellW, bh - 4f, () -> tab = index, null);
			float on = tab == i ? 1f : 0f;
			int col = CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, Math.max(hv, on));
			CoolUi.text(c, tr, TABS[i], tx + pad, cy - 5f, col, 1f, false, false);
			if (tab == i) {
				activeX = tx + pad;
				activeW = tw[i];
			}
			tx += cellW;
		}
		ulX = CoolAnim.spring("cm.ulx", activeX);
		ulW = CoolAnim.spring("cm.ulw", activeW);
		float uy = by + bh - 6f;
		int ix = Math.round(ulX);
		int iw = Math.round(ulW);
		c.fillGradient(ix, Math.round(uy) - 9, ix + iw, Math.round(uy), CoolUi.a(accent & 0xFFFFFF), CoolUi.a((0x38 << 24) | (accent & 0xFFFFFF)));
		CoolUi.rrect(c, ix - 4f, uy - 2f, iw + 8f, 6f, 3f, CoolUi.fade(accent, 0.22f));
		CoolUi.rrect(c, ix, uy, iw, 2f, 1f, accent);

		// ---- right: quick actions
		float ix0 = rx;
		float iy = cy - 9f;
		iconButton(c, "cm.discord", ix0, iy, 18f, this::openDiscord, null, CoolUi::iconChat, CoolUi.TEXT);
		iconButton(c, "cm.bell", ix0 + 21f, iy, 18f, () -> { }, null, CoolUi::iconBell, CoolUi.TEXT);
		CoolUi.disc(c, ix0 + 21f + 13.5f, iy + 4.5f, 2.2f, accent);
		iconButton(c, "cm.friends", ix0 + 42f, iy, 18f, () -> tab = TAB_SOCIAL, null, CoolUi::iconFriends, CoolUi.TEXT);
		iconButton(c, "cm.settings", ix0 + 63f, iy, 18f, this::openOptions, this::openCoolSettings, CoolUi::iconGear, CoolUi.TEXT);

		// profile pill
		float pxl = ix0 + iconsW + 8f;
		float pill = area("cm.profile", pxl, cy - 10f, pillW, 20f, () -> toggleMenu(true), null);
		CoolUi.glass(c, pxl, cy - 10f, pillW, 20f, 8f, CoolUi.fade(0x2AFFFFFF, 0.6f + 0.4f * pill), 0x26FFFFFF);
		head(c, pxl + 5f, cy - 7f, 14);
		CoolUi.text(c, tr, name, pxl + 5f + 14f + 5f, cy - 4.3f, CoolUi.TEXT, 0.95f, false, false);

		// window controls
		float wx = pxl + pillW + 8f;
		iconButton(c, "cm.full", wx, iy, 18f, this::toggleFullscreen, null, CoolUi::iconFullscreen, CoolUi.TEXT);
		iconButton(c, "cm.quit", wx + 21f, iy, 18f, () -> this.client.scheduleStop(), null, CoolUi::iconPower, CoolUi.RED);

		// animated line under the bar
		CoolRender.drawSweep(c, (int) (bx + 14f), (int) (by + bh), (int) (bw - 28f), 1,
			CoolUi.a(CoolUi.fade(accent, 0.35f)), CoolUi.a(CoolUi.fade(0xFFFFFFFF, 0.55f)), 5200L, 120);

		c.getMatrices().popMatrix();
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

	// ================================================================== bottom-left stack
	private void leftStack(DrawContext c, TextRenderer tr) {
		float p = CoolAnim.openProgress(90f, 380f);
		CoolUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * -26f, 0f);

		float x = 10f;
		float w = 158f;
		float yUser = vh - 10f - 30f;
		float yTele = yUser - 4f - 18f;
		float yMusic = yTele - 4f - 68f;
		musicCard(c, tr, x, yMusic, w, 68f);
		telemetry(c, tr, x, yTele, w, 18f);
		userCard(c, tr, x, yUser, w, 30f);

		c.getMatrices().popMatrix();
	}

	private void musicCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		int accent = CoolUi.accent();
		CoolUi.glass(c, x, y, w, h, 10f);

		// thumbnail: click to open your music folder
		float tx = x + 8f;
		float ty = y + 7f;
		area("cm.music.folder", tx, ty, 26f, 26f, () -> Util.getOperatingSystem().open(CoolMusic.folder()), null);
		float g = grow("cm.music.folder", tx, ty, 26f, 26f);
		CoolUi.rrect(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, CoolRender.lerp(accent, 0xFF000000, 0.55f));
		CoolUi.rrectBorder(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, 1f, 0x30FFFFFF);
		CoolUi.iconNote(c, tx + 13f, ty + 13f, CoolUi.fade(0xFFFFFFFF, 0.85f));

		float textX = x + 40f;
		float maxW = x + w - 8f - textX;
		CoolUi.text(c, tr, fit(tr, CoolMusic.title(), maxW, 1f), textX, y + 10f, CoolUi.TEXT, 1f, true, false);
		CoolUi.text(c, tr, fit(tr, CoolMusic.artist(), maxW, 0.8f), textX, y + 22f, CoolUi.TEXT_DIM, 0.8f, false, false);

		// previous / play / next
		float bcx = x + w / 2f;
		float bcy = y + 43f;
		iconButton(c, "cm.music.prev", bcx - 33f, bcy - 8f, 16f, () -> CoolMusic.skip(-1), null,
			(d, cx, cy, col) -> CoolUi.iconSkip(d, cx, cy, true, col), CoolUi.TEXT);
		iconButton(c, "cm.music.next", bcx + 17f, bcy - 8f, 16f, () -> CoolMusic.skip(1), null,
			(d, cx, cy, col) -> CoolUi.iconSkip(d, cx, cy, false, col), CoolUi.TEXT);
		float hv = area("cm.music.play", bcx - 9f, bcy - 9f, 18f, 18f, CoolMusic::toggle, null);
		float pg = grow("cm.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		CoolUi.disc(c, bcx, bcy, 8.5f + 0.8f * pg, CoolRender.lerp(0xFFE6E9F2, 0xFFFFFFFF, hv));
		int dark = 0xFF14161C;
		if (CoolMusic.playing()) {
			CoolUi.iconPause(c, bcx, bcy, dark);
		} else {
			CoolUi.iconPlay(c, bcx + 0.5f, bcy, dark);
		}

		// scrubber
		float ts = 0.75f;
		float ry = y + 55f;
		float length = CoolMusic.length();
		float frac = scrubbing ? scrub : (length > 0f ? CoolAnim.clamp01(CoolMusic.position() / length) : 0f);
		String cur = time(frac * length);
		String tot = time(length);
		float slotW = CoolUi.width(tr, "0:00", ts, false);
		CoolUi.text(c, tr, cur, x + 8f, ry, CoolUi.TEXT_DIM, ts, false, false);
		CoolUi.text(c, tr, tot, x + w - 8f - CoolUi.width(tr, tot, ts, false), ry, CoolUi.TEXT_DIM, ts, false, false);
		float b0 = x + 8f + slotW + 6f;
		float b1 = x + w - 8f - slotW - 6f;
		float by = ry + 2.2f;
		barX = b0;
		barW = b1 - b0;
		area("cm.music.bar", b0 - 4f, by - 5f, barW + 8f, 13f, () -> {
			scrubbing = true;
			scrub = CoolAnim.clamp01((mx - barX) / barW);
		}, null);
		boolean hot = scrubbing || over(b0 - 4f, by - 5f, barW + 8f, 13f);
		float fat = CoolAnim.spring("cm.music.fat", hot ? 1f : 0f);
		float th = 2.6f + 1.6f * fat;
		float mid = by + 1.3f;
		CoolUi.rrect(c, b0, mid - th / 2f, barW, th, th / 2f, 0x2EFFFFFF);
		CoolUi.rrect(c, b0, mid - th / 2f, Math.max(th, barW * frac), th, th / 2f, accent);
		CoolUi.disc(c, b0 + barW * frac, mid, 2.2f + 1.8f * fat, 0xFFFFFFFF);
	}

	private void telemetry(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		CoolUi.glass(c, x, y, w, h, 6f);
		int fps = this.client.getCurrentFps();
		int col = fps >= 60 ? CoolUi.GREEN : (fps >= 30 ? CoolUi.YELLOW : CoolUi.RED);
		float cy = y + h / 2f;
		CoolUi.disc(c, x + 9f, cy, 2.2f, col);
		CoolUi.text(c, tr, fps + " FPS", x + 16f, cy - 4f, CoolUi.TEXT, 0.9f, false, false);
		float mid = x + w / 2f + 6f;
		CoolUi.rrect(c, mid, y + 5f, 1f / CoolUi.px, 8f, 0f, 0x26FFFFFF);
		CoolUi.text(c, tr, "PING", mid + 9f, cy - 3.4f, CoolUi.TEXT_FAINT, 0.75f, false, false);
		CoolUi.text(c, tr, "-- ms", mid + 9f + 24f, cy - 4f, CoolUi.TEXT_DIM, 0.9f, false, false);
	}

	private void userCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		float hv = area("cm.user", x, y, w - 46f, h, () -> toggleMenu(false), null);
		CoolUi.glass(c, x, y, w, h, 8f, CoolRender.lerp(CoolUi.GLASS, 0xD02A2F3D, hv), CoolUi.BORDER);
		float cy = y + h / 2f;
		head(c, x + 6f, cy - 10f, 20);
		float nameX = x + 32f;
		String name = fit(tr, username, (x + w - 46f) - nameX, 1f);
		CoolUi.text(c, tr, name, nameX, y + 5.5f, CoolUi.TEXT, 1f, true, false);
		CoolUi.disc(c, nameX + 2.5f, y + 20.5f, 2f, CoolUi.GREEN);
		CoolUi.text(c, tr, "Switch account", nameX + 8f, y + 17f, CoolUi.TEXT_DIM, 0.8f, false, false);

		// screenshot (placeholder, wired up in a later step) + mute (toggles the music card state)
		iconButton(c, "cm.shot", x + w - 44f, cy - 8f, 16f, () -> { }, null,
			(g, ccx, ccy, col) -> CoolUi.iconCamera(g, ccx, ccy, col), CoolUi.TEXT);
		iconButton(c, "cm.mute", x + w - 24f, cy - 8f, 16f, CoolMusic::toggleMute, null,
			(g, ccx, ccy, col) -> CoolUi.iconSpeaker(g, ccx, ccy, CoolMusic.muted(), col), CoolUi.TEXT);
	}

	// ================================================================== bottom-right play card
	private void playCard(DrawContext c, TextRenderer tr) {
		float p = CoolAnim.openProgress(150f, 380f);
		CoolUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * 26f, 0f);

		int accent = CoolUi.accent();
		float cardW = 176f;
		float cardH = 164f;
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
		segPos = CoolAnim.spring("cm.seg", multiplayer ? 1f : 0f);
		float segW = (sw - 4f) / 2f;
		float pillX = sx + 2f + segPos * segW;
		CoolUi.rrect(c, pillX, sy + 2f, segW, sh - 4f, 6f, CoolUi.fade(accent, 0.38f));
		CoolUi.rrectBorder(c, pillX, sy + 2f, segW, sh - 4f, 6f, 1f, CoolUi.fade(accent, 0.9f));
		String[] labels = {"Singleplayer", "Multiplayer"};
		for (int i = 0; i < 2; i++) {
			final boolean mp = i == 1;
			float cellX = sx + 2f + i * segW;
			area("cm.seg." + i, cellX, sy + 2f, segW, sh - 4f, () -> multiplayer = mp, null);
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
			float bob = CoolAnim.enabled() ? (float) Math.sin(System.currentTimeMillis() / 700.0) * 0.9f : 0f;
			CoolUi.iconWorld(c, icx, icy + bob, 32f);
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
		float aw = lw + 27f;
		float ax = icx - aw / 2f;
		float ay = y + 94f;
		float ah = 14f;
		float av = area("cm.add", ax, ay, aw, ah, this::openAdd, null);
		float ag = grow("cm.add", ax, ay, aw, ah);
		CoolUi.rrect(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, CoolUi.fade(0x30FFFFFF, 0.5f + 0.5f * av));
		CoolUi.rrectBorder(c, ax - ag, ay - ag, aw + 2 * ag, ah + 2 * ag, 7f + ag, 1f, 0x26FFFFFF);
		int addColor = CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, av);
		CoolUi.iconPlus(c, ax + 11f, ay + ah / 2f, 6f, addColor);
		CoolUi.text(c, tr, addLabel, ax + 19f, ay + ah / 2f - 3.9f, addColor, 0.85f, false, false);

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

	/** New world goes straight to world creation; servers are added inside the server list. */
	private void openAdd() {
		if (multiplayer) {
			play();
		} else {
			CreateWorldScreen.show(this.client, () -> this.client.setScreen(this));
		}
	}
}
