package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Find and add mods, resource packs, data packs or worlds, and update what you have. */
public final class PaneBrowserScreen extends Screen {
	private static final int ROW = 28;
	private final Screen parent;
	private final PaneStore.Kind kind;
	private final Path folder;
	private List<PaneStore.Hit> hits = new ArrayList<>();
	private List<PaneStore.Update> updates = new ArrayList<>();
	private final Set<Object> done = new HashSet<>();
	private TextFieldWidget field;
	private String query = "";
	private String status = "";
	private boolean updating;
	private boolean busy;
	private boolean started;
	private boolean added;
	private int offset;
	private int page;
	/** 0 both sites, 1 Modrinth, 2 CurseForge; kept while the game runs. */
	private static int source;
	private static final String[] SOURCES = {"Both", "Modrinth", "CurseForge"};

	private PaneBrowserScreen(Screen parent, PaneStore.Kind kind, Path folder) {
		super(Text.literal("Get " + kind.label));
		this.parent = parent;
		this.kind = kind;
		this.folder = folder;
	}

	public static void open(Screen parent, PaneStore.Kind kind, Path folder) {
		MinecraftClient.getInstance().setScreen(new PaneBrowserScreen(parent, kind, folder));
	}

	private boolean needsKey() {
		return (kind == PaneStore.Kind.WORLD || source == 2) && PaneStore.curseKey().isEmpty();
	}

	private interface Job<T> {
		T run() throws Exception;
	}

	private <T> void background(String text, Job<T> job, java.util.function.Consumer<T> then) {
		busy = true;
		status = text;
		clearAndInit();
		CompletableFuture.runAsync(() -> {
			T result = null;
			String error = null;
			try {
				result = job.run();
			} catch (Exception e) {
				error = e.getMessage() == null ? "Something went wrong" : e.getMessage();
			}
			T value = result;
			String problem = error;
			MinecraftClient.getInstance().execute(() -> {
				busy = false;
				status = problem == null ? "" : problem;
				if (problem == null) {
					then.accept(value);
				}
				if (MinecraftClient.getInstance().currentScreen == this) {
					clearAndInit();
				}
			});
		});
	}

	private void search(int from) {
		background("Searching...", () -> PaneStore.search(kind, query, from, source), found -> {
			hits = found;
			offset = from;
			page = 0;
			if (found.isEmpty()) {
				status = "Nothing found";
			}
		});
	}

	private void checkUpdates(Runnable after) {
		background("Checking for updates...", () -> {
			try {
				return PaneStore.updates(kind, folder);
			} catch (Exception e) {
				// no check is no reason to keep the list empty
				return new ArrayList<PaneStore.Update>();
			}
		}, found -> {
			updates = found;
			if (after != null) {
				after.run();
			}
		});
	}

	private int perPage() {
		return Math.max(1, (height - 96) / ROW);
	}

	private void button(String label, int x, int y, int w, boolean on, Runnable action) {
		ButtonWidget b = ButtonWidget.builder(Text.literal(label), w2 -> action.run()).dimensions(x, y, w, 20).build();
		b.active = on;
		addDrawableChild(b);
	}

	@Override
	protected void init() {
		int w = Math.min(420, width - 20);
		int x = (width - w) / 2;
		button("Back", x, height - 26, 60, true, this::close);
		if (needsKey()) {
			field = new TextFieldWidget(textRenderer, x, 60, w - 70, 20, Text.literal("API key"));
			field.setMaxLength(200);
			field.setPlaceholder(Text.literal("CurseForge API key"));
			addDrawableChild(field);
			button("Save", x + w - 66, 60, 66, true, () -> {
				PaneStore.curseKey(field.getText());
				if (PaneStore.curseKey().isEmpty()) {
					clearAndInit();
				} else {
					search(0);
				}
			});
			if (kind != PaneStore.Kind.WORLD) {
				button("Use Modrinth", x + w - 110, height - 26, 110, true, () -> {
					source = 1;
					search(0);
				});
			}
			return;
		}
		int tabs = kind == PaneStore.Kind.WORLD ? 0 : 90;
		field = new TextFieldWidget(textRenderer, x, 26, w - 66 - tabs, 20, Text.literal("Search"));
		field.setMaxLength(60);
		field.setText(query);
		field.setPlaceholder(Text.literal("Search"));
		field.setChangedListener(text -> query = text);
		addDrawableChild(field);
		button("Search", x + w - 62 - tabs, 26, 62, !busy, () -> {
			updating = false;
			search(0);
		});
		if (tabs > 0) {
			String label = updating ? "Browse" : updates.isEmpty() ? "Updates" : "Updates (" + updates.size() + ")";
			button(label, x + w - 86, 26, 86, !busy, () -> {
				updating = !updating;
				page = 0;
				clearAndInit();
			});
		}
		if (kind != PaneStore.Kind.WORLD) {
			button(SOURCES[source], x + 66, height - 26, 80, !busy && !updating, () -> {
				source = (source + 1) % 3;
				hits = new ArrayList<>();
				if (needsKey()) {
					clearAndInit();
				} else {
					search(0);
				}
			});
		}
		int size = updating ? updates.size() : hits.size();
		page = Math.max(0, Math.min(page, (size - 1) / perPage()));
		for (int i = page * perPage(), y = 54; i < Math.min(size, (page + 1) * perPage()); i++, y += ROW) {
			Object item = updating ? updates.get(i) : hits.get(i);
			String label = done.contains(item) ? "Done" : updating ? "Update" : "Install";
			button(label, x + w - 64, y + 2, 64, !busy && !done.contains(item), () -> take(item));
		}
		button("<", x + w - 108, height - 26, 20, !busy && (page > 0 || !updating && offset > 0), () -> {
			if (page > 0) {
				page--;
				clearAndInit();
			} else {
				search(Math.max(0, offset - 20));
			}
		});
		button(">", x + w - 84, height - 26, 20,
			!busy && ((page + 1) * perPage() < size || !updating && hits.size() >= 15), () -> {
				if ((page + 1) * perPage() < size) {
					page++;
					clearAndInit();
				} else {
					search(offset + 20);
				}
			});
		button("Folder", x + w - 60, height - 26, 60, true,
			() -> net.minecraft.util.Util.getOperatingSystem().open(folder.toFile()));
		if (!started) {
			started = true;
			// first look for updates, then show the popular ones
			if (kind == PaneStore.Kind.WORLD) {
				search(0);
			} else {
				checkUpdates(() -> MinecraftClient.getInstance().execute(() -> search(0)));
			}
		}
	}

	private void take(Object item) {
		if (item instanceof PaneStore.Hit hit) {
			background("Downloading " + hit.title() + "...", () -> PaneStore.install(kind, hit, folder), message -> {
				status = message;
				added = true;
				done.add(hit);
			});
		} else if (item instanceof PaneStore.Update update) {
			background("Downloading " + update.latest().file() + "...", () -> PaneStore.update(kind, update), message -> {
				status = message;
				done.add(update);
			});
		}
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == 257 && !busy && !needsKey() && field != null && field.isFocused()) {
			updating = false;
			search(0);
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		super.render(c, mouseX, mouseY, delta);
		int w = Math.min(420, width - 20);
		int x = (width - w) / 2;
		c.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFFFFFFFF);
		if (needsKey()) {
			c.drawCenteredTextWithShadow(textRenderer, "CurseForge needs an API key.",
				width / 2, 32, 0xFFFFFFFF);
			c.drawCenteredTextWithShadow(textRenderer, "Get one at console.curseforge.com", width / 2, 44, 0xFFA0A8B8);
			return;
		}
		int size = updating ? updates.size() : hits.size();
		for (int i = page * perPage(), y = 54; i < Math.min(size, (page + 1) * perPage()); i++, y += ROW) {
			String head = updating ? updates.get(i).old().getFileName().toString() : hits.get(i).title();
			String under = updating ? "New: " + updates.get(i).latest().file()
				: (hits.get(i).curse() ? "CurseForge  -  " : "Modrinth  -  ") + hits.get(i).description();
			c.fill(x, y, x + w, y + ROW - 3, 0x50000000);
			c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(head, w - 78), x + 6, y + 4, 0xFFFFFFFF);
			c.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(under, w - 78), x + 6, y + 15, 0xFFA0A8B8);
		}
		if (updating && updates.isEmpty() && !busy) {
			c.drawCenteredTextWithShadow(textRenderer, "Everything that could be checked is up to date", width / 2, 70, 0xFFA0A8B8);
		}
		c.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(status, w), width / 2, height - 38, 0xFFFFD166);
	}

	@Override
	public void close() {
		// the world list only reads the saves folder when it is made
		if (added && kind == PaneStore.Kind.WORLD && parent instanceof SelectWorldScreen) {
			client.setScreen(new SelectWorldScreen(new PaneTitleScreen()));
		} else {
			client.setScreen(parent);
		}
	}
}
