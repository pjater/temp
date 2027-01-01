package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/** Pane's own page of a project: description, pictures and the install button. */
public final class PaneProjectScreen extends Screen {
	private record Area(float x, float y, float w, float h, Runnable action) {
	}

	/** kind: 0 text, 1 big heading, 2 small heading, 3 bullet, 4 picture (text is its address). */
	private record Block(int kind, String text) {
	}

	private static final Pattern IMAGE = Pattern.compile("!\\[[^\\]]*]\\(\\s*([^)\\s]+)[^)]*\\)");

	final PaneBrowserScreen browser;
	private final PaneStore.Kind kind;
	private final PaneStore.Hit hit;
	private final Object item;
	private final List<Area> areas = new ArrayList<>();
	private final PaneScroll scroll = new PaneScroll();
	private final Map<String, PaneImages.Tex> pictures = new HashMap<>();
	private final Map<String, List<String>> wrapped = new HashMap<>();
	private final List<Block> blocks = new ArrayList<>();
	private PaneStore.Project project;
	private String problem;
	private boolean asked;
	private boolean closed;
	private boolean gallery;
	private float grab = -1f;
	private float k = 1f;
	private float mx;
	private float my;
	private long lastFrame;

	PaneProjectScreen(PaneBrowserScreen browser, PaneStore.Kind kind, PaneStore.Hit hit, Object item) {
		super(Text.literal(hit.title()));
		this.browser = browser;
		this.kind = kind;
		this.hit = hit;
		this.item = item;
	}

	@Override
	protected void init() {
		closed = false;
		if (asked) {
			return;
		}
		asked = true;
		CompletableFuture.runAsync(() -> {
			try {
				PaneStore.Project found = PaneStore.project(hit);
				List<Block> parsed = parse(found.body());
				MinecraftClient.getInstance().execute(() -> {
					project = found;
					blocks.addAll(parsed);
				});
			} catch (Exception e) {
				MinecraftClient.getInstance().execute(() -> problem = "This page could not be loaded");
			}
		});
	}

	/** Markdown and HTML both become plain blocks of text, headings, bullets and pictures. */
	private static List<Block> parse(String body) {
		String s = body.replace("\r", "")
			.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "")
			.replaceAll("(?is)<img[^>]*?src\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>", "\n![]($1)\n")
			.replaceAll("(?i)<h[12][^>]*>", "\n# ")
			.replaceAll("(?i)<h[3-6][^>]*>", "\n## ")
			.replaceAll("(?i)<li[^>]*>", "\n- ")
			.replaceAll("(?i)<br\\s*/?>|</(p|div|h[1-6]|ul|ol|tr)>", "\n")
			.replaceAll("<[^>]+>", "")
			.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
			.replace("&#39;", "'").replace("&amp;", "&");
		List<Block> out = new ArrayList<>();
		for (String raw : s.split("\n")) {
			var images = IMAGE.matcher(raw);
			while (images.find() && out.size() < 600) {
				String url = images.group(1);
				// badges are tiny labels that only make noise here
				if (!url.contains("shields.io") && !url.contains("badge")) {
					out.add(new Block(4, url));
				}
			}
			String line = IMAGE.matcher(raw).replaceAll("")
				.replaceAll("\\[([^\\]]*)]\\([^)]*\\)", "$1")
				.replaceAll("\\*\\*|__|~~|`", "")
				.replaceAll("^\\s*>+\\s?", "")
				.replace('|', ' ').trim();
			if (line.isEmpty() || line.matches("[-=*_:\\s]+")) {
				continue;
			}
			int type = 0;
			if (line.startsWith("#")) {
				type = line.startsWith("###") ? 2 : 1;
				line = line.replaceAll("^#+\\s*", "");
			} else if (line.startsWith("- ") || line.startsWith("* ")) {
				type = 3;
				line = line.substring(2).trim();
			}
			if (!line.isEmpty() && out.size() < 600) {
				out.add(new Block(type, line));
			}
		}
		return out;
	}

	private PaneImages.Tex picture(String url) {
		if (!pictures.containsKey(url) && pictures.size() < 40) {
			pictures.put(url, null);
			PaneWebIcons.picture(url, tex -> {
				if (closed) {
					tex.close();
				} else {
					pictures.put(url, tex);
				}
			});
		}
		return pictures.get(url);
	}

	private List<String> wrap(String text, float width, float scale, boolean bold) {
		return wrapped.computeIfAbsent(width + "|" + scale + "|" + bold + "|" + text, key -> {
			List<String> lines = new ArrayList<>();
			String line = "";
			for (String word : text.split("\\s+")) {
				String next = line.isEmpty() ? word : line + " " + word;
				if (PaneUi.width(textRenderer, next, scale, bold) <= width) {
					line = next;
					continue;
				}
				if (!line.isEmpty()) {
					lines.add(line);
				}
				line = PaneKit.fit(textRenderer, word, width, scale, bold);
			}
			lines.add(line);
			return lines;
		});
	}

	private float button(DrawContext c, String id, String icon, String label, float x, float y, float w,
			boolean primary, Runnable action) {
		boolean over = PaneKit.in(mx, my, x, y, w, 20f);
		float hv = PaneAnim.approach(("page." + id).intern(), over && action != null ? 1f : 0f, 16f);
		float g = PaneAnim.spring(("page.g." + id).intern(), over && action != null ? 1.3f : 0f);
		PaneKit.button(c, textRenderer, icon, label, x - g, y - g, w + 2f * g, 20f + 2f * g, hv, primary,
			action != null);
		if (action != null) {
			areas.add(new Area(x, y, w, 20f, action));
		}
		return hv;
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		super.render(c, mouseX, mouseY, delta);
		k = Math.max(0.4f, Math.min(1f, Math.min(width / 520f, height / 280f)));
		float vw = width / k;
		float vh = height / k;
		mx = mouseX / k;
		my = mouseY / k;
		long now = System.nanoTime();
		float dt = lastFrame == 0L ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		PaneUi.px = (float) client.getWindow().getScaleFactor() * k;
		PaneUi.alpha = PaneAnim.openProgress(0f, 240f);
		areas.clear();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);

		float w = Math.min(500f, vw - 20f);
		float h = vh - 20f;
		float x = (vw - w) / 2f;
		float y = 10f;
		PaneUi.glass(c, x, y, w, h, 12f, 0xD914161C, PaneUi.BORDER);
		button(c, "back", "back", "", x + 10f, y + 10f, 20f, false, this::close);
		PaneImages.Tex icon = PaneWebIcons.get(hit.icon());
		if (icon != null) {
			icon.draw(c, x + 38f, y + 8f, 30f, 30f);
		}
		float room = w - 76f - 130f;
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, hit.title(), room, 1.1f, true), x + 76f, y + 16f,
			PaneUi.TEXT, 1.1f, true);
		String meta = (hit.curse() ? "CurseForge" : "Modrinth") + "  -  " + String.format("%,d", hit.downloads())
			+ " downloads" + (project == null || project.tags().isEmpty() ? ""
				: "  -  " + String.join(", ", project.tags()));
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, meta, room, 0.68f, false), x + 76f, y + 31f,
			PaneUi.TEXT_DIM, 0.68f, false);
		boolean working = browser.working(item);
		boolean ready = browser.ready(item);
		String label = ready ? "Done" : working ? "..." : item instanceof PaneStore.Update ? "Update" : "Install";
		button(c, "take", ready ? "check" : working ? null : "download", label, x + w - 86f, y + 12f, 76f, !ready,
			ready || working ? null : () -> browser.take(item));
		if (project != null && !project.website().isEmpty()) {
			button(c, "web", "globe", "", x + w - 112f, y + 12f, 20f, false,
				() -> net.minecraft.util.Util.getOperatingSystem().open(URI.create(project.website().replace(" ", "%20"))));
		}
		button(c, "text", null, "Description", x + 10f, y + 46f, 74f, !gallery, () -> show(false));
		int count = project == null ? 0 : project.gallery().size();
		button(c, "pics", null, "Gallery " + count, x + 90f, y + 46f, 74f, gallery,
			count == 0 ? null : () -> show(true));

		float cx = x + 12f;
		float top = y + 74f;
		float cw = w - 32f;
		float ch = h - 82f;
		c.enableScissor((int) cx - 2, (int) top, (int) (cx + cw + 2), (int) (top + ch));
		float total = 0f;
		if (project == null) {
			PaneKit.mid(c, textRenderer, problem != null ? problem : "Loading...", cx, top + 10f, PaneUi.TEXT_DIM,
				0.85f, false);
		} else if (gallery) {
			total = pictures(c, cx, top - scroll.pos, cw, top, ch);
		} else {
			total = description(c, cx, top - scroll.pos, cw, top, ch);
		}
		c.disableScissor();
		scroll.update(total, ch, dt);
		scroll.bar(c, x + w - 12f, top, ch, grab >= 0f);

		PaneToast.draw(c, textRenderer, vw, vh, mx, my);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	private void show(boolean pics) {
		gallery = pics;
		scroll.reset();
	}

	/** Returns the height of everything; only what is in view is drawn. */
	private float description(DrawContext c, float x, float y, float w, float top, float view) {
		float at = y;
		for (Block block : blocks) {
			if (block.kind() == 4) {
				// pictures load once you scroll near them
				PaneImages.Tex tex = at < top + view + 200f ? picture(block.text()) : pictures.get(block.text());
				if (tex == null) {
					continue;
				}
				float pw = Math.min(w, tex.w / 2f);
				float ph = pw * tex.h / tex.w;
				if (at + ph > top && at < top + view) {
					tex.draw(c, x, at, pw, ph);
				}
				at += ph + 6f;
				continue;
			}
			boolean head = block.kind() == 1 || block.kind() == 2;
			float scale = block.kind() == 1 ? 1.1f : block.kind() == 2 ? 0.95f : 0.8f;
			float indent = block.kind() == 3 ? 10f : 0f;
			float step = 13f * scale + 1f;
			at += head ? 6f : 0f;
			if (block.kind() == 3 && at + step > top && at < top + view) {
				PaneUi.disc(c, x + 4f, at + 4f, 1.6f, PaneUi.accent());
			}
			for (String line : wrap(block.text(), w - indent, scale, head)) {
				if (at + step > top && at < top + view) {
					PaneUi.text(c, textRenderer, line, x + indent, at, head ? PaneUi.TEXT : PaneUi.TEXT_DIM, scale,
						head, false);
				}
				at += step;
			}
			at += head ? 3f : block.kind() == 3 ? 1f : 5f;
		}
		return at - y;
	}

	private float pictures(DrawContext c, float x, float y, float w, float top, float view) {
		float cell = (w - 8f) / 2f;
		float tall = cell * 9f / 16f;
		List<PaneStore.Picture> list = project.gallery();
		for (int i = 0; i < list.size(); i++) {
			float px = x + (i % 2) * (cell + 8f);
			float py = y + (i / 2) * (tall + 18f);
			if (py + tall + 18f < top || py > top + view) {
				continue;
			}
			PaneUi.rrect(c, px, py, cell, tall, 8f, 0x28FFFFFF);
			PaneImages.Tex tex = picture(list.get(i).url());
			if (tex != null) {
				float fit = Math.min(cell / tex.w, tall / tex.h);
				tex.draw(c, px + (cell - tex.w * fit) / 2f, py + (tall - tex.h * fit) / 2f, tex.w * fit, tex.h * fit);
			}
			PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, list.get(i).title(), cell, 0.68f, false), px,
				py + tall + 8f, PaneUi.TEXT_DIM, 0.68f, false);
		}
		return (list.size() + 1) / 2 * (tall + 18f);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		float x = (float) click.x() / k;
		float y = (float) click.y() / k;
		if (click.button() != 0) {
			return super.mouseClicked(click, doubled);
		}
		if (PaneToast.click(x, y)) {
			return true;
		}
		float w = Math.min(500f, width / k - 20f);
		float right = (width / k + w) / 2f;
		if (scroll.max > 0f && x >= right - 16f && x < right - 6f && y >= scroll.trackY
				&& y < scroll.trackY + scroll.trackH) {
			grab = scroll.grab(y);
			return true;
		}
		for (Area a : areas) {
			if (PaneKit.in(x, y, a.x(), a.y(), a.w(), a.h())) {
				PaneSound.click(1.0f);
				a.action().run();
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (grab >= 0f) {
			scroll.drag((float) click.y() / k, grab);
			return true;
		}
		return super.mouseDragged(click, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		grab = -1f;
		return super.mouseReleased(click);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		scroll.wheel(vertical);
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		return super.keyPressed(input);
	}

	@Override
	public void removed() {
		closed = true;
		pictures.values().forEach(t -> {
			if (t != null) {
				t.close();
			}
		});
		pictures.clear();
	}

	@Override
	public void close() {
		client.setScreen(browser);
	}
}
