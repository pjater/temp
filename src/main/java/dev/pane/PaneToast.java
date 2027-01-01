package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/** Notes in the lower right corner. Errors stay longer and can be copied. Render thread only. */
final class PaneToast {
	enum Type {
		INFO, SUCCESS, ERROR
	}

	private static final class Toast {
		Type type;
		String title;
		String detail;
		long born = System.currentTimeMillis();
		long until;
		boolean copied;
		float x;
		float y;
		float h;
		/** True when not everything fits in the small form. */
		boolean more;
	}

	private static final float W = 210f;
	/** Lines shown before you hover. */
	private static final int SHORT = 3;
	private static final List<Toast> TOASTS = new ArrayList<>();

	private PaneToast() {
	}

	static void info(String title) {
		add(Type.INFO, title, "");
	}

	static void success(String title, String detail) {
		add(Type.SUCCESS, title, detail);
	}

	static void error(String title, String detail) {
		add(Type.ERROR, title, detail);
	}

	private static void add(Type type, String title, String detail) {
		TOASTS.removeIf(t -> t.title.equals(title) && t.detail.equals(detail));
		Toast t = new Toast();
		t.type = type;
		t.title = title;
		t.detail = detail;
		t.until = t.born + (type == Type.ERROR ? 12000L : 5000L);
		TOASTS.add(t);
		while (TOASTS.size() > 4) {
			TOASTS.remove(0);
		}
	}

	private static List<String> wrap(TextRenderer tr, String s, float width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : s.split("\\s+")) {
			if (line.length() > 0 && PaneUi.width(tr, line + " " + word, 0.72f, false) > width) {
				out.add(line.toString());
				line.setLength(0);
			}
			// a path or address wider than the toast is broken instead of cut off
			while (line.length() == 0 && word.length() > 1 && PaneUi.width(tr, word, 0.72f, false) > width) {
				int end = word.length() - 1;
				while (end > 1 && PaneUi.width(tr, word.substring(0, end), 0.72f, false) > width) {
					end--;
				}
				out.add(word.substring(0, end));
				word = word.substring(end);
			}
			line.append(line.length() > 0 ? " " : "").append(word);
		}
		if (line.length() > 0) {
			out.add(line.toString());
		}
		return out;
	}

	static void draw(DrawContext c, TextRenderer tr, float vw, float vh, float mx, float my) {
		long now = System.currentTimeMillis();
		TOASTS.removeIf(t -> now > t.until + 250L);
		float bottom = vh - 10f;
		float alpha = PaneUi.alpha;
		for (int i = TOASTS.size() - 1; i >= 0; i--) {
			Toast t = TOASTS.get(i);
			boolean error = t.type == Type.ERROR;
			// a title that does not fit is repeated in full underneath
			boolean longTitle = PaneUi.width(tr, t.title, 0.85f, true) > W - 44f;
			String body = !longTitle ? t.detail : t.detail.isEmpty() ? t.title : t.title + " - " + t.detail;
			List<String> all = body.isEmpty() ? List.of() : wrap(tr, body, W - 38f);
			t.more = all.size() > SHORT;
			boolean over = PaneKit.in(mx, my, t.x, t.y, W, t.h) && now < t.until;
			// hovering keeps it on screen, and opens a long one
			if (over) {
				t.until = Math.max(t.until, now + 2000L);
			}
			float open = PaneAnim.approach(t, over && t.more ? 1f : 0f, 14f);
			int most = Math.max(SHORT, (int) ((vh - 70f) / 9f));
			int full = Math.min(all.size(), most);
			float rows = Math.min(all.size(), SHORT) + Math.max(0, full - SHORT) * open;
			boolean copy = error || t.more;
			t.h = 24f + rows * 9f + (t.more ? 9f * (1f - open) : 0f) + (copy ? 19f : 0f);
			float in = PaneAnim.enabled() ? PaneAnim.easeOut((now - t.born) / 260f)
				* (1f - PaneAnim.clamp01((now - t.until) / 250f)) : 1f;
			t.x = vw - W - 10f + (1f - in) * 40f;
			t.y = bottom - t.h;
			PaneUi.alpha = in;
			int color = error ? PaneUi.RED : t.type == Type.SUCCESS ? PaneUi.GREEN : PaneUi.accent();
			PaneUi.glass(c, t.x, t.y, W, t.h, 9f, 0xF5151821, PaneUi.fade(color, 0.7f));
			PaneUi.disc(c, t.x + 15f, t.y + 12f, 7f, PaneUi.fade(color, 0.35f));
			PaneUi.vector(c, error ? "warn" : t.type == Type.SUCCESS ? "check" : "info", t.x + 15f, t.y + 12f, 10f,
				0xFFFFFFFF);
			PaneKit.mid(c, tr, PaneKit.fit(tr, t.title, W - 44f, 0.85f, true), t.x + 28f, t.y + 12f, PaneUi.TEXT, 0.85f,
				true);
			PaneUi.vector(c, "cross", t.x + W - 11f, t.y + 12f, 7f, PaneUi.TEXT_DIM);
			for (int n = 0; n < (int) (rows + 0.05f); n++) {
				String line = all.get(n);
				if (n == (int) (rows + 0.05f) - 1 && n < all.size() - 1) {
					line = PaneKit.fit(tr, line + " ...", W - 38f, 0.72f, false);
				}
				PaneKit.mid(c, tr, line, t.x + 28f, t.y + 25f + n * 9f, PaneUi.TEXT_DIM, 0.72f, false);
			}
			if (t.more && open < 0.5f) {
				PaneKit.mid(c, tr, "Hover to read all", t.x + 28f, t.y + 25f + rows * 9f, color, 0.65f, false);
			}
			if (copy) {
				PaneKit.live(c, tr, "toast." + t.born, t.copied ? "check" : "copy",
					t.copied ? "Copied" : error ? "Copy error" : "Copy text", t.x + 28f, t.y + t.h - 20f, 74f, 15f,
					mx, my, false, true);
			}
			bottom -= (t.h + 6f) * in;
		}
		PaneUi.alpha = alpha;
	}

	static boolean click(float mx, float my) {
		for (Toast t : TOASTS) {
			if (!PaneKit.in(mx, my, t.x, t.y, W, t.h)) {
				continue;
			}
			if ((t.type == Type.ERROR || t.more) && PaneKit.in(mx, my, t.x + 28f, t.y + t.h - 20f, 74f, 15f)) {
				MinecraftClient.getInstance().keyboard.setClipboard(t.title + "\n" + t.detail + "\nMinecraft "
					+ PaneJars.gameVersion());
				t.copied = true;
			} else if (PaneKit.in(mx, my, t.x + W - 20f, t.y, 20f, 22f)) {
				t.until = System.currentTimeMillis();
			}
			return true;
		}
		return false;
	}
}
