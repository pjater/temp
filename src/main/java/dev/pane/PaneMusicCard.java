package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;
import dev.pane.PaneTitleScreen.Drag;

/** The bottom left of the main menu: the music card and the FPS line under it. */
final class PaneMusicCard {
	private final PaneTitleScreen s;
	private final MinecraftClient client = MinecraftClient.getInstance();
	private float scrub;
	private float barX;
	private float barW = 1f;
	private float volX;
	private float volW = 1f;
	private float unmuted = 0.5f;

	PaneMusicCard(PaneTitleScreen screen) {
		this.s = screen;
	}

	void leftStack(DrawContext c, TextRenderer tr) {
		float p = PaneAnim.openProgress(90f, 380f);
		PaneUi.alpha = p;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate((1f - p) * -26f, 0f);

		float x = 10f;
		float w = 158f;
		float yTele = s.vh - 10f - 18f;
		float yMusic = yTele - 4f - 92f;
		musicCard(c, tr, x, yMusic, w, 92f);
		telemetry(c, tr, x, yTele, w, 18f);

		c.getMatrices().popMatrix();
	}

	void seek(float fraction) {
		PaneMedia.Now now = media();
		if (now != null) {
			PaneMedia.seek(fraction * now.length());
		} else {
			PaneMusic.seek(fraction);
		}
	}

	/** The media playing on the PC, or null when the card controls Pane's own music. */
	PaneMedia.Now media() {
		return PaneConfig.get().menuMusicOnly ? null : PaneMedia.current();
	}

	void setVolume(float v) {
		if (media() != null) {
			PaneMedia.volume(PaneAnim.clamp01(v));
		} else {
			PaneMusic.setVolume(v);
		}
	}

	void releaseVolume() {
		if (media() == null) {
			PaneConfig.save();
		}
	}

	void musicCard(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		int accent = PaneUi.accent();
		PaneUi.glass(c, x, y, w, h, 10f);
		PaneMedia.Now now = media();
		boolean pc = now != null;

		// thumbnail: opens your music folder
		float tx = x + 8f;
		float ty = y + 7f;
		s.hint("pane.music.folder", tx, ty, 26f, 26f);
		float th0 = s.area("pane.music.folder", tx, ty, 26f, 26f, () -> {
			if (media() != null) {
				PaneMedia.focus();
			} else {
				Util.getOperatingSystem().open(PaneMusic.folder());
			}
		}, null);
		float g = s.grow("pane.music.folder", tx, ty, 26f, 26f);
		PaneUi.rrect(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, PaneRender.lerp(accent, 0xFF000000, 0.55f));
		PaneUi.iconScale = 1f + 0.18f * th0;
		if (!PaneCover.draw(c, pc ? now.art() : PaneMusic.cover(), tx - g, ty - g, 26f + 2 * g, 26f, 6f)) {
			PaneUi.iconNote(c, tx + 13f, ty + 13f, PaneUi.fade(0xFFFFFFFF, 0.85f));
		}
		PaneUi.iconScale = 1f;
		PaneUi.rrectBorder(c, tx - g, ty - g, 26f + 2 * g, 26f + 2 * g, 6f + g, 1f, 0x30FFFFFF);

		// small button in the corner of the cover: full screen player
		float shown = s.fadeTo("pane.cover.expand", s.over(tx - 2f, ty - 2f, 30f, 30f));
		if (shown > 0.02f) {
			float ex = tx + 15f;
			float ey = ty + 15f;
			s.hint("pane.cover.full", ex, ey, 13f, 13f);
			float eh = s.area("pane.cover.full", ex, ey, 13f, 13f,
				() -> client.setScreen(new PaneMediaScreen(s)), null);
			float before = PaneUi.alpha;
			PaneUi.alpha = before * shown;
			PaneUi.rrect(c, ex - eh, ey - eh, 13f + 2 * eh, 13f + 2 * eh, 4f,
				PaneRender.lerp(0xE0151821, 0xFF000000 | accent, eh));
			for (int side = -1; side <= 1; side += 2) {
				s.roundCorner(c, ex + 6.5f + side * 3.2f, ey + 6.5f - side * 3.2f, -side * 2.8f, side * 2.8f, 0.6f, 1.1f,
					PaneUi.TEXT);
			}
			PaneUi.alpha = before;
		}

		float textX = x + 40f;
		float maxW = x + w - 8f - textX;
		String title = pc ? now.title() : PaneMusic.title();
		String artist = pc ? (now.artist().isEmpty() ? now.app() : now.artist()) : PaneMusic.artist();
		PaneUi.text(c, tr, s.fit(tr, title, maxW, 1f), textX, y + 8f, PaneUi.TEXT, 1f, true, false);
		PaneUi.text(c, tr, s.fit(tr, artist, maxW, 0.8f), textX, y + 19f, PaneUi.TEXT_DIM, 0.8f, false, false);

		// where the sound comes from; click to switch when the PC is playing something
		boolean other = PaneMedia.current() != null;
		String source = pc ? "PC: " + now.app() : (other ? "Menu music - show PC" : "Menu music");
		float sh = 0f;
		if (other) {
			sh = s.area("pane.music.source", textX, y + 27f, maxW, 9f, () -> {
				PaneConfig cfg = PaneConfig.get();
				cfg.menuMusicOnly = !cfg.menuMusicOnly;
				PaneConfig.save();
			}, null);
		}
		PaneUi.text(c, tr, s.fit(tr, source, maxW, 0.7f), textX, y + 28f,
			PaneRender.lerp(PaneRender.lerp(accent, 0xFFFFFFFF, 0.3f), PaneUi.TEXT, sh), 0.7f, false, false);

		// previous / play / next
		float bcx = x + w / 2f;
		float bcy = y + 47f;
		s.iconButton(c, "pane.music.prev", bcx - 33f, bcy - 8f, 16f, () -> {
			if (media() != null) {
				PaneMedia.previous();
			} else {
				PaneMusic.skip(-1);
			}
		}, null, (d, cx, cy, col) -> PaneUi.iconSkip(d, cx, cy, true, col), PaneUi.TEXT);
		s.iconButton(c, "pane.music.next", bcx + 17f, bcy - 8f, 16f, () -> {
			if (media() != null) {
				PaneMedia.next();
			} else {
				PaneMusic.skip(1);
			}
		}, null, (d, cx, cy, col) -> PaneUi.iconSkip(d, cx, cy, false, col), PaneUi.TEXT);
		// only for Pane's own music; other players on the PC do not offer these
		if (!pc) {
			toggleButton(c, "pane.music.shuffle", bcx - 55f, bcy - 8f, PaneMusic.shuffle(), PaneMusic::toggleShuffle,
				PaneUi::iconShuffle);
			toggleButton(c, "pane.music.repeat", bcx + 39f, bcy - 8f, PaneMusic.repeat(), PaneMusic::toggleRepeat,
				PaneUi::iconRepeat);
		}
		s.hint("pane.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		float hv = s.area("pane.music.play", bcx - 9f, bcy - 9f, 18f, 18f, () -> {
			if (media() != null) {
				PaneMedia.toggle();
			} else {
				PaneMusic.toggle();
			}
		}, null);
		float pg = s.grow("pane.music.play", bcx - 9f, bcy - 9f, 18f, 18f);
		PaneUi.disc(c, bcx, bcy, 8.5f + 0.8f * pg, PaneRender.lerp(0xFFE6E9F2, 0xFFFFFFFF, hv));
		int dark = 0xFF14161C;
		if (pc ? now.playing() : PaneMusic.playing()) {
			PaneUi.iconPause(c, bcx, bcy, dark);
		} else {
			PaneUi.iconPlay(c, bcx, bcy, dark);
		}

		float ts = 0.75f;
		float ry = y + 60f;
		float length = pc ? now.length() : PaneMusic.length();
		float position = pc ? now.position() : PaneMusic.position();
		float frac = s.drag == Drag.SCRUB ? scrub : (length > 0f ? PaneAnim.clamp01(position / length) : 0f);
		String cur = time(frac * length);
		String tot = time(length);
		float slotW = PaneUi.width(tr, "00:00", ts, false);
		PaneUi.text(c, tr, cur, x + 8f, ry, PaneUi.TEXT_DIM, ts, false, false);
		PaneUi.text(c, tr, tot, x + w - 8f - PaneUi.width(tr, tot, ts, false), ry, PaneUi.TEXT_DIM, ts, false, false);
		barX = x + 8f + slotW + 4f;
		barW = x + w - 8f - slotW - 4f - barX;
		s.slider(c, "pane.music.bar", barX, ry + 3.5f, barW, frac, s.drag == Drag.SCRUB, () -> {
			s.drag = Drag.SCRUB;
			scrub = PaneAnim.clamp01((s.mx - barX) / barW);
			s.ownSound = PaneConfig.get().sliderSounds;
			PaneSound.media(scrub);
		});

		float vy = y + 80f;
		float level = pc ? Math.max(0f, now.volume()) : (PaneMusic.muted() ? 0f : PaneMusic.volumeLevel());
		s.iconButton(c, "pane.mute", x + 8f, vy - 7f, 14f, () -> {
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
		s.slider(c, "pane.music.vol", volX, vy, volW, level, s.drag == Drag.VOLUME, () -> {
			s.drag = Drag.VOLUME;
			setVolume((s.mx - volX) / volW);
			s.ownSound = PaneConfig.get().sliderSounds;
			PaneSound.media((s.mx - volX) / volW);
		});
		String pct = Math.round(level * 100f) + "%";
		PaneUi.text(c, tr, pct, x + w - 8f - PaneUi.width(tr, pct, ts, false), vy - 3.4f, PaneUi.TEXT_DIM, ts, false, false);
	}

	/** FPS in the theme colour when it is good, orange when it is mediocre and red when it is bad. */
	void telemetry(DrawContext c, TextRenderer tr, float x, float y, float w, float h) {
		PaneUi.glass(c, x, y, w, h, 6f);
		int fps = client.getCurrentFps();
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

	private static String time(float seconds) {
		int s = (int) seconds;
		return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
	}

	/** An on/off button: in the accent colour with a dot underneath while it is on. */
	private void toggleButton(DrawContext c, String id, float x, float y, boolean on, Runnable flip,
			PaneTitleScreen.IconPainter painter) {
		int accent = PaneRender.lerp(PaneUi.accent(), 0xFFFFFFFF, 0.3f);
		s.iconButton(c, id, x, y, 16f, flip, null,
			(d, cx, cy, col) -> painter.paint(d, cx, cy, on ? accent : col), PaneUi.TEXT);
		if (on) {
			PaneUi.disc(c, x + 8f, y + 16.5f, 1.2f, accent);
		}
	}

	/** The mouse moved while the time bar is held. */
	void dragSeek(float x) {
		scrub = PaneAnim.clamp01((x - barX) / barW);
		PaneSound.media(scrub);
	}

	void dragVolume(float x) {
		setVolume((x - volX) / volW);
		PaneSound.media((x - volX) / volW);
	}

	void releaseSeek() {
		seek(scrub);
	}
}
