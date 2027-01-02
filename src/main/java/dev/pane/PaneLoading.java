package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.ReconfiguringScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

/** Own loading screen: the village, a glass box with the game's messages and a little world that builds itself. */
public final class PaneLoading {
	private PaneLoading() {
	}

	public static void render(DrawContext c, Screen screen, int mouseX, int mouseY, float delta) {
		boolean level = screen instanceof LevelLoadingScreen;
		if (!PaneConfig.get().enabled || !PaneConfig.get().loading || !(level || screen instanceof ConnectScreen
			|| screen instanceof ProgressScreen || screen instanceof MessageScreen
			|| screen instanceof ReconfiguringScreen)) {
			return;
		}
		int w = screen.width, h = screen.height;
		PaneConfig cfg = PaneConfig.get();
		if (cfg.loadingBackground) {
			PaneScene.draw(c, w, h, 0f, 0f);
			PaneScene.weather(c, w, h);
			c.fill(0, 0, w, h, 0x900A0C14);
		} else {
			// plain black: it still has to cover the vanilla screen underneath
			c.fill(0, 0, w, h, 0xFF000000);
		}

		// messages and progress are read from the screen's own fields
		Set<String> messages = new LinkedHashSet<>();
		messages.add(screen.getTitle().getString());
		float progress = -1f;
		for (Field f : screen.getClass().getDeclaredFields()) {
			if (Modifier.isStatic(f.getModifiers())) {
				continue;
			}
			try {
				f.setAccessible(true);
				Object value = f.get(screen);
				if (value instanceof Text text) {
					if (text.getContent() instanceof TranslatableTextContent t && t.getKey().startsWith("connect.failed")) {
						continue;
					}
					messages.add(text.getString());
				} else if (level && value instanceof Float number) {
					progress = PaneAnim.clamp01(number);
				} else if (screen instanceof ProgressScreen && value instanceof Integer number && number > 0 && number <= 100) {
					progress = number / 100f;
				}
			} catch (ReflectiveOperationException ignored) {
			}
		}
		messages.remove("");

		PaneRender.glassUnits();
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		int accent = 0xFF000000 | PaneConfig.get().accentColor();
		// only real buttons: the message itself is a widget too, and must not be moved under the bar
		List<ClickableWidget> buttons = new ArrayList<>();
		for (Element e : screen.children()) {
			if (e instanceof PressableWidget b && b.visible) {
				buttons.add(b);
			}
		}

		float cardW = Math.min(250f, w - 16f);
		float textW = cardW - 28f;
		List<String> lines = new ArrayList<>();
		int titleLines = 0;
		int message = 0;
		for (String text : messages) {
			float scale = message == 0 ? 1.1f : 0.85f;
			for (String line : wrap(tr, text, textW, scale, message == 0)) {
				if (lines.size() < 5) {
					lines.add(line);
				}
			}
			if (message++ == 0) {
				titleLines = lines.size();
			}
		}
		float textH = lines.size() * 13f;
		float rest = 14f + textH + 30f + buttons.size() * 24f + 8f;
		// the island is smaller in a low window, and left out when even that does not fit
		float room = h - 16f - rest;
		float islandH = !cfg.loadingIsland || room < 78f ? 0f : Math.min(PaneIsland.H - 10f, room);
		float cardH = rest + islandH;
		float bx = Math.round(w / 2f - cardW / 2f);
		float by = Math.round(Math.max(4f, h / 2f - cardH / 2f));
		if (cfg.loadingBackground) {
			PaneUi.glass(c, bx, by, cardW, cardH, 14f);
		}

		float time = (System.currentTimeMillis() % 100_000L) / 1000f;
		if (islandH > 0f) {
			// a little world that builds itself up; without a known progress it does so over and over
			float built = !PaneAnim.enabled() ? 2f : progress >= 0f ? progress * 1.15f : (time % 6f) * 0.5f;
			drawIsland(c, w / 2f, by + 8f, islandH, built, PaneAnim.enabled() ? time : 0f);
		}

		float y = by + islandH + 14f;
		for (int i = 0; cfg.loadingText && i < lines.size(); i++) {
			boolean title = i < titleLines;
			float scale = title ? 1.1f : 0.85f;
			String line = lines.get(i);
			PaneUi.text(c, tr, line, w / 2f - PaneUi.width(tr, line, scale, title) / 2f, y,
				title ? PaneUi.TEXT : PaneUi.TEXT_DIM, scale, title, false);
			y += 13f;
		}
		// the buttons below keep their place when the text is hidden
		y = by + islandH + 14f + textH;

		float barX = bx + 14f;
		float barW = cardW - 28f;
		float barY = y + 8f;
		if (progress >= 0f) {
			String pct = Math.round(progress * 100f) + "%";
			float pw = cfg.loadingPercent ? PaneUi.width(tr, "100%", 0.75f, false) + 6f : 0f;
			if (cfg.loadingBar) {
				PaneUi.rrect(c, barX, barY, barW - pw, 6f, 3f, 0x2EFFFFFF);
				PaneUi.rrect(c, barX, barY, Math.max(6f, (barW - pw) * progress), 6f, 3f, accent);
			}
			if (cfg.loadingPercent) {
				float at = cfg.loadingBar ? barX + barW - PaneUi.width(tr, pct, 0.75f, false)
					: w / 2f - PaneUi.width(tr, pct, 0.75f, false) / 2f;
				PaneUi.text(c, tr, pct, at, barY, PaneUi.TEXT_DIM, 0.75f, false, false);
			}
		} else if (cfg.loadingBar) {
			float slide = 0.5f - 0.5f * (float) Math.cos(time * 2.4f);
			PaneUi.rrect(c, barX, barY, barW, 6f, 3f, 0x2EFFFFFF);
			PaneUi.rrect(c, barX + slide * (barW - 50f), barY, 50f, 6f, 3f, accent);
		}

		int buttonY = Math.round(barY) + 18;
		for (ClickableWidget b : buttons) {
			b.setWidth(Math.round(barW));
			b.setPosition(Math.round(barX), buttonY);
			b.render(c, mouseX, mouseY, delta);
			buttonY += 24;
		}
	}

	private static List<String> wrap(TextRenderer tr, String text, float maxW, float scale, boolean bold) {
		List<String> lines = new ArrayList<>();
		String line = "";
		for (String word : text.split("\\s+")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && PaneUi.width(tr, next, scale, bold) > maxW) {
				lines.add(line);
				line = word;
			} else {
				line = next;
			}
		}
		if (!line.isEmpty()) {
			lines.add(line);
		}
		return lines;
	}

	private static final Identifier ISLAND_ID = Identifier.of("pane", "loading/island");
	private static PaneIsland island;
	private static NativeImageBackedTexture islandTexture;

	/** The island centred on x, as large as fits in the height. */
	private static void drawIsland(DrawContext c, float x, float y, float height, float built, float time) {
		int w = PaneIsland.W, h = PaneIsland.H;
		if (islandTexture == null) {
			islandTexture = new NativeImageBackedTexture(ISLAND_ID::toString, new NativeImage(w, h, true));
			MinecraftClient.getInstance().getTextureManager().registerTexture(ISLAND_ID, islandTexture);
		}
		if (island == null || island.winter != PaneSeason.winter()) {
			island = new PaneIsland(PaneSeason.winter());
		}
		int[] pixels = island.render(built, time);
		NativeImage image = islandTexture.getImage();
		for (int py = 0; py < h; py++) {
			for (int px = 0; px < w; px++) {
				image.setColorArgb(px, py, pixels[py * w + px]);
			}
		}
		islandTexture.upload();
		// whole screen pixels per pixel of the island where that does not make it much smaller, so it stays crisp
		float fit = height / h;
		float whole = (float) Math.floor(fit * PaneUi.px) / PaneUi.px;
		float scale = whole >= fit * 0.85f ? whole : fit;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x - w * scale / 2f, y + (height - h * scale) / 2f);
		c.getMatrices().scale(scale, scale);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, ISLAND_ID, 0, 0, 0f, 0f, w, h, w, h, PaneUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
	}
}
