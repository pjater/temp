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
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

public final class PaneProjectScreen extends Screen {
	private record Area(float x, float y, float w, float h, Runnable action) {
	}

	final PaneBrowserScreen browser;
	private final PaneStore.Kind kind;
	private final PaneStore.Hit hit;
	private final Object item;
	private final List<Area> areas = new ArrayList<>();
	private final PaneScroll scroll = new PaneScroll();
	private final Map<String, PaneImages.Tex> pictures = new HashMap<>();
	private final Map<String, List<List<PaneMarkdown.Span>>> wrapped = new HashMap<>();
	private final List<PaneMarkdown.Block> blocks = new ArrayList<>();
	private PaneStore.Project project;
	private String problem;
	private boolean asked;
	private boolean closed;
	/** 0 description, 1 gallery, 2 versions. */
	private int tab;
	private List<PaneStore.Version> versions;
	private String versionProblem;
	/** The checksum of the file of this project that you have, or "". */
	private String mine = "";
	private boolean askedVersions;
	/** The address under the mouse, shown at the bottom so you see where a click goes. */
	private String hovered;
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
				List<PaneMarkdown.Block> parsed = PaneMarkdown.parse(found.body(), hit.curse());
				MinecraftClient.getInstance().execute(() -> {
					project = found;
					blocks.addAll(parsed);
				});
			} catch (Exception e) {
				MinecraftClient.getInstance().execute(() -> problem = "This page could not be loaded");
			}
		});
	}

	private PaneImages.Tex picture(String url) {
		return picture(url, false);
	}

	private PaneImages.Tex picture(String url, boolean rounded) {
		String key = rounded ? "round " + url : url;
		if (!pictures.containsKey(key) && pictures.size() < 40) {
			pictures.put(key, null);
			PaneWebIcons.picture(url, rounded, tex -> {
				if (closed) {
					tex.close();
				} else {
					pictures.put(key, tex);
				}
			});
		}
		return pictures.get(key);
	}

	/** Wraps the text to lines; each line is a list of pieces that are either plain or one link. */
	private List<List<PaneMarkdown.Span>> wrap(List<PaneMarkdown.Span> spans, float width, float scale, boolean bold) {
		return wrapped.computeIfAbsent(width + "|" + scale + "|" + bold + "|" + spans, key -> {
			List<List<PaneMarkdown.Span>> lines = new ArrayList<>();
			List<PaneMarkdown.Span> line = new ArrayList<>();
			float used = 0f;
			boolean space = false;
			for (PaneMarkdown.Span span : spans) {
				var words = Pattern.compile("\\s+|\\S+").matcher(span.text());
				while (words.find()) {
					String word = words.group();
					if (word.isBlank()) {
						space = true;
						continue;
					}
					String piece = space && !line.isEmpty() ? " " + word : word;
					if (!line.isEmpty() && used + PaneUi.width(textRenderer, piece, scale, bold) > width) {
						lines.add(line);
						line = new ArrayList<>();
						used = 0f;
						piece = word;
					}
					space = false;
					if (line.isEmpty() && PaneUi.width(textRenderer, piece, scale, bold) > width) {
						piece = PaneKit.fit(textRenderer, piece, width, scale, bold);
					}
					used += PaneUi.width(textRenderer, piece, scale, bold);
					PaneMarkdown.Span last = line.isEmpty() ? null : line.get(line.size() - 1);
					if (last != null && Objects.equals(last.url(), span.url())) {
						line.set(line.size() - 1, new PaneMarkdown.Span(last.text() + piece, span.url()));
					} else {
						// the space in front of a link is not part of the link
						if (piece.startsWith(" ") && span.url() != null) {
							line.add(new PaneMarkdown.Span(" ", null));
							piece = piece.substring(1);
						}
						line.add(new PaneMarkdown.Span(piece, span.url()));
					}
				}
			}
			if (!line.isEmpty()) {
				lines.add(line);
			}
			return lines;
		});
	}

	/** Makes a rectangle of the description clickable, as far as it is in view. Returns whether the mouse is on it. */
	private boolean link(String url, float x, float y, float w, float h, float top, float view) {
		float from = Math.max(y, top);
		float to = Math.min(y + h, top + view);
		if (to <= from) {
			return false;
		}
		areas.add(new Area(x, from, w, to - from, () -> open(url)));
		boolean over = PaneKit.in(mx, my, x, from, w, to - from);
		if (over) {
			hovered = url;
		}
		return over;
	}

	private static void open(String url) {
		net.minecraft.util.Util.getOperatingSystem().open(URI.create(url));
	}

	private float chip(DrawContext c, String label, String url, float x, float y, float w, float top, float view) {
		float wide = Math.min(w, PaneUi.width(textRenderer, label, 0.8f, false) + 30f);
		if (y + 18f > top && y < top + view) {
			boolean over = link(url, x, y, wide, 18f, top, view);
			PaneKit.button(c, textRenderer, "globe", PaneKit.fit(textRenderer, label, wide - 24f, 0.8f, false), x, y,
				wide, 18f, over ? 1f : 0f, false, true);
		}
		return wide;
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
		hovered = null;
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
		browser.scan();
		boolean working = browser.working(item);
		boolean installed = !working && browser.installed(item);
		boolean ready = browser.ready(item) || installed;
		String label = installed ? "Installed" : ready ? "Done" : working ? "..."
			: item instanceof PaneStore.Update ? "Update" : "Install";
		if (installed) {
			PaneBrowserScreen.installedPill(c, textRenderer, x + w - 86f, y + 12f, 76f);
		} else {
			button(c, "take", ready ? "check" : working ? null : "download", label, x + w - 86f, y + 12f, 76f, !ready,
				ready || working ? null : () -> browser.take(item));
		}
		if (project != null && !project.website().isEmpty()) {
			button(c, "web", "globe", "", x + w - 112f, y + 12f, 20f, false,
				() -> net.minecraft.util.Util.getOperatingSystem().open(URI.create(project.website().replace(" ", "%20"))));
		}
		button(c, "text", null, "Description", x + 10f, y + 46f, 74f, tab == 0, () -> show(0));
		int count = project == null ? 0 : project.gallery().size();
		button(c, "pics", null, "Gallery " + count, x + 90f, y + 46f, 74f, tab == 1,
			count == 0 ? null : () -> show(1));
		button(c, "versions", null, "Versions", x + 170f, y + 46f, 74f, tab == 2, () -> show(2));

		float cx = x + 12f;
		float top = y + 74f;
		float cw = w - 32f;
		float ch = h - 82f;
		c.enableScissor((int) cx - 2, (int) top, (int) (cx + cw + 2), (int) (top + ch));
		float total = 0f;
		if (tab == 2) {
			total = versions(c, cx, top - scroll.pos, cw, top, ch);
		} else if (project == null) {
			PaneKit.mid(c, textRenderer, problem != null ? problem : "Loading...", cx, top + 10f, PaneUi.TEXT_DIM,
				0.85f, false);
		} else if (tab == 1) {
			total = pictures(c, cx, top - scroll.pos, cw, top, ch);
		} else {
			total = description(c, cx, top - scroll.pos, cw, top, ch);
		}
		c.disableScissor();
		scroll.update(total, ch, dt);
		scroll.bar(c, x + w - 12f, top, ch, grab >= 0f);
		if (hovered != null) {
			String where = PaneKit.fit(textRenderer, hovered, w - 30f, 0.68f, false);
			float ww = PaneUi.width(textRenderer, where, 0.68f, false) + 12f;
			PaneUi.rrect(c, x + 8f, y + h - 20f, ww, 14f, 5f, 0xF2101216);
			PaneKit.mid(c, textRenderer, where, x + 14f, y + h - 13f, PaneUi.TEXT, 0.68f, false);
		}

		PaneToast.draw(c, textRenderer, vw, vh, mx, my);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	private void show(int to) {
		tab = to;
		scroll.reset();
		if (to == 2 && (!askedVersions || versionProblem != null)) {
			loadVersions();
		}
	}

	private void loadVersions() {
		askedVersions = true;
		versionProblem = null;
		CompletableFuture.runAsync(() -> {
			try {
				List<PaneStore.Version> found = PaneStore.versions(kind, hit);
				MinecraftClient.getInstance().execute(() -> versions = found);
				java.nio.file.Path file = PaneStore.installedFile(kind, browser.folder(), hit);
				String sum = file == null ? "" : PaneStore.sha1(file);
				MinecraftClient.getInstance().execute(() -> mine = sum);
			} catch (Exception e) {
				MinecraftClient.getInstance().execute(() -> versionProblem = "The versions could not be loaded");
			}
		});
	}

	private float versions(DrawContext c, float x, float y, float w, float top, float view) {
		if (versions == null || versions.isEmpty()) {
			String text = versionProblem != null ? versionProblem : versions == null ? "Loading..."
				: "No versions for " + PaneJars.gameVersion();
			PaneKit.mid(c, textRenderer, text, x, top + 10f, PaneUi.TEXT_DIM, 0.85f, false);
			return 0f;
		}
		boolean restart = browser.waitsForRestart(hit);
		boolean occupied = browser.busyWith(hit);
		float row = 30f;
		for (int i = 0; i < versions.size(); i++) {
			float at = y + i * row;
			if (at + row < top || at > top + view) {
				continue;
			}
			PaneStore.Version v = versions.get(i);
			PaneStore.Pick pick = new PaneStore.Pick(hit, v);
			PaneUi.rrect(c, x, at, w, row - 4f, 8f, 0x28FFFFFF);
			PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, v.name(), w - 92f, 0.82f, true), x + 8f, at + 8f,
				PaneUi.TEXT, 0.82f, true);
			String meta = v.channel() + "  -  " + v.date() + "  -  " + String.format("%,d", v.downloads())
				+ " downloads";
			PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, meta, w - 92f, 0.65f, false), x + 8f, at + 18.5f,
				PaneUi.TEXT_DIM, 0.65f, false);
			boolean working = browser.working(pick);
			boolean ready = browser.ready(pick);
			boolean current = !ready && v.file() != null && !mine.isEmpty() && mine.equalsIgnoreCase(v.file().sha1())
				&& !restart;
			String label = working ? "..." : ready ? "Done" : current ? "Current" : v.file() == null ? "Website only"
				: restart ? "Restart first" : "Install";
			boolean can = label.equals("Install") && !occupied;
			float bx = x + w - 78f;
			float by = at + 4f;
			float from = Math.max(by, top);
			float to = Math.min(by + 18f, top + view);
			boolean over = can && to > from && PaneKit.in(mx, my, bx, from, 72f, to - from);
			PaneKit.button(c, textRenderer, ready || current ? "check" : can ? "download" : null, label, bx, by, 72f, 18f,
				over ? 1f : 0f, can, can);
			if (can && to > from) {
				areas.add(new Area(bx, from, 72f, to - from, () -> browser.take(pick)));
			}
		}
		return versions.size() * row;
	}

	/** Returns the height of everything; only what is in view is drawn. */
	private float description(DrawContext c, float x, float y, float w, float top, float view) {
		float at = y;
		for (PaneMarkdown.Block block : blocks) {
			if (block.kind() == 4) {
				// pictures load once you scroll near them
				PaneImages.Tex tex = at < top + view + 200f ? picture(block.text()) : pictures.get(block.text());
				if (tex == null) {
					// a linked picture that cannot be shown stays usable as a button
					if (block.link() != null && !block.link().isEmpty()) {
						chip(c, URI.create(block.link()).getHost() == null ? "Open link"
							: URI.create(block.link()).getHost(), block.link(), x, at, w, top, view);
						at += 23f;
					}
					continue;
				}
				float pw = Math.min(w, tex.w / 2f);
				float ph = pw * tex.h / tex.w;
				if (at + ph > top && at < top + view) {
					tex.draw(c, x, at, pw, ph);
					if (block.link() != null && !block.link().isEmpty()) {
						link(block.link(), x, at, pw, ph, top, view);
					}
				}
				at += ph + 6f;
				continue;
			}
			if (block.kind() == 5) {
				float across = 0f;
				for (PaneMarkdown.Span b : block.spans()) {
					float need = Math.min(w, PaneUi.width(textRenderer, b.text(), 0.8f, false) + 30f);
					if (across > 0f && across + need > w) {
						across = 0f;
						at += 23f;
					}
					across += chip(c, b.text(), b.url(), x + across, at, w, top, view) + 5f;
				}
				at += 25f;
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
			for (List<PaneMarkdown.Span> line : wrap(block.spans(), w - indent, scale, head)) {
				if (at + step > top && at < top + view) {
					float across = x + indent;
					for (PaneMarkdown.Span part : line) {
						float wide = PaneUi.width(textRenderer, part.text(), scale, head);
						int color = head ? PaneUi.TEXT : PaneUi.TEXT_DIM;
						if (part.url() != null) {
							boolean over = link(part.url(), across, at - 2f, wide, step, top, view);
							color = over ? 0xFFFFFFFF : PaneUi.accent();
							PaneUi.rrect(c, across, at + 9f * scale, wide, over ? 1f : 0.5f, 0f, color);
						}
						PaneUi.text(c, textRenderer, part.text(), across, at, color, scale, head, false);
						across += wide;
					}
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
			PaneImages.Tex tex = picture(list.get(i).url(), true);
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
