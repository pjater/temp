package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.PlayerSkinWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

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
	private static final float MUSIC_LENGTH = 185f;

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
	private boolean playing = true;
	private boolean muted = false;
	private float musicPos = 72f;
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

	// ================================================================== frame
	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		if (playing) {
			musicPos = (musicPos + dt) % MUSIC_LENGTH;
		}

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
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
	}

	/** Temporary backdrop (replaced by the 3D scene in step 3): deep gradient with an accent glow at the bottom. */
	private void background(DrawContext c) {
		CoolConfig cfg = CoolConfig.get();
		int accent = cfg.accentColor();
		int w = (int) Math.ceil(vw);
		int h = (int) Math.ceil(vh);
		c.fillGradient(0, 0, w, h, CoolRender.pal(0xFF0B0F20), CoolRender.pal(0xFF151B34));
		int glow = 60;
		if (cfg.glowAnimation && cfg.animations) {
			double t = (System.currentTimeMillis() % 6000L) / 6000.0;
			glow = (int) (60 + 26 * Math.sin(t * Math.PI * 2));
		}
		c.fillGradient(0, (int) (vh * 0.5f), w, h, accent & 0xFFFFFF, (glow << 24) | accent);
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
	public boolean keyPressed(KeyInput input) {
		int key = input.key();
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			tab = TAB_SOCIAL;
			return true;
		}
		return super.keyPressed(input);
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
		if (tr.getWidth(s) * scale <= maxW) {
			return s;
		}
		int budget = Math.max(0, (int) (maxW / scale) - tr.getWidth("..."));
		return tr.trimToWidth(s, budget) + "...";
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
		CoolUi.rrect(c, x, y, size, size, 6f, CoolUi.fade(0x2AFFFFFF, h));
		int col = CoolRender.lerp(CoolUi.TEXT_DIM, hoverColor, h);
		painter.paint(c, x + size / 2f, y + size / 2f, col);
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
		ulX = ease(ulX, activeX, 16f);
		ulW = ease(ulW, activeW, 16f);
		float uy = by + bh - 6f;
		int ix = Math.round(ulX);
		int iw = Math.round(ulW);
		c.fillGradient(ix, Math.round(uy) - 9, ix + iw, Math.round(uy), CoolUi.a(accent & 0xFFFFFF), CoolUi.a((0x38 << 24) | (accent & 0xFFFFFF)));
		CoolUi.rrect(c, ix - 4f, uy - 2f, iw + 8f, 6f, 3f, CoolUi.fade(accent, 0.22f));
		CoolUi.rrect(c, ix, uy, iw, 2f, 1f, accent);

		// ---- right: quick actions
		float ix0 = rx;
		float iy = cy - 9f;
		iconButton(c, "cm.discord", ix0, iy, 18f, this::openDiscord, null, CoolUi::iconDiscord, CoolUi.TEXT);
		iconButton(c, "cm.bell", ix0 + 21f, iy, 18f, () -> { }, null, CoolUi::iconBell, CoolUi.TEXT);
		CoolUi.disc(c, ix0 + 21f + 13.5f, iy + 4.5f, 2.2f, accent);
		iconButton(c, "cm.friends", ix0 + 42f, iy, 18f, () -> tab = TAB_SOCIAL, null, CoolUi::iconFriends, CoolUi.TEXT);
		iconButton(c, "cm.settings", ix0 + 63f, iy, 18f, this::openOptions, this::openCoolSettings, CoolUi::iconGear, CoolUi.TEXT);

		// profile pill
		float pxl = ix0 + iconsW + 8f;
		float pill = area("cm.profile", pxl, cy - 10f, pillW, 20f, null, null);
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
		float ySocial = yUser - 4f - 18f;
		float yTele = ySocial - 4f - 18f;
		float yMusic = yTele - 4f - 52f;
		musicCard(c, tr, x, yMusic, w, 52f);
		telemetry(c, tr, x, yTele, w, 18f);
		socialPrompt(c, tr, x, ySocial, w, 18f);
		userCard(c, tr, x, yUser, w, 30f);

		c.getMatrices().popMatrix();
	}

	private void musicCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		int accent = CoolUi.accent();
		CoolUi.glass(c, x, y, w, h, 10f);

		// album thumbnail placeholder
		float tx = x + 8f;
		float ty = y + 7f;
		CoolUi.rrect(c, tx, ty, 26f, 26f, 6f, CoolRender.lerp(accent, 0xFF000000, 0.55f));
		CoolUi.rrectBorder(c, tx, ty, 26f, 26f, 6f, 1f, 0x30FFFFFF);
		CoolUi.iconNote(c, tx + 13f, ty + 13f, CoolUi.fade(0xFFFFFFFF, 0.85f));

		// title + artist
		float textX = x + 40f;
		float maxW = (x + w - 16f - 9f - 5f) - textX;
		CoolUi.text(c, tr, fit(tr, "Midnight Village", maxW, 1f), textX, y + 7f, CoolUi.TEXT, 1f, false, false);
		CoolUi.text(c, tr, fit(tr, "CoolMenu OST", maxW, 0.8f), textX, y + 18f, CoolUi.TEXT_DIM, 0.8f, false, false);

		// play / pause
		float bcx = x + w - 16f;
		float bcy = y + 17f;
		float hv = area("cm.music.play", bcx - 9f, bcy - 9f, 18f, 18f, () -> playing = !playing, null);
		CoolUi.disc(c, bcx, bcy, 8f + 0.8f * hv, CoolRender.lerp(0xFFE6E9F2, 0xFFFFFFFF, hv));
		int dark = 0xFF14161C;
		if (playing) {
			CoolUi.iconPause(c, bcx, bcy, dark);
		} else {
			int size = 18;
			CoolRender.drawPlayIcon(c, Math.round(bcx - 0.57f * size), Math.round(bcy - size / 2f), size, CoolUi.a(dark));
		}

		// progress row
		float ts = 0.75f;
		float ry = y + 35f;
		String cur = time(musicPos);
		String tot = time(MUSIC_LENGTH);
		float slotW = CoolUi.width(tr, "0:00", ts, false);
		CoolUi.text(c, tr, cur, x + 8f, ry, CoolUi.TEXT_DIM, ts, false, false);
		CoolUi.text(c, tr, tot, x + w - 8f - CoolUi.width(tr, tot, ts, false), ry, CoolUi.TEXT_DIM, ts, false, false);
		float b0 = x + 8f + slotW + 6f;
		float b1 = x + w - 8f - slotW - 6f;
		float by = ry + 1.9f;
		float frac = Math.max(0f, Math.min(1f, musicPos / MUSIC_LENGTH));
		CoolUi.rrect(c, b0, by, b1 - b0, 3f, 1.5f, 0x2EFFFFFF);
		CoolUi.rrect(c, b0, by, Math.max(3f, (b1 - b0) * frac), 3f, 1.5f, accent);
		CoolUi.disc(c, b0 + (b1 - b0) * frac, by + 1.5f, 2.4f, 0xFFFFFFFF);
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

	private void socialPrompt(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		float hv = area("cm.social", x, y, w, h, () -> tab = TAB_SOCIAL, null);
		CoolUi.glass(c, x, y, w, h, 6f, CoolRender.lerp(CoolUi.GLASS, 0xD02A2F3D, hv), CoolUi.BORDER);
		float s = 0.85f;
		float w1 = CoolUi.width(tr, "Press", s, false);
		float kw = CoolUi.width(tr, "Enter", 0.7f, false) + 8f;
		float w3 = CoolUi.width(tr, "to open Social", s, false);
		float total = w1 + 4f + kw + 4f + w3;
		float sx = x + (w - total) / 2f;
		float cy = y + h / 2f;
		CoolUi.text(c, tr, "Press", sx, cy - 3.9f, CoolUi.TEXT_DIM, s, false, false);
		float kx = sx + w1 + 4f;
		CoolUi.rrect(c, kx, cy - 5f, kw, 10f, 3f, 0x26FFFFFF);
		CoolUi.rrectBorder(c, kx, cy - 5f, kw, 10f, 3f, 1f, 0x30FFFFFF);
		CoolUi.text(c, tr, "Enter", kx + 4f, cy - 3.3f, CoolUi.TEXT, 0.7f, false, false);
		CoolUi.text(c, tr, "to open Social", kx + kw + 4f, cy - 3.9f, CoolUi.TEXT_DIM, s, false, false);
	}

	private void userCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		CoolUi.glass(c, x, y, w, h, 8f);
		float cy = y + h / 2f;
		head(c, x + 6f, cy - 10f, 20);
		float nameX = x + 32f;
		String name = fit(tr, username, (x + w - 46f) - nameX, 1f);
		CoolUi.text(c, tr, name, nameX, y + 5.5f, CoolUi.TEXT, 1f, true, false);
		CoolUi.disc(c, nameX + 2.5f, y + 20.5f, 2f, CoolUi.GREEN);
		CoolUi.text(c, tr, "You", nameX + 8f, y + 17f, CoolUi.TEXT_DIM, 0.8f, false, false);

		// screenshot (placeholder, wired up in a later step) + mute (toggles the music card state)
		iconButton(c, "cm.shot", x + w - 44f, cy - 8f, 16f, () -> { }, null,
			(g, ccx, ccy, col) -> CoolUi.iconCamera(g, ccx, ccy, col), CoolUi.TEXT);
		iconButton(c, "cm.mute", x + w - 24f, cy - 8f, 16f, () -> muted = !muted, null,
			(g, ccx, ccy, col) -> CoolUi.iconSpeaker(g, ccx, ccy, muted, col), CoolUi.TEXT);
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
		segPos = ease(segPos, multiplayer ? 1f : 0f, 14f);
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
			CoolUi.iconGrassBlock(c, icx, icy, 22f);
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
		String addLabel = multiplayer ? "+ Add server" : "+ New world";
		float aw = CoolUi.width(tr, addLabel, 0.85f, false) + 16f;
		float ax = icx - aw / 2f;
		float ay = y + 94f;
		float ah = 14f;
		float av = area("cm.add", ax, ay, aw, ah, this::openAdd, null);
		CoolUi.rrect(c, ax, ay, aw, ah, 7f, CoolUi.fade(0x30FFFFFF, 0.5f + 0.5f * av));
		CoolUi.rrectBorder(c, ax, ay, aw, ah, 7f, 1f, 0x26FFFFFF);
		CoolUi.text(c, tr, addLabel, ax + 8f, ay + ah / 2f - 3.9f, CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, av), 0.85f, false, false);

		// ---- primary button
		float bx = x + 10f;
		float by = y + 114f;
		float bw = cardW - 20f;
		float bh = 26f;
		float hv = area("cm.cta", bx, by, bw, bh, this::play, null);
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

	/** Server and world creation both live inside the vanilla list screens, so open those. */
	private void openAdd() {
		play();
	}
}
