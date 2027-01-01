package dev.pane;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Pane settings: categories and accent colour on the left, switches in the middle and a small
 * live preview of the main menu on the right.
 */
public class PaneSettingsScreen extends Screen {
	private record Option(String name, String info, BooleanSupplier get, Consumer<Boolean> set) {
	}

	private record Hit(float x, float y, float w, float h, Runnable action) {
	}

	private static final String[] CATEGORIES = {"General", "Interface", "Motion", "Sound"};
	private static final float ROW = 34f;

	/** Where and when something was last clicked, for the ripple. */
	private float rippleX;
	private float rippleY;
	private long rippleAt;
	private long categoryAt;
	/** When "Reset all" was clicked once. */
	private long resetAt;
	private float pill = Float.NaN;
	private long frameAt;

	private final PaneSearch search = new PaneSearch("settings");
	private String lastQuery = "";
	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private int category;
	/** Row picked with the keyboard, -1 while the mouse is used. */
	private int selected = -1;
	/** Which volume bar is held: 0 click, 1 slider, 2 menu music; -1 is none. */
	private int draggingVolume = -1;
	private static final String[] VOLUMES = {"Click volume", "Slider volume", "Menu music volume"};
	private float volX;
	private float volW = 1f;
	/** The switches scroll when a category has more than fit. */
	private final PaneScroll scroll = new PaneScroll();
	private boolean draggingBar;
	private float barGrab;
	private float listTop;
	private float listView = 1f;
	private float k = 1f;
	private float mx;
	private float my;

	public PaneSettingsScreen(Screen parent) {
		super(Text.literal("Pane Settings"));
		this.parent = parent;
	}

	/** The options on screen: of one category, or everything that matches the search. */
	private List<Option> options() {
		if (search.query.isBlank()) {
			return options(category);
		}
		java.util.Map<String, Option> found = new java.util.LinkedHashMap<>();
		for (int i = 0; i < CATEGORIES.length; i++) {
			for (Option o : options(i)) {
				if (search.matches(o.name() + " " + o.info() + " " + CATEGORIES[i])) {
					found.putIfAbsent(o.name(), o);
				}
			}
		}
		return new ArrayList<>(found.values());
	}

	private List<Option> options(int category) {
		PaneConfig c = PaneConfig.get();
		Option menu = new Option("Custom main menu", "Navigation, player and cards", () -> c.customTitle,
			v -> c.customTitle = v);
		Option font = new Option("Custom font", "Poppins instead of pixels", () -> c.customFont, v -> c.customFont = v);
		Option proof = new Option("Pack-proof", "Resource packs can't restyle it", () -> c.packProof,
			v -> c.packProof = v);
		return switch (category) {
			case 0 -> List.of(
				new Option("Pane", "The whole theme", () -> c.enabled, v -> c.enabled = v),
				proof,
				new Option("Pane skin on top", "Wins over vanilla and Essential", () -> c.paneSkin, v -> c.paneSkin = v));
			case 1 -> List.of(
				menu,
				new Option("Background", "3D world with your live skin", () -> c.overlay, v -> c.overlay = v),
				font, proof,
				new Option("Custom buttons", "Rounded glass buttons", () -> c.themeButtons, v -> c.themeButtons = v),
				new Option("Custom sliders", "Rounded sliders", () -> c.themeSliders, v -> c.themeSliders = v),
				new Option("Custom scrollbars", "Slim rounded scrollbars", () -> c.themeScrollbars,
					v -> c.themeScrollbars = v),
				new Option("Custom dimmed boxes", "Panels behind lists and menus", () -> c.themeBoxes,
					v -> c.themeBoxes = v),
				new Option("Custom fields", "Text fields and tick boxes", () -> c.themeInputs, v -> c.themeInputs = v),
				new Option("Custom in-game GUI", "Inventories and containers", () -> c.themedGuis, v -> c.themedGuis = v));
			case 2 -> List.of(
				new Option("Animations", "Slides, fades and hovers", () -> c.animations, v -> c.animations = v),
				new Option("Glow animation", "Moving light on edges", () -> c.glowAnimation, v -> c.glowAnimation = v),
				new Option("Particles", "Snow and floating dots", () -> c.particles, v -> c.particles = v));
			default -> List.of(
				new Option("Click sounds", "A click when you press something", () -> c.clickSounds,
					v -> c.clickSounds = v),
				new Option("Slider sounds", "A soft tick while sliding", () -> c.sliderSounds, v -> c.sliderSounds = v),
				new Option("Menu music only", "Ignore media playing on your PC", () -> c.menuMusicOnly,
					v -> c.menuMusicOnly = v));
		};
	}

	private void flip(Option o) {
		o.set().accept(!o.get().getAsBoolean());
		PaneConfig.save();
	}

	private void pickCategory(int i) {
		if (category != i) {
			categoryAt = System.currentTimeMillis();
			scroll.reset();
		}
		category = i;
		selected = -1;
		search.clear();
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		k = Math.max(0.4f, Math.min(1f, Math.min(this.width / 500f, this.height / 300f)));
		float vw = this.width / k;
		float vh = this.height / k;
		mx = mouseX / k;
		my = mouseY / k;
		hits.clear();
		TextRenderer tr = this.textRenderer;
		PaneUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		float open = PaneAnim.openProgress(0f, 320f);
		PaneUi.alpha = open;
		int accent = PaneUi.accent();

		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);

		float w = Math.min(vw - 20f, 560f);
		float h = Math.min(vh - 20f, 290f);
		float x = (vw - w) / 2f;
		float y = (vh - h) / 2f + (1f - open) * 12f;
		PaneUi.glass(c, x, y, w, h, 14f, 0xEE12141B, 0x30FFFFFF);

		// ---- left rail
		float rail = 116f;
		PaneUi.text(c, tr, "Settings", x + 16f, y + 16f, PaneUi.TEXT, 1.35f, true, false);
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - frameAt) / 1_000_000_000f);
		frameAt = now;
		float pillTarget = y + 46f + category * 24f;
		pill = Float.isNaN(pill) || !PaneAnim.enabled() ? pillTarget
			: pill + (pillTarget - pill) * (1f - (float) Math.exp(-dt * 16f));
		// the highlight glides from one category to the next
		PaneUi.rrect(c, x + 8f, pill, rail - 16f, 21f, 7f, PaneUi.fade(accent, 0.28f));
		PaneUi.rrect(c, x + 8f, pill + 5f, 2.5f, 11f, 1.2f, accent);
		for (int i = 0; i < CATEGORIES.length; i++) {
			final int index = i;
			float ry = y + 46f + i * 24f;
			float hv = hover("set.cat." + i, x + 8f, ry, rail - 16f, 21f);
			boolean on = mx >= x + 8f && mx < x + rail - 8f && my >= ry && my < ry + 21f;
			PaneUi.pushHover(c, "set.cat." + i, on, x + 8f, ry, rail - 16f, 21f);
			if (i != category) {
				PaneUi.rrect(c, x + 8f, ry, rail - 16f, 21f, 7f, PaneUi.fade(0x26FFFFFF, hv));
			}
			PaneUi.text(c, tr, CATEGORIES[i], x + 18f, ry + 6f,
				i == category ? PaneUi.TEXT : PaneUi.TEXT_DIM, 1f, false, false);
			PaneUi.popHover(c);
			hits.add(new Hit(x + 8f, ry, rail - 16f, 21f, () -> pickCategory(index)));
		}

		PaneConfig cfg = PaneConfig.get();
		PaneUi.text(c, tr, "Accent: " + PaneConfig.ACCENT_NAMES[cfg.accent], x + 16f, y + h - 40f,
			PaneUi.TEXT_DIM, 0.85f, false, false);
		for (int i = 0; i < PaneConfig.ACCENTS.length; i++) {
			final int index = i;
			float cx = x + 22f + i * 19f;
			float cy = y + h - 19f;
			boolean hot = mx >= cx - 9f && mx < cx + 9f && my >= cy - 9f && my < cy + 9f;
			float grown = PaneAnim.glide("set.accent." + i, hot ? 1f : 0f);
			float ring = PaneAnim.glide("set.accent.ring." + i, i == cfg.accent ? 1f : 0f);
			if (ring > 0.01f) {
				PaneUi.circleRing(c, cx, cy, 6.5f + 2f * ring, 1.2f, PaneUi.fade(0xFFFFFFFF, ring));
			}
			PaneUi.disc(c, cx, cy, 5.5f + 2f * grown, 0xFF000000 | PaneConfig.ACCENTS[i]);
			hits.add(new Hit(cx - 9f, cy - 9f, 18f, 18f, () -> {
				cfg.accent = index;
				PaneConfig.save();
			}));
		}
		PaneUi.rrect(c, x + rail, y + 12f, 1f / PaneUi.px, h - 24f, 0f, 0x22FFFFFF);

		// ---- switches
		boolean showPreview = w >= 440f;
		float preview = showPreview ? 150f : 0f;
		float lx = x + rail + 12f;
		float lw = w - rail - 24f - (showPreview ? preview + 10f : 0f);
		boolean searching = !search.query.isBlank();
		PaneUi.text(c, tr, searching ? "Results" : CATEGORIES[category], lx, y + 18f, PaneUi.TEXT, 1.15f, true, false);
		float fw = Math.min(130f, lw * 0.55f);
		float fx = lx + lw - fw;
		search.draw(c, tr, fx, y + 15f, fw, hover("set.search", fx, y + 15f, fw, 16f));
		hits.add(new Hit(fx, y + 15f, fw, 16f, search::focus));
		if (!search.query.equals(lastQuery)) {
			lastQuery = search.query;
			selected = -1;
			scroll.reset();
		}
		List<Option> list = options();
		listTop = y + 40f;
		listView = h - 74f;
		boolean volumes = category == 3 && !searching;
		float content = list.size() * ROW + (volumes ? VOLUMES.length * ROW : 0f);
		scroll.update(content, listView, dt);
		float ry = y + 42f - scroll.pos;
		boolean inList = my >= listTop && my < listTop + listView;
		c.enableScissor((int) Math.floor(lx - 5f), (int) Math.floor(listTop), (int) Math.ceil(lx + lw + 3f),
			(int) Math.ceil(listTop + listView));
		for (int i = 0; i < list.size(); i++) {
			Option o = list.get(i);
			float hv = hover("set.row." + category + "." + i, lx, ry, lw, inList ? ROW - 4f : 0f);
			float lit = Math.max(hv, i == selected ? 1f : 0f);
			// rows slide in one after another, and lift towards you under the mouse
			float in = PaneAnim.enabled()
				? PaneAnim.easeOut(PaneAnim.clamp01((System.currentTimeMillis() - categoryAt - i * 45L) / 260f)) : 1f;
			float slide = (1f - in) * 26f;
			PaneUi.alpha = open * in;
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(slide, 0f);
			boolean on = inList && mx >= lx && mx < lx + lw && my >= ry && my < ry + ROW - 4f;
			PaneUi.pushHover(c, "set.row." + category + "." + i, on || i == selected, lx, ry, lw, ROW - 4f);
			PaneUi.rrect(c, lx, ry, lw, ROW - 4f, 9f, 0xFF1A1D26);
			PaneUi.rrect(c, lx, ry, lw, ROW - 4f, 9f, PaneUi.fade(0x24FFFFFF, 0.35f + 0.65f * lit));
			PaneUi.text(c, tr, o.name(), lx + 9f, ry + 5f, PaneUi.TEXT, 0.95f, false, false);
			PaneUi.text(c, tr, o.info(), lx + 9f, ry + 18f, PaneUi.TEXT_DIM, 0.72f, false, false);
			PaneUi.toggle(c, "set." + o.name(), lx + lw - 32f, ry + 8.5f, o.get().getAsBoolean());
			PaneUi.popHover(c);
			c.getMatrices().popMatrix();
			PaneUi.alpha = open;
			clippedHit(lx, ry, lw, ROW - 4f, () -> flip(o));
			ry += ROW;
		}
		if (searching && list.isEmpty()) {
			PaneUi.text(c, tr, "Nothing found", lx + 4f, listTop + 8f, PaneUi.TEXT_DIM, 0.85f, false, false);
		}
		if (volumes) {
			for (int i = 0; i < VOLUMES.length; i++) {
				volume(c, tr, i, lx, ry + i * ROW, lw, accent, inList);
			}
		}
		c.disableScissor();
		float barX = lx + lw + 4f;
		scroll.bar(c, barX, listTop + 2f, listView - 4f, draggingBar);
		if (scroll.max > 0f) {
			hits.add(new Hit(barX - 4f, listTop, 11f, listView, () -> {
				draggingBar = true;
				barGrab = scroll.grab(my);
				scroll.drag(my, barGrab);
			}));
		}

		if (showPreview) {
			preview(c, tr, x + w - preview - 12f, y + 42f, preview, 100f, accent);
		}

		// ---- done
		float dx = x + w - 82f;
		float dy = y + h - 30f;
		float dh = hover("set.done", dx, dy, 70f, 20f);
		float dg = PaneAnim.spring("set.done.g", dh * 2f);
		PaneUi.rrect(c, dx - dg, dy - dg, 70f + 2 * dg, 20f + 2 * dg, 8f + dg, PaneRender.lerp(accent, 0xFFFFFFFF, 0.15f * dh));
		float tw = PaneUi.width(tr, "Done", 0.95f, true);
		PaneUi.text(c, tr, "Done", dx + 35f - tw / 2f, dy + 6f, 0xFFFFFFFF, 0.95f, true, false);
		hits.add(new Hit(dx, dy, 70f, 20f, this::close));

		// ---- reset all, with a second click to confirm
		boolean armed = System.currentTimeMillis() - resetAt < 3000L;
		float rx = dx - 82f;
		float rh = hover("set.reset", rx, dy, 74f, 20f);
		float rg = PaneAnim.spring("set.reset.g", rh * 2f);
		PaneUi.rrect(c, rx - rg, dy - rg, 74f + 2 * rg, 20f + 2 * rg, 8f + rg,
			armed ? PaneUi.RED : PaneUi.fade(0x30FFFFFF, 0.6f + 0.4f * rh));
		String reset = armed ? "Click again" : "Reset all";
		PaneUi.text(c, tr, reset, rx + 37f - PaneUi.width(tr, reset, 0.85f, false) / 2f, dy + 6.5f, PaneUi.TEXT, 0.85f,
			false, false);
		hits.add(new Hit(rx, dy, 74f, 20f, () -> {
			if (System.currentTimeMillis() - resetAt < 3000L) {
				resetAt = 0L;
				PaneConfig.resetAll();
			} else {
				resetAt = System.currentTimeMillis();
			}
		}));
		PaneUi.text(c, tr, "Changes are saved instantly", x + rail + 12f, dy + 7f, PaneUi.TEXT_FAINT, 0.75f, false, false);

		ripple(c, accent);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	/** One small, thin ring where you clicked. */
	private void ripple(DrawContext c, int accent) {
		float t = (System.currentTimeMillis() - rippleAt) / 240f;
		if (t >= 1f || !PaneAnim.enabled()) {
			return;
		}
		float out = PaneAnim.easeOut(t);
		PaneUi.circleRing(c, rippleX, rippleY, 2f + 6f * out, 1f, PaneUi.fade(accent, 0.6f * (1f - t)));
	}

	private float level(int which) {
		PaneConfig cfg = PaneConfig.get();
		return switch (which) {
			case 0 -> cfg.clickVolume;
			case 1 -> cfg.sliderVolume;
			default -> PaneMusic.muted() ? 0f : PaneMusic.volumeLevel();
		};
	}

	private void volume(DrawContext c, TextRenderer tr, int which, float x, float y, float w, int accent,
			boolean inList) {
		float level = level(which);
		float hv = hover("set.volume." + which, x, y, w, inList ? ROW - 4f : 0f);
		float lit = Math.max(hv, draggingVolume == which ? 1f : 0f);
		PaneUi.pushHover(c, "set.volume." + which, inList && mx >= x && mx < x + w && my >= y && my < y + ROW - 4f
			|| draggingVolume == which, x, y, w, ROW - 4f);
		PaneUi.rrect(c, x, y, w, ROW - 4f, 9f, 0xFF1A1D26);
		PaneUi.rrect(c, x, y, w, ROW - 4f, 9f, PaneUi.fade(0x24FFFFFF, 0.35f + 0.65f * lit));
		PaneUi.text(c, tr, VOLUMES[which], x + 9f, y + 5f, PaneUi.TEXT, 0.95f, false, false);
		String pct = Math.round(level * 100f) + "%";
		PaneUi.text(c, tr, pct, x + w - 9f - PaneUi.width(tr, pct, 0.8f, false), y + 6f,
			PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, lit), 0.8f, false, false);
		float bx = x + 9f;
		float bw = w - 18f;
		float th = 3f + 1.6f * lit;
		PaneUi.rrect(c, bx, y + 21.5f - th / 2f, bw, th, th / 2f, 0x2EFFFFFF);
		PaneUi.rrect(c, bx, y + 21.5f - th / 2f, Math.max(th, bw * level), th, th / 2f, accent);
		PaneUi.disc(c, bx + bw * level, y + 21.5f, 3.5f + 1.5f * lit, 0xFFFFFFFF);
		PaneUi.popHover(c);
		clippedHit(x, y + 14f, w, 15f, () -> {
			draggingVolume = which;
			volX = bx;
			volW = bw;
			slideVolume(mx);
		});
	}

	private void slideVolume(float at) {
		float level = PaneAnim.clamp01((at - volX) / volW);
		PaneConfig cfg = PaneConfig.get();
		switch (draggingVolume) {
			case 0 -> cfg.clickVolume = level;
			case 1 -> {
				cfg.sliderVolume = level;
				PaneSound.slide(level);
			}
			default -> {
				PaneMusic.setVolume(level);
				PaneSound.media(level);
			}
		}
	}

	/** Only the part inside the list can be clicked. */
	private void clippedHit(float x, float y, float w, float h, Runnable action) {
		float top = Math.max(y, listTop);
		float bottom = Math.min(y + h, listTop + listView);
		if (bottom > top) {
			hits.add(new Hit(x, top, w, bottom - top, action));
		}
	}

	/** Keeps the row picked with the keyboard in sight. */
	private void reveal() {
		if (selected < 0) {
			return;
		}
		float top = selected * ROW;
		if (top < scroll.target) {
			scroll.target = top;
		} else if (top + ROW > scroll.target + listView) {
			scroll.target = top + ROW - listView;
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		scroll.wheel(vertical);
		return true;
	}

	/** A miniature main menu that follows the switches, so you see what you change. */
	private void preview(DrawContext c, TextRenderer tr, float x, float y, float w, float h, int accent) {
		PaneConfig cfg = PaneConfig.get();
		boolean on = cfg.enabled && cfg.customTitle;
		boolean world = cfg.enabled && cfg.overlay;
		PaneUi.rrect(c, x, y, w, h, 9f, world ? 0xFF272C52 : 0xFF2B2B2B);
		if (world) {
			PaneUi.rrect(c, x + 6f, y + h - 30f, w - 12f, 24f, 8f, 0xFF4E5578);
			PaneUi.disc(c, x + 34f, y + h - 26f, 5f, 0xFFFF9A3C);
			PaneUi.iconPerson(c, x + w / 2f, y + 50f, 9f, 0xFFF2F4FA);
		}
		if (world && cfg.particles && cfg.animations) {
			double t = (System.currentTimeMillis() % 100_000L) / 1000.0;
			for (int i = 0; i < 14; i++) {
				float px = x + 6f + (i * 37f) % (w - 12f);
				float py = y + 18f + (float) ((t * 9.0 + i * 23.0) % (h - 26.0));
				PaneUi.disc(c, px, py, 0.9f, 0xAAFFFFFF);
			}
		}
		if (on) {
			PaneUi.glass(c, x + 6f, y + 6f, w - 12f, 11f, 4f);
			PaneUi.rrect(c, x + 12f, y + 13f, 18f, 1.5f, 0.7f, accent);
			PaneUi.rrect(c, x + 8f, y + 22f, 30f, 34f, 5f, 0xC0151821);
			PaneUi.rrect(c, x + w - 58f, y + h - 24f, 50f, 15f, 6f, cfg.themeButtons ? accent : 0xFF6E6E6E);
		} else {
			for (int i = 0; i < 3; i++) {
				PaneUi.rrect(c, x + 40f, y + 24f + i * 17f, w - 80f, 11f, 0f, 0xFF6E6E6E);
			}
		}
		String caption = on ? "Live preview" : world ? "Vanilla menu, Pane world" : "Vanilla main menu";
		PaneUi.text(c, tr, caption, x + (w - PaneUi.width(tr, caption, 0.75f, false)) / 2f, y + h + 6f,
			PaneUi.TEXT_FAINT, 0.75f, false, false);
	}

	private float hover(String id, float x, float y, float w, float h) {
		boolean hot = mx >= x && mx < x + w && my >= y && my < y + h;
		return PaneAnim.approach(id.intern(), hot ? 1f : 0f, 16f);
	}

	private void clickSound() {
		PaneSound.click(1.0f);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			mx = (float) click.x() / k;
			my = (float) click.y() / k;
			selected = -1;
			PaneSearch.blur();
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h()) {
					rippleX = mx;
					rippleY = my;
					rippleAt = System.currentTimeMillis();
					clickSound();
					h.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (draggingVolume >= 0) {
			slideVolume((float) click.x() / k);
			return true;
		}
		if (draggingBar) {
			scroll.drag((float) click.y() / k, barGrab);
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		draggingBar = false;
		if (draggingVolume >= 0) {
			// let go of the click volume: hear how loud it is now
			if (draggingVolume == 0) {
				PaneSound.click(1f);
			}
			draggingVolume = -1;
			PaneConfig.save();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (search.keyPressed(input)) {
			return true;
		}
		List<Option> list = options();
		if (list.isEmpty() && input.key() != GLFW.GLFW_KEY_TAB) {
			return super.keyPressed(input);
		}
		switch (input.key()) {
			case GLFW.GLFW_KEY_DOWN -> {
				selected = (selected + 1) % list.size();
				reveal();
			}
			case GLFW.GLFW_KEY_UP -> {
				selected = selected <= 0 ? list.size() - 1 : selected - 1;
				reveal();
			}
			case GLFW.GLFW_KEY_TAB -> pickCategory((category + 1) % CATEGORIES.length);
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> {
				if (selected >= 0 && selected < list.size()) {
					clickSound();
					flip(list.get(selected));
				}
			}
			default -> {
				return super.keyPressed(input);
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharInput input) {
		return search.charTyped(input) || super.charTyped(input);
	}

	@Override
	public void close() {
		PaneSearch.blur();
		this.client.setScreen(parent);
	}
}
