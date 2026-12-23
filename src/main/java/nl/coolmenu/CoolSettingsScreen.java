package nl.coolmenu;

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
 * CoolMenu settings: categories and accent colour on the left, switches in the middle and a small
 * live preview of the main menu on the right.
 */
public class CoolSettingsScreen extends Screen {
	private record Option(String name, String info, BooleanSupplier get, Consumer<Boolean> set) {
	}

	private record Hit(float x, float y, float w, float h, Runnable action) {
	}

	private static final String[] CATEGORIES = {"General", "Interface", "Motion", "Sound"};
	private static final float ROW = 34f;

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private int category;
	/** Row picked with the keyboard, -1 while the mouse is used. */
	private int selected = -1;
	private boolean draggingVolume;
	private float volX;
	private float volW = 1f;
	private float k = 1f;
	private float mx;
	private float my;

	public CoolSettingsScreen(Screen parent) {
		super(Text.literal("CoolMenu Settings"));
		this.parent = parent;
	}

	private List<Option> options() {
		CoolConfig c = CoolConfig.get();
		return switch (category) {
			case 0 -> List.of(
				new Option("CoolMenu", "The whole theme", () -> c.enabled, v -> c.enabled = v),
				new Option("Custom main menu", "The village title screen", () -> c.customTitle, v -> c.customTitle = v),
				new Option("Custom font", "Poppins instead of pixels", () -> c.customFont, v -> c.customFont = v),
				new Option("Pack-proof", "Resource packs can't restyle it", () -> c.packProof, v -> c.packProof = v));
			case 1 -> List.of(
				new Option("Buttons", "Rounded glass buttons", () -> c.themeButtons, v -> c.themeButtons = v),
				new Option("Fields & checkboxes", "Text fields and tick boxes", () -> c.themeInputs, v -> c.themeInputs = v),
				new Option("Background", "The village behind menus", () -> c.overlay, v -> c.overlay = v),
				new Option("In-game GUI", "Inventories and containers", () -> c.themedGuis, v -> c.themedGuis = v));
			case 2 -> List.of(
				new Option("Animations", "Slides, fades and hovers", () -> c.animations, v -> c.animations = v),
				new Option("Glow animation", "Moving light on edges", () -> c.glowAnimation, v -> c.glowAnimation = v),
				new Option("Particles", "Snow and floating dots", () -> c.particles, v -> c.particles = v));
			default -> List.of(
				new Option("Menu music only", "Ignore media playing on your PC", () -> c.menuMusicOnly,
					v -> c.menuMusicOnly = v));
		};
	}

	private void flip(Option o) {
		o.set().accept(!o.get().getAsBoolean());
		CoolConfig.save();
	}

	private void pickCategory(int i) {
		category = i;
		selected = -1;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		k = Math.max(0.4f, Math.min(1f, Math.min(this.width / 500f, this.height / 270f)));
		float vw = this.width / k;
		float vh = this.height / k;
		mx = mouseX / k;
		my = mouseY / k;
		hits.clear();
		TextRenderer tr = this.textRenderer;
		CoolUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		float open = CoolAnim.openProgress(0f, 320f);
		CoolUi.alpha = open;
		int accent = CoolUi.accent();

		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);

		float w = Math.min(vw - 20f, 560f);
		float h = Math.min(vh - 20f, 262f);
		float x = (vw - w) / 2f;
		float y = (vh - h) / 2f + (1f - open) * 12f;
		CoolUi.glass(c, x, y, w, h, 14f, 0xEE12141B, 0x30FFFFFF);

		// ---- left rail
		float rail = 116f;
		CoolUi.text(c, tr, "Settings", x + 16f, y + 16f, CoolUi.TEXT, 1.35f, true, false);
		for (int i = 0; i < CATEGORIES.length; i++) {
			final int index = i;
			float ry = y + 46f + i * 24f;
			float hv = hover("set.cat." + i, x + 8f, ry, rail - 16f, 21f);
			if (i == category) {
				CoolUi.rrect(c, x + 8f, ry, rail - 16f, 21f, 7f, CoolUi.fade(accent, 0.28f));
				CoolUi.rrect(c, x + 8f, ry + 5f, 2.5f, 11f, 1.2f, accent);
			} else {
				CoolUi.rrect(c, x + 8f, ry, rail - 16f, 21f, 7f, CoolUi.fade(0x26FFFFFF, hv));
			}
			CoolUi.text(c, tr, CATEGORIES[i], x + 18f, ry + 6f,
				i == category ? CoolUi.TEXT : CoolUi.TEXT_DIM, 1f, false, false);
			hits.add(new Hit(x + 8f, ry, rail - 16f, 21f, () -> pickCategory(index)));
		}

		CoolConfig cfg = CoolConfig.get();
		CoolUi.text(c, tr, "Accent: " + CoolConfig.ACCENT_NAMES[cfg.accent], x + 16f, y + h - 40f,
			CoolUi.TEXT_DIM, 0.85f, false, false);
		for (int i = 0; i < CoolConfig.ACCENTS.length; i++) {
			final int index = i;
			float cx = x + 22f + i * 19f;
			float cy = y + h - 19f;
			float hv = hover("set.accent." + i, cx - 8f, cy - 8f, 16f, 16f);
			if (i == cfg.accent) {
				CoolUi.circleRing(c, cx, cy, 8.5f, 1.2f, 0xFFFFFFFF);
			}
			CoolUi.disc(c, cx, cy, 5.5f + hv, 0xFF000000 | CoolConfig.ACCENTS[i]);
			hits.add(new Hit(cx - 9f, cy - 9f, 18f, 18f, () -> {
				cfg.accent = index;
				CoolConfig.save();
			}));
		}
		CoolUi.rrect(c, x + rail, y + 12f, 1f / CoolUi.px, h - 24f, 0f, 0x22FFFFFF);

		// ---- switches
		boolean showPreview = w >= 440f;
		float preview = showPreview ? 150f : 0f;
		float lx = x + rail + 12f;
		float lw = w - rail - 24f - (showPreview ? preview + 10f : 0f);
		CoolUi.text(c, tr, CATEGORIES[category], lx, y + 18f, CoolUi.TEXT, 1.15f, true, false);
		List<Option> list = options();
		float ry = y + 42f;
		for (int i = 0; i < list.size(); i++) {
			Option o = list.get(i);
			float hv = hover("set.row." + category + "." + i, lx, ry, lw, ROW - 4f);
			float lit = Math.max(hv, i == selected ? 1f : 0f);
			CoolUi.rrect(c, lx, ry, lw, ROW - 4f, 8f, CoolUi.fade(0x24FFFFFF, 0.35f + 0.65f * lit));
			CoolUi.text(c, tr, o.name(), lx + 9f, ry + 5f, CoolUi.TEXT, 0.95f, false, false);
			CoolUi.text(c, tr, o.info(), lx + 9f, ry + 18f, CoolUi.TEXT_DIM, 0.72f, false, false);
			toggle(c, "set.sw." + category + "." + i, lx + lw - 32f, ry + 8.5f, o.get().getAsBoolean(), accent);
			hits.add(new Hit(lx, ry, lw, ROW - 4f, () -> flip(o)));
			ry += ROW;
		}
		if (category == 3) {
			volume(c, tr, lx, ry, lw, accent);
		}

		if (showPreview) {
			preview(c, tr, x + w - preview - 12f, y + 42f, preview, 100f, accent);
		}

		// ---- done
		float dx = x + w - 82f;
		float dy = y + h - 30f;
		float dh = hover("set.done", dx, dy, 70f, 20f);
		CoolUi.rrect(c, dx, dy, 70f, 20f, 8f, CoolRender.lerp(accent, 0xFFFFFFFF, 0.15f * dh));
		float tw = CoolUi.width(tr, "Done", 0.95f, true);
		CoolUi.text(c, tr, "Done", dx + 35f - tw / 2f, dy + 6f, 0xFFFFFFFF, 0.95f, true, false);
		hits.add(new Hit(dx, dy, 70f, 20f, this::close));
		CoolUi.text(c, tr, "Changes are saved instantly", x + rail + 12f, dy + 7f, CoolUi.TEXT_FAINT, 0.75f, false, false);

		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
	}

	private void toggle(DrawContext c, String id, float x, float y, boolean on, int accent) {
		float p = CoolAnim.approach(id.intern(), on ? 1f : 0f, 16f);
		CoolUi.rrect(c, x, y, 24f, 13f, 6.5f, CoolRender.lerp(0xFF3A4052, accent, p));
		CoolUi.disc(c, x + 6.5f + 11f * p, y + 6.5f, 4.8f, 0xFFFFFFFF);
	}

	private void volume(DrawContext c, TextRenderer tr, float x, float y, float w, int accent) {
		float level = CoolMusic.muted() ? 0f : CoolMusic.volumeLevel();
		CoolUi.rrect(c, x, y, w, ROW - 4f, 8f, CoolUi.fade(0x24FFFFFF, 0.35f));
		CoolUi.text(c, tr, "Menu music volume", x + 9f, y + 5f, CoolUi.TEXT, 0.95f, false, false);
		String pct = Math.round(level * 100f) + "%";
		CoolUi.text(c, tr, pct, x + w - 9f - CoolUi.width(tr, pct, 0.8f, false), y + 6f, CoolUi.TEXT_DIM, 0.8f, false, false);
		volX = x + 9f;
		volW = w - 18f;
		CoolUi.rrect(c, volX, y + 20f, volW, 3f, 1.5f, 0x2EFFFFFF);
		CoolUi.rrect(c, volX, y + 20f, Math.max(3f, volW * level), 3f, 1.5f, accent);
		CoolUi.disc(c, volX + volW * level, y + 21.5f, 3.5f, 0xFFFFFFFF);
		hits.add(new Hit(x, y + 15f, w, 13f, () -> {
			draggingVolume = true;
			CoolMusic.setVolume(CoolAnim.clamp01((mx - volX) / volW));
		}));
	}

	/** A miniature main menu that follows the switches, so you see what you change. */
	private void preview(DrawContext c, TextRenderer tr, float x, float y, float w, float h, int accent) {
		CoolConfig cfg = CoolConfig.get();
		boolean on = cfg.enabled && cfg.customTitle;
		CoolUi.rrect(c, x, y, w, h, 9f, on && cfg.overlay ? 0xFF272C52 : 0xFF2B2B2B);
		if (on && cfg.overlay) {
			CoolUi.rrect(c, x + 6f, y + h - 30f, w - 12f, 24f, 8f, 0xFF4E5578);
			CoolUi.disc(c, x + 34f, y + h - 26f, 5f, 0xFFFF9A3C);
		}
		if (on && cfg.particles && cfg.animations) {
			double t = (System.currentTimeMillis() % 100_000L) / 1000.0;
			for (int i = 0; i < 14; i++) {
				float px = x + 6f + (i * 37f) % (w - 12f);
				float py = y + 18f + (float) ((t * 9.0 + i * 23.0) % (h - 26.0));
				CoolUi.disc(c, px, py, 0.9f, 0xAAFFFFFF);
			}
		}
		if (on) {
			CoolUi.glass(c, x + 6f, y + 6f, w - 12f, 11f, 4f);
			CoolUi.rrect(c, x + 12f, y + 13f, 18f, 1.5f, 0.7f, accent);
			CoolUi.iconPerson(c, x + w / 2f, y + 46f, 9f, 0xFFF2F4FA);
			CoolUi.rrect(c, x + w - 58f, y + h - 24f, 50f, 15f, 6f, cfg.themeButtons ? accent : 0xFF6E6E6E);
		} else {
			for (int i = 0; i < 3; i++) {
				CoolUi.rrect(c, x + 30f, y + 30f + i * 17f, w - 60f, 12f, 0f, 0xFF6E6E6E);
			}
		}
		String caption = on ? "Live preview" : "Vanilla main menu";
		CoolUi.text(c, tr, caption, x + (w - CoolUi.width(tr, caption, 0.75f, false)) / 2f, y + h + 6f,
			CoolUi.TEXT_FAINT, 0.75f, false, false);
	}

	private float hover(String id, float x, float y, float w, float h) {
		boolean hot = mx >= x && mx < x + w && my >= y && my < y + h;
		return CoolAnim.approach(id.intern(), hot ? 1f : 0f, 16f);
	}

	private void clickSound() {
		this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (click.button() == 0) {
			mx = (float) click.x() / k;
			my = (float) click.y() / k;
			selected = -1;
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h()) {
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
		if (draggingVolume) {
			CoolMusic.setVolume(CoolAnim.clamp01(((float) click.x() / k - volX) / volW));
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (draggingVolume) {
			draggingVolume = false;
			CoolConfig.save();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		List<Option> list = options();
		switch (input.key()) {
			case GLFW.GLFW_KEY_DOWN -> selected = (selected + 1) % list.size();
			case GLFW.GLFW_KEY_UP -> selected = selected <= 0 ? list.size() - 1 : selected - 1;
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
	public void close() {
		this.client.setScreen(parent);
	}
}
