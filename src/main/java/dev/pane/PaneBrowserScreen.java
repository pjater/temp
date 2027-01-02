package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PaneBrowserScreen extends Screen {
	private record Area(float x, float y, float w, float h, Runnable action) {
	}

	private static final float ROW = 46f;
	private static final int PER_PAGE = 20;
	/** One download at a time: two mods can need the same library. */
	private static final ExecutorService DOWNLOADS = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "pane-download");
		t.setDaemon(true);
		return t;
	});
	/** 0 both sites, 1 Modrinth, 2 CurseForge; kept while the game runs. */
	private static int source;
	/** Leave out what you already have; kept while the game runs. */
	private static boolean hideInstalled;
	/** The last site page in the list: with installed ones hidden, more than one is fetched to fill it. */
	private int last;
	private boolean loadingMore;
	private boolean noMore;

	private final Screen parent;
	private final PaneStore.Kind kind;
	private final Path folder;
	private final List<Area> areas = new ArrayList<>();
	private final PaneSearch search = new PaneSearch("browser");
	private final PaneScroll scroll = new PaneScroll();
	private final Set<Object> busy = new HashSet<>();
	private final Set<Object> done = new HashSet<>();
	private final Map<String, Float> pills = new HashMap<>();
	private List<PaneStore.Hit> hits = new ArrayList<>();
	private List<PaneStore.Update> updates = new ArrayList<>();
	private Map<String, PaneStore.Hit> projects = new HashMap<>();
	private boolean updating;
	/** What is already in your folder; looked up again when the folder changes. */
	private PaneStore.Have have = PaneStore.Have.NOTHING;
	private boolean scanning;
	private long scannedFolder = -1L;
	private long lookedAt;
	private boolean loading;
	private boolean checking;
	private boolean started;
	private boolean added;
	private String problem = "";
	private String searched = "";
	private String typed = "";
	private long typedAt;
	private long shownAt;
	private long lastFrame;
	private int page;
	private int total;
	private int request;
	private float k = 1f;
	private float mx;
	private float my;
	private float grab = -1f;
	private float[] clip;
	/** Mods whose new version waits for a restart: no second switch before that. */
	private static final Set<String> switched = new HashSet<>();

	/** False until it is certain what you have; the list waits for that, but never long. */
	private boolean knows;
	private final long openedAt = System.currentTimeMillis();

	private PaneBrowserScreen(Screen parent, PaneStore.Kind kind, Path folder) {
		super(Text.literal("Get " + kind.label));
		this.parent = parent;
		this.kind = kind;
		this.folder = folder;
		PaneStore.Have known = PaneInstalled.known(folder);
		this.have = known != null ? known : PaneStore.Have.NOTHING;
		this.knows = known != null || kind == PaneStore.Kind.WORLD;
	}

	public static void open(Screen parent, PaneStore.Kind kind, Path folder) {
		MinecraftClient.getInstance().setScreen(new PaneBrowserScreen(parent, kind, folder));
	}

	private boolean needsKey() {
		return (kind == PaneStore.Kind.WORLD || source == 2) && PaneStore.curseKey().isEmpty();
	}

	@Override
	protected void init() {
		if (!started) {
			started = true;
			scan();
			search(0);
			checkUpdates();
		}
	}

	private static String why(Throwable e) {
		return e.getMessage() == null ? e.toString() : e.getMessage();
	}

	private void search(int to) {
		searched = search.query;
		page = to;
		last = to;
		loadingMore = false;
		noMore = false;
		scroll.reset();
		hits = new ArrayList<>();
		problem = "";
		int mine = ++request;
		if (needsKey()) {
			loading = false;
			total = 0;
			return;
		}
		loading = true;
		String query = searched;
		int from = source;
		CompletableFuture.runAsync(() -> {
			PaneStore.Page found = null;
			String error = null;
			try {
				found = PaneStore.search(kind, query, to * PER_PAGE, from);
			} catch (Exception e) {
				error = why(e);
			}
			PaneStore.Page result = found;
			String failed = error;
			MinecraftClient.getInstance().execute(() -> {
				// an older search that comes in late is dropped
				if (mine != request) {
					return;
				}
				loading = false;
				shownAt = System.currentTimeMillis();
				if (failed != null) {
					problem = failed;
					PaneToast.error("Search failed", failed);
				} else {
					hits = result.hits();
					total = result.total();
				}
			});
		});
	}

	/** The search results to draw. What you install right now stays, so it does not vanish under your mouse. */
	private List<PaneStore.Hit> shown() {
		return !hideInstalled || kind == PaneStore.Kind.WORLD ? hits
			: hits.stream().filter(h -> done.contains(h) || !have.has(h)).toList();
	}

	private void more() {
		loadingMore = true;
		int mine = request;
		int next = last + 1;
		String query = searched;
		int from = source;
		CompletableFuture.runAsync(() -> {
			PaneStore.Page found = null;
			try {
				found = PaneStore.search(kind, query, next * PER_PAGE, from);
			} catch (Exception e) {
				// what is there stays; no further pages are tried
			}
			PaneStore.Page result = found;
			MinecraftClient.getInstance().execute(() -> {
				if (mine != request) {
					return;
				}
				loadingMore = false;
				if (result == null || result.hits().isEmpty()) {
					noMore = true;
					return;
				}
				last = next;
				List<PaneStore.Hit> all = new ArrayList<>(hits);
				result.hits().stream().filter(h -> !all.contains(h)).forEach(all::add);
				hits = all;
			});
		});
	}

	private void checkUpdates() {
		if (kind == PaneStore.Kind.WORLD) {
			return;
		}
		checking = true;
		CompletableFuture.runAsync(() -> {
			List<PaneStore.Update> found = new ArrayList<>();
			Map<String, PaneStore.Hit> names = new HashMap<>();
			String error = null;
			try {
				found = PaneStore.updates(kind, folder);
				names = PaneStore.projects(found);
			} catch (Exception e) {
				error = why(e);
			}
			List<PaneStore.Update> result = found;
			Map<String, PaneStore.Hit> info = names;
			String failed = error;
			MinecraftClient.getInstance().execute(() -> {
				checking = false;
				updates = result;
				projects = info;
				if (failed != null) {
					PaneToast.error("Could not check for updates", failed);
				}
			});
		});
	}

	private String name(PaneStore.Update update) {
		PaneStore.Hit hit = projects.get(update.project());
		return hit != null ? hit.title() : update.old().getFileName().toString();
	}

	void scan() {
		long now = System.currentTimeMillis();
		if (scanning || now - lookedAt < 1000L) {
			return;
		}
		lookedAt = now;
		long changed = folder.toFile().lastModified();
		if (changed == scannedFolder) {
			return;
		}
		scannedFolder = changed;
		scanning = true;
		CompletableFuture.runAsync(() -> {
			try {
				PaneStore.Have names = PaneStore.haveByName(kind, folder);
				// names are shown at once, without losing what the sites said last time
				MinecraftClient.getInstance().execute(() -> have = new PaneStore.Have(have.ids(), names.names()));
				PaneStore.Have all = PaneStore.have(kind, folder, names);
				MinecraftClient.getInstance().execute(() -> {
					have = all;
					PaneInstalled.remember(folder, all);
				});
			} finally {
				MinecraftClient.getInstance().execute(() -> {
					scanning = false;
					if (!knows) {
						knows = true;
						shownAt = System.currentTimeMillis();
					}
				});
			}
		});
	}

	/** True for a search result or page of something that is in your folder already. */
	boolean installed(Object item) {
		// a world can be added as often as you like
		return kind != PaneStore.Kind.WORLD && item instanceof PaneStore.Hit hit && (done.contains(item) || have.has(hit));
	}

	boolean working(Object item) {
		return busy.contains(item);
	}

	boolean ready(Object item) {
		return done.contains(item);
	}

	/** Old file name to new file name of the packs that were updated here. */
	private final Map<String, String> swapped = new HashMap<>();

	Path folder() {
		return folder;
	}

	boolean waitsForRestart(PaneStore.Hit hit) {
		return kind == PaneStore.Kind.MOD && (switched.contains(hit.id()) || updates.stream()
			.anyMatch(u -> u.project().equals(hit.id()) && (busy.contains(u) || done.contains(u))));
	}

	/** One version of a project at a time. */
	boolean busyWith(PaneStore.Hit hit) {
		return busy.contains(hit) || busy.stream().anyMatch(o -> o instanceof PaneStore.Pick p && p.hit().equals(hit));
	}

	void take(Object item) {
		if (busy.contains(item) || done.contains(item) || installed(item)) {
			return;
		}
		String title = item instanceof PaneStore.Hit hit ? hit.title()
			: item instanceof PaneStore.Pick pick ? pick.hit().title() : name((PaneStore.Update) item);
		busy.add(item);
		DOWNLOADS.execute(() -> {
			String message = null;
			String error = null;
			String made = null;
			PaneStore.Placed placed = null;
			try {
				if (item instanceof PaneStore.Pick pick) {
					placed = PaneStore.install(kind, pick, folder);
					message = placed.message();
				} else {
					message = item instanceof PaneStore.Hit hit ? PaneStore.install(kind, hit, folder)
						: PaneStore.update(kind, (PaneStore.Update) item);
				}
				if (kind == PaneStore.Kind.WORLD) {
					made = PaneStore.takeWorld();
				}
			} catch (Exception e) {
				error = why(e);
			}
			String result = message;
			String failed = error;
			String world = made;
			PaneStore.Placed version = placed;
			MinecraftClient.getInstance().execute(() -> {
				busy.remove(item);
				if (failed != null) {
					PaneToast.error((item instanceof PaneStore.Update ? "Could not update " : "Could not install ") + title,
						failed);
				} else {
					if (item instanceof PaneStore.Pick pick) {
						// only the version picked last is the one you have
						done.removeIf(o -> o instanceof PaneStore.Pick p && p.hit().equals(pick.hit()));
						if (version.old() != null) {
							swapped.replaceAll((from, to) -> to.equals(version.old()) ? version.file() : to);
							swapped.put(version.old(), version.file());
							if (kind == PaneStore.Kind.MOD) {
								switched.add(pick.hit().id());
							}
						}
						scannedFolder = -1L;
					}
					done.add(item);
					added = true;
					PaneToast.success(title, result);
					if (item instanceof PaneStore.Update u) {
						swapped.put(u.old().getFileName().toString(), u.latest().file());
					}
					if (world != null) {
						play(world);
					}
				}
			});
		});
	}

	/** Straight into a world that was just installed, unless you have gone somewhere else meanwhile. */
	private void play(String world) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Screen now = mc.currentScreen;
		boolean here = now == this || now instanceof PaneProjectScreen page && page.browser == this;
		if (mc.world != null || !here) {
			return;
		}
		PaneSearch.blur();
		PaneDrop.close();
		mc.createIntegratedServerLoader().start(world, () -> mc.setScreen(this));
	}

	private boolean over(float x, float y, float w, float h) {
		return !PaneDrop.open() && PaneKit.in(mx, my, x, y, w, h)
			&& (clip == null || PaneKit.in(mx, my, clip[0], clip[1], clip[2], clip[3]));
	}

	/** A clickable rectangle; returns how far it is hovered (0..1). Later ones lie on top. */
	private float area(String id, float x, float y, float w, float h, Runnable action) {
		boolean hot = over(x, y, w, h);
		if (action != null && (clip == null || y + h > clip[1] && y < clip[1] + clip[3])) {
			float top = clip == null ? y : Math.max(y, clip[1]);
			float bottom = clip == null ? y + h : Math.min(y + h, clip[1] + clip[3]);
			areas.add(new Area(x, top, w, bottom - top, action));
		}
		return PaneAnim.approach(("browser." + id).intern(), hot ? 1f : 0f, 16f);
	}

	private void button(DrawContext c, String id, String icon, String label, float x, float y, float w, float h,
			boolean primary, Runnable action) {
		float hv = area(id, x, y, w, h, action);
		boolean pressed = over(x, y, w, h) && grab == -2f;
		float g = PaneAnim.spring(("browser.g." + id).intern(), over(x, y, w, h) && action != null
			? pressed ? -1.2f : 1.3f : 0f);
		PaneKit.button(c, textRenderer, icon, label, x - g, y - g, w + 2f * g, h + 2f * g, hv, primary, action != null);
	}

	private void segments(DrawContext c, String id, String[] icons, String[] labels, int active, float x, float y,
			float cell, java.util.function.IntConsumer pick) {
		float gap = 3f;
		PaneUi.rrect(c, x, y, cell * labels.length + gap * (labels.length - 1) + 4f, 20f, 8f, PaneUi.FIELD);
		float pos = pills.getOrDefault(id, (float) active);
		pos += (active - pos) * 0.25f;
		pills.put(id, pos);
		PaneUi.rrect(c, x + 2f + pos * (cell + gap), y + 2f, cell, 16f, 6f, PaneUi.accent());
		for (int i = 0; i < labels.length; i++) {
			int index = i;
			float cx = x + 2f + i * (cell + gap);
			float hv = area(id + i, cx, y + 2f, cell, 16f, () -> pick.accept(index));
			float on = PaneAnim.clamp01(1f - Math.abs(pos - i));
			PaneUi.rrect(c, cx, y + 2f, cell, 16f, 6f, PaneUi.fade(0x26FFFFFF, hv * (1f - on)));
			int color = PaneRender.lerp(PaneUi.TEXT_DIM, PaneUi.TEXT, Math.max(on, hv));
			float text = PaneUi.width(textRenderer, labels[i], 0.76f, false);
			float left = cx + (cell - text - (icons == null ? 0f : 13f)) / 2f;
			if (icons != null) {
				PaneUi.vector(c, icons[i], left + 4.5f, y + 10f, 9f, color);
				left += 13f;
			}
			PaneKit.mid(c, textRenderer, labels[i], left, y + 10f, color, 0.76f, false);
		}
	}

	private void centered(DrawContext c, String s, float cx, float cy, int color, float scale) {
		PaneKit.mid(c, textRenderer, s, cx - PaneUi.width(textRenderer, s, scale, false) / 2f, cy, color, scale, false);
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
		// search while typing, once the keys rest for a moment
		if (!typed.equals(search.query)) {
			typed = search.query;
			typedAt = System.currentTimeMillis();
		} else if (!typed.equals(searched) && System.currentTimeMillis() - typedAt > 450L) {
			updating = false;
			search(0);
		}
		PaneUi.px = (float) client.getWindow().getScaleFactor() * k;
		PaneUi.alpha = PaneAnim.openProgress(0f, 240f);
		scan();
		areas.clear();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);

		float w = Math.min(500f, vw - 20f);
		float h = vh - 20f;
		float x = (vw - w) / 2f;
		float y = 10f;
		PaneUi.glass(c, x, y, w, h, 12f, 0xD914161C, PaneUi.BORDER);
		header(c, x, y, w);
		if (needsKey()) {
			keyPanel(c, x, y, w, h);
		} else {
			list(c, x + 10f, y + 62f, w - 20f, h - 62f - 34f, dt);
		}
		footer(c, x, y + h - 28f, w);

		PaneDrop.draw(c, textRenderer, vw, vh, mx, my);
		PaneToast.draw(c, textRenderer, vw, vh, mx, my);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	private void header(DrawContext c, float x, float y, float w) {
		button(c, "back", "back", "", x + 10f, y + 8f, 20f, 20f, false, this::close);
		PaneKit.mid(c, textRenderer, "Get " + kind.label, x + 38f, y + 18f, PaneUi.TEXT, 1.1f, true);
		float left = x + 44f + PaneUi.width(textRenderer, "Get " + kind.label, 1.1f, true);
		float right = x + w - 36f;
		button(c, "folder", "folder", "", x + w - 30f, y + 8f, 20f, 20f, false,
			() -> net.minecraft.util.Util.getOperatingSystem().open(folder.toFile()));
		float sw = Math.max(70f, right - left);
		search.draw(c, textRenderer, right - sw, y + 10f, sw, area("search", right - sw, y + 10f, sw, 16f, search::focus));
		if (kind == PaneStore.Kind.WORLD) {
			return;
		}
		String count = updates.isEmpty() ? "Updates" : "Updates " + updates.size();
		segments(c, "tab", new String[] {"grid", "update"}, new String[] {"Browse", count}, updating ? 1 : 0, x + 10f,
			y + 36f, 68f, i -> {
				updating = i == 1;
				scroll.reset();
				shownAt = System.currentTimeMillis();
			});
		if (!updating) {
			String[] views = {"v_list", "v_grid", "v_gallery"};
			for (int i = 0; i < views.length; i++) {
				int to = i;
				button(c, "view." + i, views[i], "", x + 255f + i * 20f, y + 36f, 19f, 20f, view() == i, () -> {
					PaneConfig.get().browserView = to;
					PaneConfig.save();
					scroll.reset();
					shownAt = System.currentTimeMillis();
				});
			}
			button(c, "hide", hideInstalled ? "check" : null, "Hide installed", x + 160f, y + 36f, 92f, 20f,
				hideInstalled, () -> {
					hideInstalled = !hideInstalled;
					scroll.reset();
					shownAt = System.currentTimeMillis();
				});
			segments(c, "source", null, new String[] {"Both", "Modrinth", "CurseForge"}, source, x + w - 184f, y + 36f, 56f,
				i -> {
					if (source != i) {
						source = i;
						search(0);
					}
				});
		}
	}

	private void keyPanel(DrawContext c, float x, float y, float w, float h) {
		float cx = x + w / 2f;
		float cy = y + h / 2f;
		centered(c, "CurseForge needs an API key", cx, cy - 30f, PaneUi.TEXT, 1f);
		centered(c, "Copy your key on the CurseForge console, then paste it here", cx, cy - 16f, PaneUi.TEXT_DIM, 0.78f);
		button(c, "console", "globe", "Open console", cx - 106f, cy, 100f, 22f, false,
			() -> net.minecraft.util.Util.getOperatingSystem().open(URI.create("https://console.curseforge.com")));
		button(c, "paste", "copy", "Paste key", cx + 6f, cy, 100f, 22f, true, () -> {
			PaneStore.curseKey(client.keyboard.getClipboard());
			if (PaneStore.curseKey().isEmpty()) {
				PaneToast.error("No key saved", "Your clipboard is empty or the key file cannot be written.");
			} else {
				search(0);
			}
		});
	}

	private void list(DrawContext c, float x, float y, float w, float h, float dt) {
		List<PaneStore.Update> waiting = updates.stream().filter(u -> !done.contains(u) && !busy.contains(u)).toList();
		if (updating && !waiting.isEmpty()) {
			PaneKit.mid(c, textRenderer, waiting.size() + (waiting.size() == 1 ? " update ready" : " updates ready"), x + 2f,
				y + 10f, PaneUi.TEXT_DIM, 0.8f, false);
			button(c, "all", "download", "Update all", x + w - 86f, y, 86f, 20f, true, () -> waiting.forEach(this::take));
			y += 26f;
			h -= 26f;
		}
		// at most five extra pages, so a very full folder does not keep asking the sites
		if (!updating && hideInstalled && knows && !loading && !loadingMore && !noMore && problem.isEmpty()
				&& shown().size() < 8 && (last + 1) * PER_PAGE < total && last - page < 5) {
			more();
		}
		List<?> items = updating ? updates : shown();
		if (!updating && !knows && System.currentTimeMillis() - openedAt < 2500L) {
			items = List.of();
		}
		boolean wait = updating ? checking
			: loading || loadingMore && items.isEmpty() || !knows && System.currentTimeMillis() - openedAt < 2500L;
		boolean tiles = !updating && view() > 0;
		boolean big = view() == 2;
		int cols = big ? 3 : 2;
		float cw = (w - 8f - (cols - 1) * 6f) / cols;
		// a picture in 16:9 with two rows under it, or a low card
		float ch = big ? (cw - 8f) * 9f / 16f + 50f : 62f;
		scroll.update(tiles ? (items.size() + cols - 1) / cols * (ch + 6f) : items.size() * ROW, h, dt);
		// a little room above and below: a hovered card swells, and would be cut off otherwise
		clip = new float[] {x - 3f, y - 4f, w + 6f, h + 8f};
		c.enableScissor((int) Math.floor(x - 3f), (int) Math.floor(y - 4f), (int) Math.ceil(x + w + 3f),
			(int) Math.ceil(y + h + 4f));
		float alpha = PaneUi.alpha;
		for (int i = 0; i < items.size(); i++) {
			float ry = y + (tiles ? i / cols * (ch + 6f) : i * ROW) - scroll.pos;
			if (ry + (tiles ? ch : ROW) < y || ry > y + h) {
				// pictures a few rows away are fetched already, so scrolling does not have to wait for them
				if (tiles && ry + ch > y - 2f * ch && ry < y + h + 3f * ch) {
					PaneStore.Hit soon = (PaneStore.Hit) items.get(i);
					PaneWebIcons.get(soon.icon());
					if (big) {
						banner(soon);
					}
				}
				continue;
			}
			// the cards come in one after another
			float in = PaneAnim.enabled()
				? PaneAnim.easeOut((System.currentTimeMillis() - shownAt - Math.min(i, 8) * 30f) / 260f) : 1f;
			PaneUi.alpha = alpha * in;
			if (tiles) {
				tile(c, (PaneStore.Hit) items.get(i), x + i % cols * (cw + 6f), ry + (1f - in) * 10f, cw, ch, big);
			} else {
				card(c, items.get(i), i, x, ry + (1f - in) * 10f, w - 8f);
			}
		}
		PaneUi.alpha = alpha;
		if (wait) {
			// placeholders that breathe while the list is on its way
			float glow = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 220.0);
			for (int i = 0; i * ROW < h; i++) {
				PaneUi.rrect(c, x, y + i * ROW, w - 8f, ROW - 6f, 10f, PaneUi.fade(0x30FFFFFF, 0.3f + 0.35f * glow));
				PaneUi.rrect(c, x + 8f, y + i * ROW + 6f, 28f, 28f, 7f, 0x20FFFFFF);
				PaneUi.rrect(c, x + 44f, y + i * ROW + 10f, 90f, 7f, 3.5f, 0x20FFFFFF);
				PaneUi.rrect(c, x + 44f, y + i * ROW + 24f, w * 0.55f, 6f, 3f, 0x18FFFFFF);
			}
		} else if (items.isEmpty()) {
			String text = updating ? "Everything that could be checked is up to date"
				: !problem.isEmpty() ? "The search did not work"
				: hits.isEmpty() ? "Nothing found" : "You already have everything here";
			PaneUi.vector(c, updating ? "check" : problem.isEmpty() ? "search" : "warn", x + w / 2f, y + h / 2f - 14f, 22f,
				PaneUi.TEXT_DIM);
			centered(c, text, x + w / 2f, y + h / 2f + 6f, PaneUi.TEXT_DIM, 0.85f);
			if (!updating && !problem.isEmpty()) {
				button(c, "retry", "update", "Try again", x + w / 2f - 40f, y + h / 2f + 18f, 80f, 20f, true,
					() -> search(page));
			}
		}
		c.disableScissor();
		clip = null;
		scroll.bar(c, x + w - 3f, y, h, grab >= 0f);
	}

	private void card(DrawContext c, Object item, int index, float x, float y, float w) {
		PaneStore.Update update = item instanceof PaneStore.Update u ? u : null;
		PaneStore.Hit hit = update == null ? (PaneStore.Hit) item : projects.get(update.project());
		String title = update == null ? hit.title() : name(update);
		float h = ROW - 6f;
		String id = (update == null ? "hit." + hit.curse() + hit.id() : "up." + update.old().getFileName());
		// (the same id for both sites, so the card does not animate anew after a switch)
		float hv = area("card." + id, x, y, w, h,
			hit == null ? null : () -> client.setScreen(new PaneProjectScreen(this, kind, hit, item)));
		PaneUi.pushHover(c, "browser." + id, over(x, y, w, h), x, y, w, h);
		PaneUi.rrect(c, x, y, w, h, 10f, PaneUi.fade(0x40FFFFFF, 0.32f + 0.38f * hv));
		PaneUi.rrectBorder(c, x, y, w, h, 10f, 1f, PaneUi.fade(PaneUi.accent(), hv));
		PaneImages.Tex picture = hit == null ? null : PaneWebIcons.get(hit.icon());
		if (picture != null) {
			picture.draw(c, x + 7f, y + 6f, 28f, 28f);
		} else {
			PaneUi.rrect(c, x + 7f, y + 6f, 28f, 28f, 7f, PaneUi.fade(PaneUi.accent(), 0.5f));
			centered(c, title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(), x + 21f, y + 20f, PaneUi.TEXT, 1.1f);
		}
		float room = w - 44f - 84f;
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, title, room, 0.9f, true), x + 43f, y + 13f, PaneUi.TEXT, 0.9f,
			true);
		String under = update != null ? "New: " + update.latest().file() : hit.description();
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, under, room, 0.72f, false), x + 43f, y + 24.5f,
			PaneUi.TEXT_DIM, 0.72f, false);
		String meta = update != null ? "Now: " + update.old().getFileName()
			: (hit.curse() ? "CurseForge" : "Modrinth") + "  -  " + amount(hit.downloads()) + " downloads";
		float metaX = x + 43f;
		if (update != null) {
			metaX += platform(c, update, id, metaX, y + 29f) + 5f;
		}
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, meta, room - (metaX - x - 43f), 0.62f, false), metaX,
			y + 34f, PaneUi.TEXT_FAINT, 0.62f, false);
		boolean working = busy.contains(item);
		boolean installed = !working && installed(item);
		boolean ready = done.contains(item) || installed;
		String label = installed ? "Installed" : ready ? "Done" : working ? "..." : update != null ? "Update" : "Install";
		if (installed) {
			installedPill(c, textRenderer, x + w - 76f, y + 10f, 68f);
		} else {
			button(c, "take." + id, ready ? "check" : working ? null : "download", label, x + w - 76f, y + 10f, 68f, 20f,
				!ready, working || ready ? null : () -> take(item));
		}
		if (working) {
			float at = (System.currentTimeMillis() % 1100L) / 1100f;
			float from = Math.max(0f, at * 1.4f - 0.4f);
			float to = Math.min(1f, at * 1.4f);
			PaneUi.rrect(c, x + 10f + (w - 20f) * from, y + h - 2.5f, (w - 20f) * (to - from), 2f, 1f, PaneUi.accent());
		}
		PaneUi.popHover(c);
	}

	/** Worlds have no view buttons, so they stay a list. */
	private int view() {
		return kind == PaneStore.Kind.WORLD ? 0 : Math.max(0, Math.min(2, PaneConfig.get().browserView));
	}

	private void tile(DrawContext c, PaneStore.Hit hit, float x, float y, float w, float h, boolean big) {
		String id = "hit." + hit.curse() + hit.id();
		float hv = area("card." + id, x, y, w, h,
			() -> client.setScreen(new PaneProjectScreen(this, kind, hit, hit)));
		PaneUi.pushHover(c, "browser." + id, over(x, y, w, h), x, y, w, h);
		PaneUi.rrect(c, x, y, w, h, 9f, PaneUi.fade(0x40FFFFFF, 0.32f + 0.38f * hv));
		PaneUi.rrectBorder(c, x, y, w, h, 9f, 1f, PaneUi.fade(PaneUi.accent(), hv));
		boolean icons = PaneConfig.get().browserIcons;
		PaneImages.Tex icon = PaneWebIcons.get(hit.icon());
		String letter = hit.title().isEmpty() ? "?" : hit.title().substring(0, 1).toUpperCase();
		float top = y + 7f;
		if (big) {
			float ih = (w - 8f) * 9f / 16f;
			PaneImages.Tex banner = banner(hit);
			if (banner != null) {
				banner.draw(c, x + 4f, y + 4f, w - 8f, ih);
			} else {
				// no gallery: the icon stands in for it
				PaneImages.Tex back = PaneWebIcons.backdrop(hit.icon());
				if (back != null) {
					back.draw(c, x + 4f, y + 4f, w - 8f, ih);
				} else {
					PaneUi.rrect(c, x + 4f, y + 4f, w - 8f, ih, 6f, 0x30FFFFFF);
				}
				if (icon != null) {
					icon.draw(c, x + w / 2f - 20f, y + 4f + ih / 2f - 20f, 40f, 40f);
				} else {
					centered(c, letter, x + w / 2f, y + 4f + ih / 2f, PaneUi.TEXT, 2f);
				}
			}
			top = y + ih + 9f;
		}
		float tx = x + 7f;
		float size = big ? 18f : 28f;
		if (icons) {
			if (icon != null) {
				icon.draw(c, tx, top, size, size);
			} else {
				PaneUi.rrect(c, tx, top, size, size, 5f, PaneUi.fade(PaneUi.accent(), 0.5f));
				centered(c, letter, tx + size / 2f, top + size / 2f, PaneUi.TEXT, 0.9f);
			}
			tx += size + 5f;
		}
		float room = x + w - 6f - tx;
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, hit.title(), room, 0.85f, true), tx, top + 5f,
			PaneUi.TEXT, 0.85f, true);
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, big ? (hit.curse() ? "CurseForge" : "Modrinth")
			: hit.description(), room, 0.65f, false), tx, top + 15f, PaneUi.TEXT_DIM, 0.65f, false);
		float by = y + h - 22f;
		PaneKit.mid(c, textRenderer, amount(hit.downloads()) + " downloads", x + 8f, by + 9f, PaneUi.TEXT_FAINT, 0.62f,
			false);
		boolean working = busy.contains(hit);
		if (!working && installed(hit)) {
			installedPill(c, textRenderer, x + w - 70f, by, 64f);
		} else {
			boolean ready = done.contains(hit);
			button(c, "take." + id, ready ? "check" : working ? null : "download",
				ready ? "Done" : working ? "..." : "Install", x + w - 70f, by, 64f, 18f, !ready,
				working || ready ? null : () -> take(hit));
		}
		PaneUi.popHover(c);
	}

	/** The gallery picture, or else the first picture of the description. */
	private static PaneImages.Tex banner(PaneStore.Hit hit) {
		String url = hit.banner() == null || hit.banner().isEmpty() ? PaneStore.descriptionPicture(hit) : hit.banner();
		return PaneWebIcons.banner(url);
	}

	/** Which site the update comes from; a click takes the other one when both have it. */
	private float platform(DrawContext c, PaneStore.Update update, String id, float x, float y) {
		String site = update.curse() ? "CurseForge" : "Modrinth";
		boolean choice = update.other() != null && !busy.contains(update) && !done.contains(update);
		String label = choice ? site + "  <>" : site;
		float w = textRenderer.getWidth(label) * 0.62f + 10f;
		float hv = choice ? area("site." + id, x, y, w, 10f, () -> swapSite(update)) : 0f;
		PaneUi.rrect(c, x, y, w, 10f, 5f, PaneUi.fade(update.curse() ? 0xFFF16436 : 0xFF1BD96A, 0.28f + 0.25f * hv));
		PaneKit.mid(c, textRenderer, label, x + 5f, y + 5f, PaneUi.TEXT, 0.62f, false);
		return w;
	}

	private void swapSite(PaneStore.Update update) {
		int at = updates.indexOf(update);
		if (at < 0) {
			return;
		}
		PaneStore.Update next = update.swapped();
		var wanted = PaneConfig.get().updateFromCurse;
		// remembered by the Modrinth id
		String modrinth = update.curse() ? next.project() : update.project();
		if (next.curse()) {
			wanted.add(modrinth);
		} else {
			wanted.remove(modrinth);
		}
		PaneConfig.save();
		List<PaneStore.Update> copy = new ArrayList<>(updates);
		copy.set(at, next);
		updates = copy;
	}

	/** A dimmed button that cannot be pressed: there is nothing left to do. */
	static void installedPill(DrawContext c, net.minecraft.client.font.TextRenderer tr, float x, float y, float w) {
		PaneKit.button(c, tr, "check", "Installed", x, y, w, 20f, 0f, false, false);
	}

	private static String amount(long n) {
		return n >= 1_000_000L ? n / 100_000L / 10.0 + "M" : n >= 1000L ? n / 1000L + "k" : Long.toString(n);
	}

	private void footer(DrawContext c, float x, float y, float w) {
		if (!updating && view() > 0) {
			boolean icons = PaneConfig.get().browserIcons;
			button(c, "icons", icons ? "check" : null, "Show icons", x + 10f, y + 3f, 78f, 20f, icons, () -> {
				PaneConfig.get().browserIcons = !icons;
				PaneConfig.save();
			});
		} else if (kind != PaneStore.Kind.MOD) {
			PaneKit.mid(c, textRenderer, "Drop " + (kind == PaneStore.Kind.WORLD ? "" : kind.ext + " ") + "files on the window",
				x + 12f, y + 13f, PaneUi.TEXT_FAINT, 0.68f, false);
		}
		int pages = (total + PER_PAGE - 1) / PER_PAGE;
		if (updating || needsKey() || pages < 2) {
			return;
		}
		List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < pages; i++) {
			if (i == 0 || i == pages - 1 || Math.abs(i - page) <= 1) {
				numbers.add(i);
			}
		}
		float size = 0f;
		int before = -1;
		for (int n : numbers) {
			size += (n - before > 1 ? 10f : 0f) + cell(n) + 3f;
			before = n;
		}
		float at = x + w - 10f - size - 46f;
		button(c, "prev", "left", "", at, y + 4f, 20f, 18f, false, page > 0 ? () -> search(page - 1) : null);
		at += 23f;
		before = -1;
		for (int n : numbers) {
			if (n - before > 1) {
				centered(c, "...", at + 4f, y + 13f, PaneUi.TEXT_FAINT, 0.75f);
				at += 10f;
			}
			button(c, "page." + n, null, Integer.toString(n + 1), at, y + 4f, cell(n), 18f, n == page,
				() -> search(n));
			at += cell(n) + 3f;
			before = n;
		}
		button(c, "next", "right", "", at, y + 4f, 20f, 18f, false, (hideInstalled ? last : page) < pages - 1 ? () -> search((hideInstalled ? last : page) + 1) : null);
	}

	private float cell(int page) {
		return Math.max(18f, PaneUi.width(textRenderer, Integer.toString(page + 1), 0.8f, true) + 10f);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		float cx = (float) click.x() / k;
		float cy = (float) click.y() / k;
		if (click.button() != 0) {
			return super.mouseClicked(click, doubled);
		}
		PaneSearch.blur();
		if (PaneToast.click(cx, cy) || PaneDrop.click(cx, cy)) {
			PaneSound.click(1.0f);
			return true;
		}
		if (scroll.max > 0f && cy >= scroll.trackY && cy < scroll.trackY + scroll.trackH
				&& cx > (width / k + Math.min(500f, width / k - 20f)) / 2f - 18f
				&& cx < (width / k + Math.min(500f, width / k - 20f)) / 2f - 8f) {
			grab = scroll.grab(cy);
			return true;
		}
		for (int i = areas.size() - 1; i >= 0; i--) {
			Area a = areas.get(i);
			if (PaneKit.in(cx, cy, a.x(), a.y(), a.w(), a.h())) {
				grab = -2f;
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
		if (PaneDrop.open()) {
			PaneDrop.wheel(vertical);
		} else {
			scroll.wheel(vertical);
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (PaneDrop.open()) {
			if (input.isEscape()) {
				PaneDrop.close();
			}
			return true;
		}
		if (search.active() && (input.key() == 257 || input.key() == 335)) {
			updating = false;
			search(0);
		}
		return search.keyPressed(input) || super.keyPressed(input);
	}

	@Override
	public boolean charTyped(CharInput input) {
		return search.charTyped(input) || super.charTyped(input);
	}

	@Override
	public void onFilesDropped(List<Path> paths) {
		if (kind == PaneStore.Kind.MOD) {
			PaneToast.info("Drop mods on Mods > Installed");
		} else {
			PaneDrop.start(paths, kind, folder);
		}
	}

	@Override
	public void close() {
		PaneSearch.blur();
		PaneDrop.close();
		// the world list only reads the saves folder when it is made
		if (added && kind == PaneStore.Kind.WORLD && parent instanceof SelectWorldScreen) {
			client.setScreen(new SelectWorldScreen(new PaneTitleScreen()));
		} else {
			PackScreen packs = parent instanceof PanePackScreen own ? own.vanilla
				: parent instanceof PackScreen plain ? plain : null;
			if (packs != null && !swapped.isEmpty()) {
				PanePackSwap.refresh(packs, swapped);
			}
			client.setScreen(parent);
		}
	}
}
