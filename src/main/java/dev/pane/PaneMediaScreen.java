package dev.pane;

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
 * The full screen player: the cover for audio, or a the video in Pane's own player.
 * The controls appear when the mouse moves and fade away again.
 */
final class PaneMediaScreen extends Screen {
	private static final Identifier COVER = Identifier.of("pane", "media/big_cover");
	private final PaneVideo player = new PaneVideo();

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
	/** Null: decided by the shape of the cover (wide pictures are usually videos). */
	private Boolean video;

	private enum Drag { NONE, SEEK, VOLUME }

	private Drag drag = Drag.NONE;
	private float barX, barW = 1f, volX, volW = 1f, scrub;

	PaneMediaScreen(Screen parent) {
		super(Text.literal("Pane player"));
		this.parent = parent;
	}

	@Override
	public void close() {
		this.client.setScreen(parent);
	}

	@Override
	public void removed() {
		player.stop();
	}

	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
	}

	private PaneMedia.Now media() {
		return PaneConfig.get().menuMusicOnly ? null : PaneMedia.current();
	}

	private boolean wantsVideo(PaneMedia.Now now) {
		if (!PaneVideo.possible(now)) {
			return false;
		}
		return video != null ? video : coverH > 0 && coverW / (float) coverH > 1.4f;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		k = Math.max(0.45f, Math.min(1f, Math.min(this.width / 620f, this.height / 350f)));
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
		PaneUi.px = (float) this.client.getWindow().getScaleFactor() * k;
		hits.clear();

		PaneMedia.Now now = media();
		loadCover(now == null ? PaneMusic.cover() : now.art());
		boolean wantVideo = wantsVideo(now);
		boolean picture = false;
		if (wantVideo) {
			picture = player.update(now);
		} else {
			player.stop();
		}

		float open = PaneAnim.enabled() ? PaneAnim.clamp01((time - openedAt) / 280f) : 1f;
		float eased = 1f - (1f - open) * (1f - open) * (1f - open);
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		PaneUi.alpha = eased;
		PaneUi.rrect(c, 0, 0, vw, vh, 0f, 0xFF07080E);

		if (picture) {
			float fit = Math.min(vw / PaneVideo.W, vh / PaneVideo.H) * (0.94f + 0.06f * eased);
			picture(c, PaneVideo.ID, PaneVideo.W, PaneVideo.H, vw / 2f, vh / 2f, fit);
		} else {
			// a large, faint copy of the cover behind the sharp one
			if (coverW > 0) {
				PaneUi.alpha = 0.16f * eased;
				picture(c, COVER, coverW, coverH, vw / 2f, vh / 2f, Math.max(vw / coverW, vh / coverH) * 1.1f);
				PaneUi.alpha = eased;
			}
			float size = Math.min(vw * 0.6f, vh * 0.56f) * (0.85f + 0.15f * eased);
			float cy = vh * 0.43f;
			PaneUi.rrect(c, vw / 2f - size / 2f - 4f, cy - size / 2f - 4f, size + 8f, size + 8f, 10f, 0x60000000);
			if (coverW > 0) {
				picture(c, COVER, coverW, coverH, vw / 2f, cy, Math.min(size / coverW, size / coverH));
			} else {
				int accent = PaneUi.accent();
				PaneUi.disc(c, vw / 2f, cy, size / 2f, PaneRender.lerp(accent, 0xFF000000, 0.6f));
				for (int i = 1; i < 4; i++) {
					PaneUi.circleRing(c, vw / 2f, cy, size / 2f - i * size * 0.07f, 1f / PaneUi.px, 0x30FFFFFF);
				}
				PaneUi.disc(c, vw / 2f, cy, size * 0.16f, accent);
				PaneUi.iconNote(c, vw / 2f, cy, 0xFFFFFFFF);
			}
			if (wantVideo) {
				status(c);
			}
		}

		// controls: shown while the mouse moves, while it rests on them, or while dragging
		boolean awake = time - movedAt < 2500L || drag != Drag.NONE || my > vh - 54f || my < 30f;
		ui = PaneAnim.approach("pane.player.ui", awake ? 1f : 0f, 10f);
		if (ui > 0.02f) {
			controls(c, now, eased * ui);
		}
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	/** Why there is no video yet. */
	private void status(DrawContext c) {
		float y = vh * 0.74f;
		switch (player.state()) {
			case NO_TOOLS -> {
				centered(c, "Video needs yt-dlp. Run this once in Terminal, then restart Minecraft and the launcher:", y,
					PaneUi.TEXT, 0.85f, false);
				float w = PaneUi.width(textRenderer, PaneVideo.INSTALL, 0.85f, false) + 24f;
				float hv = hit((vw - w) / 2f, y + 12f, w, 16f, true,
					() -> this.client.keyboard.setClipboard(PaneVideo.INSTALL));
				PaneUi.rrect(c, (vw - w) / 2f, y + 12f, w, 16f, 8f, PaneUi.fade(0x50FFFFFF, 0.5f + 0.5f * hv));
				centered(c, PaneVideo.INSTALL, y + 16f, PaneUi.TEXT, 0.85f, false);
				centered(c, "Click to copy", y + 32f, PaneUi.TEXT_DIM, 0.75f, false);
			}
			case NOT_FOUND -> centered(c, "No matching video found on YouTube. Updating yt-dlp may help.", y,
				PaneUi.TEXT_DIM, 0.85f, false);
			default -> centered(c, "Loading the video...", y, PaneUi.TEXT_DIM, 0.85f, false);
		}
	}

	private void controls(DrawContext c, PaneMedia.Now now, float alpha) {
		boolean pc = now != null;
		boolean live = ui > 0.4f;
		PaneUi.alpha = alpha;
		float slide = (1f - ui) * 12f;

		// its own dark disc and rim, so it stands out on bright pictures too
		PaneUi.disc(c, vw - 20f, 20f - slide, 11f, 0xE6151821);
		PaneUi.circleRing(c, vw - 20f, 20f - slide, 11f, 1.2f / PaneUi.px, 0x90FFFFFF);
		button(c, vw - 31f, 9f - slide, 22f, live, this::close, (x, y, col) -> {
			PaneUi.line(c, x - 3.5f, y - 3.5f, x + 3.5f, y + 3.5f, 1.5f, PaneUi.TEXT);
			PaneUi.line(c, x + 3.5f, y - 3.5f, x - 3.5f, y + 3.5f, 1.5f, PaneUi.TEXT);
		});
		if (PaneVideo.possible(now)) {
			boolean on = wantsVideo(now);
			float hv = hit(10f, 12f - slide, 64f, 18f, live, () -> {
				video = !on;
			});
			PaneUi.glass(c, 10f, 12f - slide, 64f, 18f, 9f, PaneUi.fade(on ? 0xFF000000 | PaneUi.accent() : 0xFF151821,
				0.75f + 0.25f * hv), 0x30FFFFFF);
			centeredAt(c, on ? "Video" : "Cover", 42f, 17f - slide, PaneUi.TEXT, 0.85f, false);
		}

		float w = Math.min(350f, vw - 20f);
		float x = (vw - w) / 2f;
		float y = vh - 54f + slide;
		PaneUi.glass(c, x, y, w, 46f, 12f, 0xE60F1117, 0x2EFFFFFF);

		String title = pc ? now.title() : PaneMusic.title();
		String artist = pc ? (now.artist().isEmpty() ? now.app() : now.artist()) : PaneMusic.artist();
		float side = w / 2f - (pc ? 52f : 73f);
		PaneUi.text(c, textRenderer, fit(title, side, 0.85f), x + 10f, y + 7f, PaneUi.TEXT, 0.85f, true, false);
		PaneUi.text(c, textRenderer, fit(artist, side, 0.7f), x + 10f, y + 18f, PaneUi.TEXT_DIM, 0.7f, false, false);

		float cx = x + w / 2f;
		button(c, cx - 32f, y + 6f, 17f, live, () -> {
			if (media() != null) {
				PaneMedia.previous();
			} else {
				PaneMusic.skip(-1);
			}
		}, (bx, by, col) -> PaneUi.iconSkip(c, bx, by, true, col));
		button(c, cx + 15f, y + 6f, 17f, live, () -> {
			if (media() != null) {
				PaneMedia.next();
			} else {
				PaneMusic.skip(1);
			}
		}, (bx, by, col) -> PaneUi.iconSkip(c, bx, by, false, col));
		// only for Pane's own music; other players on the PC do not offer these
		if (!pc) {
			toggleButton(c, cx - 53f, y + 6f, live, PaneMusic.shuffle(), PaneMusic::toggleShuffle,
				(bx, by, col) -> PaneUi.iconShuffle(c, bx, by, col));
			toggleButton(c, cx + 36f, y + 6f, live, PaneMusic.repeat(), PaneMusic::toggleRepeat,
				(bx, by, col) -> PaneUi.iconRepeat(c, bx, by, col));
		}
		float ph = hit(cx - 10f, y + 4.5f, 20f, 20f, live, this::playPause);
		PaneUi.disc(c, cx, y + 14.5f, 9f + ph, 0xFFF1F3F9);
		if (pc ? now.playing() : PaneMusic.playing()) {
			PaneUi.iconPause(c, cx, y + 14.5f, 0xFF14161C);
		} else {
			PaneUi.iconPlay(c, cx, y + 14.5f, 0xFF14161C);
		}

		volX = x + w - 68f;
		volW = 56f;
		float level = pc ? Math.max(0f, now.volume()) : (PaneMusic.muted() ? 0f : PaneMusic.volumeLevel());
		PaneUi.iconSpeaker(c, volX - 13f, y + 14.5f, level <= 0.001f, PaneUi.TEXT_DIM);
		bar(c, volX, y + 14.5f, volW, level, live, () -> {
			drag = Drag.VOLUME;
			setVolume((mx - volX) / volW);
			PaneSound.media((mx - volX) / volW);
		});

		float length = pc ? now.length() : PaneMusic.length();
		float position = pc ? now.position() : PaneMusic.position();
		float frac = drag == Drag.SEEK ? scrub : (length > 0f ? PaneAnim.clamp01(position / length) : 0f);
		barX = x + 38f;
		barW = w - 76f;
		PaneUi.text(c, textRenderer, clock(frac * length), x + 10f, y + 32f, PaneUi.TEXT_DIM, 0.7f, false, false);
		String total = clock(length);
		PaneUi.text(c, textRenderer, total, x + w - 10f - PaneUi.width(textRenderer, total, 0.7f, false), y + 32f,
			PaneUi.TEXT_DIM, 0.7f, false, false);
		bar(c, barX, y + 35f, barW, frac, live, () -> {
			drag = Drag.SEEK;
			scrub = PaneAnim.clamp01((mx - barX) / barW);
			PaneSound.media(scrub);
		});
		PaneUi.alpha = 1f;
	}

	private interface Icon {
		void paint(float cx, float cy, int color);
	}

	private void button(DrawContext c, float x, float y, float size, boolean live, Runnable run, Icon icon) {
		float hv = hit(x, y, size, size, live, run);
		PaneUi.disc(c, x + size / 2f, y + size / 2f, size / 2f, PaneUi.fade(0x40FFFFFF, hv));
		icon.paint(x + size / 2f, y + size / 2f, PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, hv));
	}

	/** An on/off button: in the accent colour with a dot underneath while it is on. */
	private void toggleButton(DrawContext c, float x, float y, boolean live, boolean on, Runnable run, Icon icon) {
		float hv = hit(x, y, 17f, 17f, live, run);
		PaneUi.disc(c, x + 8.5f, y + 8.5f, 8.5f, PaneUi.fade(0x40FFFFFF, hv));
		int accent = PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.3f);
		icon.paint(x + 8.5f, y + 8.5f, on ? accent : PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, hv));
		if (on) {
			PaneUi.disc(c, x + 8.5f, y + 16.5f, 1.2f, accent);
		}
	}

	private void bar(DrawContext c, float x, float mid, float w, float frac, boolean live, Runnable press) {
		float hv = hit(x - 4f, mid - 6f, w + 8f, 12f, live, press);
		float th = 3f + 1.5f * hv;
		PaneUi.rrect(c, x, mid - th / 2f, w, th, th / 2f, 0x2EFFFFFF);
		PaneUi.rrect(c, x, mid - th / 2f, Math.max(th, w * frac), th, th / 2f, PaneUi.accent());
		PaneUi.disc(c, x + w * frac, mid, 2.5f + 1.5f * hv, 0xFFFFFFFF);
	}

	private float hit(float x, float y, float w, float h, boolean live, Runnable run) {
		boolean over = live && mx >= x && mx < x + w && my >= y && my < y + h;
		if (live) {
			hits.add(new Hit(x, y, w, h, run));
		}
		return PaneAnim.approach(("pane.player." + (int) x + "." + (int) w).intern(), over ? 1f : 0f, 16f);
	}

	private void picture(DrawContext c, Identifier id, int w, int h, float cx, float cy, float scale) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx - w * scale / 2f, cy - h * scale / 2f);
		c.getMatrices().scale(scale, scale);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, w, h, w, h, PaneUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
	}

	private void centered(DrawContext c, String s, float y, int color, float scale, boolean bold) {
		centeredAt(c, s, vw / 2f, y, color, scale, bold);
	}

	private void centeredAt(DrawContext c, String s, float x, float y, int color, float scale, boolean bold) {
		PaneUi.text(c, textRenderer, s, x - PaneUi.width(textRenderer, s, scale, bold) / 2f, y, color, scale, bold, false);
	}

	private String fit(String s, float max, float scale) {
		if (PaneUi.width(textRenderer, s, scale, false) <= max) {
			return s;
		}
		int end = s.length();
		while (end > 0 && PaneUi.width(textRenderer, s.substring(0, end) + "...", scale, false) > max) {
			end--;
		}
		return s.substring(0, end) + "...";
	}

	private static String clock(float seconds) {
		int s = (int) seconds;
		return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
	}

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
				System.err.println("[Pane] Could not load picture: " + e);
			}
			NativeImage result = out;
			this.client.execute(() -> done.accept(result));
		}, "Pane player picture");
		t.setDaemon(true);
		t.start();
	}

	private void playPause() {
		if (media() != null) {
			PaneMedia.toggle();
		} else {
			PaneMusic.toggle();
		}
	}

	private void setVolume(float v) {
		if (media() != null) {
			PaneMedia.volume(PaneAnim.clamp01(v));
		} else {
			PaneMusic.setVolume(v);
		}
	}

	private void seek(float fraction) {
		PaneMedia.Now now = media();
		if (now != null) {
			PaneMedia.seek(fraction * now.length());
		} else {
			PaneMusic.seek(fraction);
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
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		float x = (float) click.x() / k;
		movedAt = System.currentTimeMillis();
		switch (drag) {
			case SEEK -> {
				scrub = PaneAnim.clamp01((x - barX) / barW);
				PaneSound.media(scrub);
			}
			case VOLUME -> {
				setVolume((x - volX) / volW);
				PaneSound.media((x - volX) / volW);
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
			PaneConfig.save();
		}
		drag = Drag.NONE;
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == 32) {
			playPause();
			movedAt = System.currentTimeMillis();
			return true;
		}
		if (input.key() == 262 || input.key() == 263) {
			PaneMedia.Now now = media();
			float length = now != null ? now.length() : PaneMusic.length();
			if (length > 0f) {
				float position = now != null ? now.position() : PaneMusic.position();
				seek(PaneAnim.clamp01((position + (input.key() == 262 ? 10f : -10f)) / length));
			}
			movedAt = System.currentTimeMillis();
			return true;
		}
		return super.keyPressed(input);
	}
}
