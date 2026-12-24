package nl.coolmenu;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * The full screen player: the cover for audio, or a live picture of the window that plays for video.
 * The controls appear when the mouse moves and fade away again.
 */
final class CoolMediaScreen extends Screen {
	private static final Identifier COVER = Identifier.of("coolmenu", "media/big_cover");
	private static final Identifier FRAME = Identifier.of("coolmenu", "media/frame");

	private record Hit(float x, float y, float w, float h, Runnable run) {
	}

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private float k = 1f, vw, vh, mx, my;
	private long movedAt = System.currentTimeMillis();
	private long openedAt = System.currentTimeMillis();
	private float lastX = -1f, lastY = -1f;
	private float ui = 1f;

	private String coverSource = "";
	private int coverW, coverH;
	private String frameSource = "";
	private volatile boolean loadingFrame;
	private int frameW, frameH;

	/** Null: decided by the shape of the cover (wide pictures are usually videos). */
	private Boolean video;
	private float zoom = 1f, panX, panY;

	private enum Drag { NONE, SEEK, VOLUME, PAN }

	private Drag drag = Drag.NONE;
	private float barX, barW = 1f, volX, volW = 1f, scrub;

	CoolMediaScreen(Screen parent) {
		super(Text.literal("CoolMenu player"));
		this.parent = parent;
	}

	@Override
	public void close() {
		this.client.setScreen(parent);
	}

	@Override
	public void removed() {
		CoolMedia.video(false);
	}

	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
	}

	private CoolMedia.Now media() {
		return CoolConfig.get().menuMusicOnly ? null : CoolMedia.current();
	}

	private boolean wantsVideo(CoolMedia.Now now) {
		if (now == null || !CoolMedia.canShowVideo()) {
			return false;
		}
		return video != null ? video : coverH > 0 && coverW / (float) coverH > 1.4f;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		k = Math.max(0.5f, Math.min(1.4f, Math.min(this.width / 480f, this.height / 270f)));
		vw = this.width / k;
		vh = this.height / k;
		mx = mouseX / k;
		my = mouseY / k;
		long time = System.currentTimeMillis();
		if (Math.abs(mx - lastX) > 0.5f || Math.abs(my - lastY) > 0.5f) {
			if (lastX >= 0f) {
				movedAt = time;
			}
			lastX = mx;
			lastY = my;
		}
		CoolUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		hits.clear();

		CoolMedia.Now now = media();
		loadCover(now == null ? "" : now.art());
		boolean wantVideo = wantsVideo(now);
		CoolMedia.video(wantVideo);
		if (wantVideo) {
			loadFrame(CoolMedia.frame());
		}

		float open = CoolAnim.enabled() ? CoolAnim.clamp01((time - openedAt) / 280f) : 1f;
		float eased = 1f - (1f - open) * (1f - open) * (1f - open);
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		CoolUi.alpha = eased;
		CoolUi.rrect(c, 0, 0, vw, vh, 0f, 0xFF07080E);

		if (wantVideo && frameW > 0) {
			float fit = Math.min(vw / frameW, vh / frameH) * zoom * (0.94f + 0.06f * eased);
			picture(c, FRAME, frameW, frameH, vw / 2f + panX, vh / 2f + panY, fit);
		} else {
			// a large, faint copy of the cover behind the sharp one
			if (coverW > 0) {
				CoolUi.alpha = 0.16f * eased;
				picture(c, COVER, coverW, coverH, vw / 2f, vh / 2f, Math.max(vw / coverW, vh / coverH) * 1.1f);
				CoolUi.alpha = eased;
			}
			float size = Math.min(vw * 0.6f, vh * 0.56f) * (0.85f + 0.15f * eased);
			float cy = vh * 0.43f;
			CoolUi.rrect(c, vw / 2f - size / 2f - 4f, cy - size / 2f - 4f, size + 8f, size + 8f, 10f, 0x60000000);
			if (coverW > 0) {
				picture(c, COVER, coverW, coverH, vw / 2f, cy, Math.min(size / coverW, size / coverH));
			} else {
				int accent = CoolUi.accent();
				CoolUi.disc(c, vw / 2f, cy, size / 2f, CoolRender.lerp(accent, 0xFF000000, 0.6f));
				for (int i = 1; i < 4; i++) {
					CoolUi.circleRing(c, vw / 2f, cy, size / 2f - i * size * 0.07f, 1f / CoolUi.px, 0x30FFFFFF);
				}
				CoolUi.disc(c, vw / 2f, cy, size * 0.16f, accent);
				CoolUi.iconNote(c, vw / 2f, cy, 0xFFFFFFFF);
			}
			if (wantVideo) {
				centered(c, "Waiting for the picture. Keep the player window open, not minimised.", vh * 0.75f,
					CoolUi.TEXT_DIM, 0.85f, false);
			}
		}

		// controls: shown while the mouse moves, while it rests on them, or while dragging
		boolean awake = time - movedAt < 2500L || drag != Drag.NONE || my > vh - 66f || my < 30f;
		ui = CoolAnim.approach("cm.player.ui", awake ? 1f : 0f, 10f);
		if (ui > 0.02f) {
			controls(c, now, eased * ui);
		}
		c.getMatrices().popMatrix();
		CoolUi.alpha = 1f;
	}

	private void controls(DrawContext c, CoolMedia.Now now, float alpha) {
		boolean pc = now != null;
		boolean live = ui > 0.4f;
		CoolUi.alpha = alpha;
		float slide = (1f - ui) * 12f;

		button(c, vw - 34f, 10f - slide, 24f, live, this::close, (x, y, col) -> {
			CoolUi.line(c, x - 4f, y - 4f, x + 4f, y + 4f, 1.4f, col);
			CoolUi.line(c, x + 4f, y - 4f, x - 4f, y + 4f, 1.4f, col);
		});
		if (pc && CoolMedia.canShowVideo()) {
			boolean on = wantsVideo(now);
			float hv = hit(10f, 12f - slide, 64f, 18f, live, () -> {
				video = !on;
				zoom = 1f;
				panX = panY = 0f;
			});
			CoolUi.glass(c, 10f, 12f - slide, 64f, 18f, 9f, CoolUi.fade(on ? 0xFF000000 | CoolUi.accent() : 0xFF151821,
				0.75f + 0.25f * hv), 0x30FFFFFF);
			centeredAt(c, on ? "Video" : "Cover", 42f, 17f - slide, CoolUi.TEXT, 0.85f, false);
		}

		float w = Math.min(440f, vw - 20f);
		float x = (vw - w) / 2f;
		float y = vh - 66f + slide;
		CoolUi.glass(c, x, y, w, 56f, 14f, 0xE60F1117, 0x2EFFFFFF);

		String title = pc ? now.title() : CoolMusic.title();
		String artist = pc ? (now.artist().isEmpty() ? now.app() : now.artist()) : CoolMusic.artist();
		float side = w / 2f - 62f;
		CoolUi.text(c, textRenderer, fit(title, side, 1f), x + 12f, y + 10f, CoolUi.TEXT, 1f, true, false);
		CoolUi.text(c, textRenderer, fit(artist, side, 0.8f), x + 12f, y + 23f, CoolUi.TEXT_DIM, 0.8f, false, false);

		float cx = x + w / 2f;
		button(c, cx - 40f, y + 7f, 22f, live, () -> {
			if (media() != null) {
				CoolMedia.previous();
			} else {
				CoolMusic.skip(-1);
			}
		}, (bx, by, col) -> CoolUi.iconSkip(c, bx, by, true, col));
		button(c, cx + 18f, y + 7f, 22f, live, () -> {
			if (media() != null) {
				CoolMedia.next();
			} else {
				CoolMusic.skip(1);
			}
		}, (bx, by, col) -> CoolUi.iconSkip(c, bx, by, false, col));
		float ph = hit(cx - 13f, y + 5f, 26f, 26f, live, this::playPause);
		CoolUi.disc(c, cx, y + 18f, 12f + ph, 0xFFF1F3F9);
		if (pc ? now.playing() : CoolMusic.playing()) {
			CoolUi.iconPause(c, cx, y + 18f, 0xFF14161C);
		} else {
			CoolUi.iconPlay(c, cx, y + 18f, 0xFF14161C);
		}

		volX = x + w - 90f;
		volW = 74f;
		float level = pc ? Math.max(0f, now.volume()) : (CoolMusic.muted() ? 0f : CoolMusic.volumeLevel());
		CoolUi.iconSpeaker(c, volX - 14f, y + 18f, level <= 0.001f, CoolUi.TEXT_DIM);
		bar(c, volX, y + 18f, volW, level, live, () -> {
			drag = Drag.VOLUME;
			setVolume((mx - volX) / volW);
		});

		float length = pc ? now.length() : CoolMusic.length();
		float position = pc ? now.position() : CoolMusic.position();
		float frac = drag == Drag.SEEK ? scrub : (length > 0f ? CoolAnim.clamp01(position / length) : 0f);
		barX = x + 46f;
		barW = w - 92f;
		CoolUi.text(c, textRenderer, clock(frac * length), x + 12f, y + 41f, CoolUi.TEXT_DIM, 0.75f, false, false);
		String total = clock(length);
		CoolUi.text(c, textRenderer, total, x + w - 12f - CoolUi.width(textRenderer, total, 0.75f, false), y + 41f,
			CoolUi.TEXT_DIM, 0.75f, false, false);
		bar(c, barX, y + 44.5f, barW, frac, live, () -> {
			drag = Drag.SEEK;
			scrub = CoolAnim.clamp01((mx - barX) / barW);
		});
		CoolUi.alpha = 1f;
	}

	private interface Icon {
		void paint(float cx, float cy, int color);
	}

	private void button(DrawContext c, float x, float y, float size, boolean live, Runnable run, Icon icon) {
		float hv = hit(x, y, size, size, live, run);
		CoolUi.disc(c, x + size / 2f, y + size / 2f, size / 2f, CoolUi.fade(0x40FFFFFF, hv));
		icon.paint(x + size / 2f, y + size / 2f, CoolRender.lerp(CoolUi.TEXT_DIM, CoolUi.TEXT, hv));
	}

	private void bar(DrawContext c, float x, float mid, float w, float frac, boolean live, Runnable press) {
		float hv = hit(x - 4f, mid - 6f, w + 8f, 12f, live, press);
		float th = 3f + 1.5f * hv;
		CoolUi.rrect(c, x, mid - th / 2f, w, th, th / 2f, 0x2EFFFFFF);
		CoolUi.rrect(c, x, mid - th / 2f, Math.max(th, w * frac), th, th / 2f, CoolUi.accent());
		CoolUi.disc(c, x + w * frac, mid, 2.5f + 1.5f * hv, 0xFFFFFFFF);
	}

	private float hit(float x, float y, float w, float h, boolean live, Runnable run) {
		boolean over = live && mx >= x && mx < x + w && my >= y && my < y + h;
		if (live) {
			hits.add(new Hit(x, y, w, h, run));
		}
		return CoolAnim.approach(("cm.player." + (int) x + "." + (int) w).intern(), over ? 1f : 0f, 16f);
	}

	private void picture(DrawContext c, Identifier id, int w, int h, float cx, float cy, float scale) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx - w * scale / 2f, cy - h * scale / 2f);
		c.getMatrices().scale(scale, scale);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, w, h, w, h, CoolUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
	}

	private void centered(DrawContext c, String s, float y, int color, float scale, boolean bold) {
		centeredAt(c, s, vw / 2f, y, color, scale, bold);
	}

	private void centeredAt(DrawContext c, String s, float x, float y, int color, float scale, boolean bold) {
		CoolUi.text(c, textRenderer, s, x - CoolUi.width(textRenderer, s, scale, bold) / 2f, y, color, scale, bold, false);
	}

	private String fit(String s, float max, float scale) {
		if (CoolUi.width(textRenderer, s, scale, false) <= max) {
			return s;
		}
		int end = s.length();
		while (end > 0 && CoolUi.width(textRenderer, s.substring(0, end) + "...", scale, false) > max) {
			end--;
		}
		return s.substring(0, end) + "...";
	}

	private static String clock(float seconds) {
		int s = (int) seconds;
		return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
	}

	// ------------------------------------------------------------------ pictures
	private void loadCover(String source) {
		if (source.equals(coverSource)) {
			return;
		}
		coverSource = source;
		coverW = coverH = 0;
		if (source.isEmpty()) {
			return;
		}
		read(source, 1024, image -> {
			if (image != null && source.equals(coverSource)) {
				coverW = image.getWidth();
				coverH = image.getHeight();
				this.client.getTextureManager().registerTexture(COVER, new NativeImageBackedTexture(COVER::toString, image));
			} else if (image != null) {
				image.close();
			}
		});
	}

	private void loadFrame(String source) {
		if (loadingFrame || source.isEmpty() || source.equals(frameSource)) {
			return;
		}
		frameSource = source;
		loadingFrame = true;
		// the path carries "?number" so that a reused file name still counts as a new picture
		read(source.substring(0, source.lastIndexOf('?')), 1280, image -> {
			loadingFrame = false;
			if (image != null) {
				frameW = image.getWidth();
				frameH = image.getHeight();
				this.client.getTextureManager().registerTexture(FRAME, new NativeImageBackedTexture(FRAME::toString, image));
			}
		});
	}

	/** Reads a picture in the background and hands it to the render thread (null when it cannot be read). */
	private void read(String source, int maxWidth, java.util.function.Consumer<NativeImage> done) {
		Thread t = new Thread(() -> {
			NativeImage out = null;
			try {
				BufferedImage in = source.startsWith("http") || source.startsWith("file:")
					? ImageIO.read(URI.create(source).toURL()) : ImageIO.read(new File(source));
				if (in != null) {
					int w = Math.min(maxWidth, in.getWidth());
					int h = Math.max(1, in.getHeight() * w / in.getWidth());
					BufferedImage sized = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
					java.awt.Graphics2D g = sized.createGraphics();
					g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
						java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					g.drawImage(in, 0, 0, w, h, null);
					g.dispose();
					int[] px = sized.getRGB(0, 0, w, h, null, 0, w);
					out = new NativeImage(w, h, false);
					for (int y = 0; y < h; y++) {
						for (int x = 0; x < w; x++) {
							out.setColorArgb(x, y, px[y * w + x]);
						}
					}
				}
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not load picture: " + e);
			}
			NativeImage result = out;
			this.client.execute(() -> done.accept(result));
		}, "CoolMenu player picture");
		t.setDaemon(true);
		t.start();
	}

	// ------------------------------------------------------------------ input
	private void playPause() {
		if (media() != null) {
			CoolMedia.toggle();
		} else {
			CoolMusic.toggle();
		}
	}

	private void setVolume(float v) {
		if (media() != null) {
			CoolMedia.volume(CoolAnim.clamp01(v));
		} else {
			CoolMusic.setVolume(v);
		}
	}

	private void seek(float fraction) {
		CoolMedia.Now now = media();
		if (now != null) {
			CoolMedia.seek(fraction * now.length());
		} else {
			CoolMusic.seek(fraction);
		}
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		mx = (float) click.x() / k;
		my = (float) click.y() / k;
		movedAt = System.currentTimeMillis();
		if (click.button() == 0) {
			for (int i = hits.size() - 1; i >= 0; i--) {
				Hit h = hits.get(i);
				if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h()) {
					h.run().run();
					return true;
				}
			}
			drag = Drag.PAN;
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		float x = (float) click.x() / k;
		movedAt = System.currentTimeMillis();
		switch (drag) {
			case SEEK -> scrub = CoolAnim.clamp01((x - barX) / barW);
			case VOLUME -> setVolume((x - volX) / volW);
			case PAN -> {
				if (zoom > 1f) {
					panX += (float) deltaX / k;
					panY += (float) deltaY / k;
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (drag == Drag.SEEK) {
			seek(scrub);
		} else if (drag == Drag.VOLUME) {
			CoolConfig.save();
		}
		drag = Drag.NONE;
		return true;
	}

	/** Scroll to zoom in on the video part of the window, then drag to move it. */
	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		zoom = Math.max(1f, Math.min(4f, zoom + (float) vertical * 0.1f));
		if (zoom == 1f) {
			panX = panY = 0f;
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == 32) { // space
			playPause();
			movedAt = System.currentTimeMillis();
			return true;
		}
		if (input.key() == 262 || input.key() == 263) { // right, left: 10 seconds
			CoolMedia.Now now = media();
			float length = now != null ? now.length() : CoolMusic.length();
			if (length > 0f) {
				float position = now != null ? now.position() : CoolMusic.position();
				seek(CoolAnim.clamp01((position + (input.key() == 262 ? 10f : -10f)) / length));
			}
			movedAt = System.currentTimeMillis();
			return true;
		}
		return super.keyPressed(input);
	}
}
