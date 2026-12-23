package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.ReconfiguringScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.text.Text;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.Set;

/** Own loading screen: the village, a glass box with the game's messages and a world that builds itself. */
public final class CoolLoading {
	private static final int N = 6;

	private CoolLoading() {
	}

	public static void render(DrawContext c, Screen screen, int mouseX, int mouseY, float delta) {
		boolean level = screen instanceof LevelLoadingScreen;
		if (!CoolConfig.get().enabled || !CoolConfig.get().overlay || !(level || screen instanceof ConnectScreen
			|| screen instanceof ProgressScreen || screen instanceof MessageScreen
			|| screen instanceof ReconfiguringScreen)) {
			return;
		}
		int w = screen.width, h = screen.height;
		CoolScene.draw(c, w, h, 0f, 0f);
		CoolScene.snow(c, w, h);
		c.fill(0, 0, w, h, 0x900A0C14);

		// messages and progress are read from the screen's own fields
		Set<String> lines = new LinkedHashSet<>();
		lines.add(screen.getTitle().getString());
		float progress = -1f;
		for (Field f : screen.getClass().getDeclaredFields()) {
			if (Modifier.isStatic(f.getModifiers())) {
				continue;
			}
			try {
				f.setAccessible(true);
				Object value = f.get(screen);
				if (value instanceof Text text) {
					lines.add(text.getString());
				} else if (level && value instanceof Float number) {
					progress = CoolAnim.clamp01(number);
				} else if (screen instanceof ProgressScreen && value instanceof Integer number && number > 0 && number <= 100) {
					progress = number / 100f;
				}
			} catch (ReflectiveOperationException ignored) {
			}
		}
		lines.remove("");

		CoolRender.glassUnits();
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		int accent = 0xFF000000 | CoolConfig.get().accentColor();
		float bx = w / 2f - 110f, by = h / 2f - 90f;
		CoolUi.glass(c, bx, by, 220f, 180f, 12f);

		// a little island of blocks that drops into place, from the middle outwards
		float time = (System.currentTimeMillis() % 100_000L) / 1000f;
		for (int sum = 0; sum <= 2 * (N - 1); sum++) {
			for (int i = Math.max(0, sum - N + 1); i <= Math.min(N - 1, sum); i++) {
				int j = sum - i;
				float order = Math.max(Math.abs(i - 2.5f), Math.abs(j - 2.5f)) / 3f + ((i * 7 + j * 3) % 5) * 0.03f;
				float shown = progress >= 0f ? progress * 1.15f : (time * 0.6f) % 1.6f;
				float t = CoolAnim.enabled() ? CoolAnim.clamp01((shown - order) * 4f + (order < 0.2f ? 1f : 0f)) : 1f;
				if (t <= 0f) {
					continue;
				}
				int x = w / 2 + (i - j) * 10;
				int y = (int) (by + 22 + (i + j) * 5 - (1f - CoolAnim.easeOut(t)) * 24f);
				boolean tree = (i == 1 && j == 3) || (i == 4 && j == 1);
				cube(c, x, y, tree ? 0xFF3F8F4F : 0xFFE8ECF8, 0xFF6B4F3A, 0xFF8A664A);
				if (tree) {
					cube(c, x, y - 9, 0xFF4FA862, 0xFF2F6B3C, 0xFF3F8F4F);
				}
			}
		}

		float y = by + 100f;
		int count = 0;
		for (String line : lines) {
			float scale = count == 0 ? 1.1f : 0.85f;
			CoolUi.text(c, tr, line, w / 2f - CoolUi.width(tr, line, scale, count == 0) / 2f, y,
				count == 0 ? CoolUi.TEXT : CoolUi.TEXT_DIM, scale, count == 0, false);
			y += 14f;
			if (++count == 3) {
				break;
			}
		}
		CoolUi.rrect(c, bx + 20f, by + 156f, 180f, 6f, 3f, 0x2EFFFFFF);
		if (progress >= 0f) {
			CoolUi.rrect(c, bx + 20f, by + 156f, Math.max(6f, 180f * progress), 6f, 3f, accent);
			String pct = Math.round(progress * 100f) + "%";
			CoolUi.text(c, tr, pct, w / 2f - CoolUi.width(tr, pct, 0.75f, false) / 2f, by + 167f, CoolUi.TEXT_DIM, 0.75f, false, false);
		} else {
			float slide = 0.5f - 0.5f * (float) Math.cos(time * 2.4f);
			CoolUi.rrect(c, bx + 20f + slide * 130f, by + 156f, 50f, 6f, 3f, accent);
		}
		// keep buttons such as "Cancel" visible on top
		for (Element e : screen.children()) {
			if (e instanceof Drawable d) {
				d.render(c, mouseX, mouseY, delta);
			}
		}
	}

	/** A small isometric block, 20 wide, drawn with plain fills. */
	private static void cube(DrawContext c, int x, int y, int top, int left, int right) {
		for (int dx = -10; dx < 10; dx++) {
			int half = (10 - Math.abs(dx >= 0 ? dx + 1 : dx)) / 2;
			c.fill(x + dx, y - half, x + dx + 1, y + half + 1, top);
			c.fill(x + dx, y + half + 1, x + dx + 1, y + half + 10, dx < 0 ? left : right);
		}
	}
}
