package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipFile;

/**
 * What happens after files are dropped on the window: every file is checked and shown with its result.
 * (The game's window library only reports the drop itself, not a file that hovers over the window.)
 */
final class PaneDrop {
	private enum State {
		CHECKING, ADDED, ASK, REJECTED
	}

	private static final class Item {
		Path file;
		String name;
		String message = "Checking...";
		State state = State.CHECKING;
		float buttonY = -100f;
		/** The picture inside the file; read in the background, uploaded on the render thread. */
		volatile java.awt.image.BufferedImage art;
		PaneImages.Tex tex;
	}

	private static final int SHOWN = 5;
	private static final float W = 280f;
	private static final List<Item> ITEMS = new ArrayList<>();
	private static PaneStore.Kind kind;
	private static Path folder;
	private static boolean open;
	private static int first;
	private static long openedAt;
	private static float x;
	private static float y;
	private static float h;

	private PaneDrop() {
	}

	static boolean open() {
		return open;
	}

	static void start(List<Path> paths, PaneStore.Kind type, Path into) {
		if (paths.isEmpty() || type == PaneStore.Kind.WORLD) {
			if (type == PaneStore.Kind.WORLD) {
				PaneToast.error("Dropping worlds is not supported", "Use the folder button and unpack the world there.");
			}
			return;
		}
		release();
		kind = type;
		folder = into;
		first = 0;
		open = true;
		openedAt = System.currentTimeMillis();
		List<Item> batch = new ArrayList<>();
		for (Path path : paths) {
			Item item = new Item();
			item.file = path;
			item.name = path.getFileName().toString();
			ITEMS.add(item);
			batch.add(item);
		}
		// one after another, so that two copies of one mod are noticed
		CompletableFuture.runAsync(() -> {
			int added = 0;
			for (Item item : batch) {
				item.art = PaneJars.icon(item.file, kind == PaneStore.Kind.MOD);
				check(item, false);
				added += item.state == State.ADDED ? 1 : 0;
			}
			int count = added;
			MinecraftClient.getInstance().execute(() -> done(count));
		});
	}

	private static void done(int added) {
		if (added == 0) {
			return;
		}
		String what = added == 1 ? "1 file added" : added + " files added";
		PaneToast.success(what, kind == PaneStore.Kind.MOD ? "Restart your game to load it."
			: "Switch it on in the " + kind.label + " screen.");
	}

	private static void result(Item item, State state, String message) {
		item.message = message;
		item.state = state;
	}

	/** Runs on a background thread. force adds a mod that has problems. */
	private static void check(Item item, boolean force) {
		try {
			String lower = item.name.toLowerCase();
			if (!Files.isRegularFile(item.file)) {
				result(item, State.REJECTED, "This is a folder, not a file");
				return;
			}
			if (!lower.endsWith(kind.ext)) {
				result(item, State.REJECTED, "Not a " + kind.ext + " file");
				return;
			}
			String note = "";
			if (kind == PaneStore.Kind.MOD) {
				PaneJars.Report report = PaneJars.check(item.file);
				if (report.id() == null) {
					result(item, State.REJECTED, String.join(", ", report.problems()));
					return;
				}
				if (report.duplicate()) {
					result(item, State.REJECTED, report.name() + " is already installed");
					return;
				}
				if (!report.problems().isEmpty()) {
					if (!force) {
						result(item, State.ASK, String.join(", ", report.problems()));
						return;
					}
					note = " (may crash the game)";
				}
			} else {
				try (ZipFile zip = new ZipFile(item.file.toFile())) {
					boolean fits = kind == PaneStore.Kind.SHADER
						? zip.stream().anyMatch(e -> e.getName().startsWith("shaders/") || e.getName().contains("/shaders/"))
						: zip.getEntry("pack.mcmeta") != null;
					if (!fits) {
						result(item, State.REJECTED, kind == PaneStore.Kind.SHADER ? "No shaders folder inside"
							: "No pack.mcmeta inside");
						return;
					}
				}
			}
			Files.createDirectories(folder);
			Files.copy(item.file, folder.resolve(item.name));
			result(item, State.ADDED, "Added" + note);
		} catch (FileAlreadyExistsException e) {
			result(item, State.REJECTED, "A file with this name is already there");
		} catch (Exception e) {
			result(item, State.REJECTED, "Could not add: " + e);
		}
	}

	static void draw(DrawContext c, TextRenderer tr, float vw, float vh, float mx, float my) {
		if (!open) {
			return;
		}
		float in = PaneAnim.enabled() ? PaneAnim.easeOut((System.currentTimeMillis() - openedAt) / 220f) : 1f;
		float alpha = PaneUi.alpha;
		PaneUi.alpha = in;
		PaneUi.rrect(c, 0f, 0f, vw, vh, 0f, 0xB0000000);
		int shown = Math.min(SHOWN, ITEMS.size());
		h = 44f + shown * 34f + 30f;
		x = (vw - W) / 2f;
		y = (vh - h) / 2f + (1f - in) * 16f;
		PaneUi.glass(c, x, y, W, h, 12f, 0xF8151821, PaneUi.fade(PaneUi.accent(), 0.8f));
		PaneUi.disc(c, x + 22f, y + 22f, 11f, PaneUi.fade(PaneUi.accent(), 0.4f));
		PaneUi.vector(c, "download", x + 22f, y + 22f, 13f, 0xFFFFFFFF);
		PaneKit.mid(c, tr, "Adding to " + kind.label, x + 40f, y + 17f, PaneUi.TEXT, 1f, true);
		long busy = ITEMS.stream().filter(i -> i.state == State.CHECKING).count();
		String summary = busy > 0 ? "Checking " + busy + "..."
			: ITEMS.stream().filter(i -> i.state == State.ADDED).count() + " of " + ITEMS.size() + " added";
		PaneKit.mid(c, tr, summary, x + 40f, y + 29f, PaneUi.TEXT_DIM, 0.72f, false);
		first = Math.max(0, Math.min(first, ITEMS.size() - shown));
		ITEMS.forEach(i -> i.buttonY = -100f);
		for (int n = 0; n < shown; n++) {
			Item item = ITEMS.get(first + n);
			float ry = y + 44f + n * 34f;
			PaneUi.rrect(c, x + 10f, ry, W - 20f, 30f, 8f, 0x20FFFFFF);
			int color = item.state == State.ADDED ? PaneUi.GREEN : item.state == State.ASK ? PaneUi.YELLOW
				: item.state == State.REJECTED ? PaneUi.RED : PaneUi.accent();
			if (item.tex == null && item.art != null) {
				item.tex = PaneImages.texture(item.art);
			}
			// the file's own picture, with the result as a small badge on its corner
			if (item.tex != null) {
				item.tex.draw(c, x + 14f, ry + 4f, 22f, 22f);
			} else {
				PaneUi.rrect(c, x + 14f, ry + 4f, 22f, 22f, 6f, PaneUi.fade(PaneUi.accent(), 0.35f));
				PaneUi.vector(c, kind == PaneStore.Kind.MOD ? "m_layers" : "grid", x + 25f, ry + 15f, 12f, 0xFFFFFFFF);
			}
			c.createNewRootLayer();
			PaneUi.disc(c, x + 35f, ry + 24f, 5f, color);
			if (item.state == State.CHECKING) {
				double a = System.currentTimeMillis() / 130.0;
				PaneUi.disc(c, x + 35f + (float) Math.cos(a) * 2.5f, ry + 24f + (float) Math.sin(a) * 2.5f, 1.3f,
					0xFFFFFFFF);
			} else {
				PaneUi.vector(c, item.state == State.ADDED ? "check" : item.state == State.ASK ? "warn" : "cross",
					x + 35f, ry + 24f, 7f, 0xFFFFFFFF);
			}
			float room = W - 58f - (item.state == State.ASK ? 70f : 0f);
			PaneKit.mid(c, tr, PaneKit.fit(tr, item.name, room, 0.82f, false), x + 44f, ry + 10f, PaneUi.TEXT, 0.82f, false);
			PaneKit.mid(c, tr, PaneKit.fit(tr, item.message, room, 0.7f, false), x + 44f, ry + 21f, color, 0.7f, false);
			if (item.state == State.ASK) {
				item.buttonY = ry + 7f;
				PaneKit.live(c, tr, "drop.add" + n, null, "Add anyway", x + W - 78f, ry + 7f, 62f, 16f, mx, my, false,
					true);
			}
		}
		if (ITEMS.size() > shown) {
			PaneKit.mid(c, tr, "Scroll for more", x + 12f, y + h - 15f, PaneUi.TEXT_FAINT, 0.7f, false);
		}
		PaneKit.live(c, tr, "drop.copy", "copy", "Copy report", x + W - 150f, y + h - 25f, 74f, 19f, mx, my, false, true);
		PaneKit.live(c, tr, "drop.done", null, "Done", x + W - 70f, y + h - 25f, 60f, 19f, mx, my, true, busy == 0);
		PaneUi.alpha = alpha;
	}

	/** While open it takes every click. */
	static boolean click(float mx, float my) {
		if (!open) {
			return false;
		}
		boolean busy = ITEMS.stream().anyMatch(i -> i.state == State.CHECKING);
		if (PaneKit.in(mx, my, x + W - 70f, y + h - 25f, 60f, 19f) && !busy) {
			close();
		} else if (PaneKit.in(mx, my, x + W - 150f, y + h - 25f, 74f, 19f)) {
			StringBuilder report = new StringBuilder("Minecraft " + PaneJars.gameVersion() + "\n");
			ITEMS.forEach(i -> report.append(i.name).append(": ").append(i.message).append('\n'));
			MinecraftClient.getInstance().keyboard.setClipboard(report.toString());
			PaneToast.info("Report copied");
		} else if (!busy) {
			for (Item item : ITEMS) {
				if (item.state == State.ASK && PaneKit.in(mx, my, x + W - 78f, item.buttonY, 62f, 16f)) {
					result(item, State.CHECKING, "Adding...");
					CompletableFuture.runAsync(() -> {
						check(item, true);
						int added = item.state == State.ADDED ? 1 : 0;
						MinecraftClient.getInstance().execute(() -> done(added));
					});
					break;
				}
			}
		}
		return true;
	}

	static void wheel(double amount) {
		first -= (int) Math.signum(amount);
	}

	static void close() {
		open = false;
		release();
	}

	private static void release() {
		for (Item item : ITEMS) {
			if (item.tex != null) {
				item.tex.close();
				item.tex = null;
			}
		}
		ITEMS.clear();
	}
}
