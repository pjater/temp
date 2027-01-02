package dev.pane;

import dev.pane.mixin.PackOrganizerAccessor;
import dev.pane.mixin.PackScreenAccessor;
import dev.pane.mixin.PackScreenOrganizerAccessor;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.resource.InputSupplier;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.text.Text;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pane's own screen for resource packs and data packs. The vanilla screen is kept behind it and never shown:
 * it holds the two lists, and closing it applies them exactly like vanilla would.
 */
public final class PanePackScreen extends Screen {
	private record Area(float x, float y, float w, float h, Runnable action) {
	}

	private static final class Pos {
		float x;
		float y;
		boolean on;
	}

	/** A row that can be picked up with the mouse. */
	private record Row(ResourcePackProfile pack, boolean on, float x, float y, float w) {
	}

	/** About the size of the vanilla list: a 34 pixel picture in a 40 pixel card. */
	private static final float ROW = 40f;
	private static final float STEP = ROW + 4f;

	private final List<Row> rows = new ArrayList<>();
	private final Map<String, Pos> places = new HashMap<>();
	/** Pack pictures by id; a null value means the pack has none. */
	private final Map<String, PaneImages.Tex> icons = new HashMap<>();
	private int loadedNow;
	private Row pressed;
	private boolean dragging;
	private float pressX;
	private float pressY;
	/** Which column the dragged pack is over, and the place it would get there. */
	private Boolean over;
	private int gap;
	private float columnTop;
	private float columnView;
	private float columnWidth;
	private float leftX;
	private float rightX;

	final PackScreen vanilla;
	private final Path folder;
	private final PaneStore.Kind kind;
	private final List<Area> areas = new ArrayList<>();
	private final PaneScroll left = new PaneScroll();
	private final PaneScroll right = new PaneScroll();
	private float k = 1f;
	private float mx;
	private float my;
	private float middle;
	private long lastFrame;
	/** How far the intro is, in milliseconds of frames that were really shown. */
	private float intro;
	private long lookedAt;
	private long changed;
	/** An incompatible pack needs a second click. */
	private String asked;

	public PanePackScreen(PackScreen vanilla) {
		super(Text.literal("Packs"));
		this.vanilla = vanilla;
		this.folder = ((PackScreenAccessor) vanilla).pane$folder();
		this.kind = folder.equals(net.minecraft.client.MinecraftClient.getInstance().getResourcePackDir())
			? PaneStore.Kind.RESOURCEPACK : PaneStore.Kind.DATAPACK;
	}

	private PackOrganizerAccessor organizer() {
		return (PackOrganizerAccessor) ((PackScreenOrganizerAccessor) vanilla).pane$organizer();
	}

	@Override
	protected void init() {
		rescan();
	}

	/** Which pack files exist; asked once per scan instead of for every row in every frame. */
	private final java.util.Map<Path, Boolean> onDisk = new java.util.HashMap<>();

	private void rescan() {
		onDisk.clear();
		changed = folder.toFile().lastModified();
		pressed = null;
		dragging = false;
		releaseIcons();
		PanePackSwap.refresh(vanilla, Map.of());
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		super.render(c, mouseX, mouseY, delta);
		long now = System.nanoTime();
		float dt = lastFrame == 0L ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		// a slow first frame (reading the pack pictures) must not swallow the intro
		intro = lastFrame == 0L || now - lastFrame > 500_000_000L ? 0f : intro + Math.min(30f, dt * 1000f);
		lastFrame = now;
		if (System.currentTimeMillis() - lookedAt > 1000L) {
			lookedAt = System.currentTimeMillis();
			if (folder.toFile().lastModified() != changed) {
				rescan();
			}
		}
		k = Math.max(0.4f, Math.min(1f, Math.min(width / 520f, height / 280f)));
		float vw = width / k;
		float vh = height / k;
		mx = mouseX / k;
		my = mouseY / k;
		PaneUi.px = (float) client.getWindow().getScaleFactor() * k;
		float open = appear(0f, 300f);
		PaneUi.alpha = open;
		areas.clear();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);
		// the panel rises into place
		c.getMatrices().translate(0f, 22f * (1f - open));

		float w = Math.min(500f, vw - 20f);
		float h = vh - 20f;
		float x = (vw - w) / 2f;
		float y = 10f;
		middle = x + w / 2f;
		PaneUi.glass(c, x, y, w, h, 12f, 0xD914161C, PaneUi.BORDER);
		PaneKit.mid(c, textRenderer, kind == PaneStore.Kind.DATAPACK ? "Data packs" : "Resource packs",
			x + 12f, y + 16f, PaneUi.TEXT, 1.1f, true);
		button(c, "more", "download", "Get more", x + w - 162f, y + 6f, 82f, 20f, true,
			() -> PaneBrowserScreen.open(this, kind, folder));
		button(c, "folder", "folder", "Folder", x + w - 76f, y + 6f, 68f, 20f, false,
			() -> net.minecraft.util.Util.getOperatingSystem().open(folder.toFile()));
		if (trashed != null && System.currentTimeMillis() >= trashedUntil) {
			purge();
		}
		if (trashed != null) {
			button(c, "undo", "undo", "Undo", x + w - 236f, y + 6f, 68f, 20f, true, this::restore);
		}

		float column = (w - 30f) / 2f;
		leftX = x + 10f;
		rightX = x + 20f + column;
		columnTop = y + 48f;
		columnView = h - 82f;
		columnWidth = column - 6f;
		loadedNow = 0;
		rows.clear();
		drag(dt);
		List<ResourcePackProfile> floating = new ArrayList<>();
		column(c, "Available", false, leftX, column, dt, floating);
		column(c, "Active (top wins)", true, rightX, column, dt, floating);

		PaneKit.mid(c, textRenderer, "Drag to move, or drop files on the window", x + 12f, y + h - 16f,
			PaneUi.TEXT_FAINT, 0.68f, false);
		button(c, "done", "check", "Done", x + w - 86f, y + h - 28f, 76f, 20f, true, this::close);

		for (ResourcePackProfile pack : floating) {
			Pos p = places.get(pack.getId());
			c.createNewRootLayer();
			row(c, pack, p.on, p.x, columnTop + p.y - (p.on ? right : left).pos, columnWidth, false);
		}
		if (dragging) {
			c.createNewRootLayer();
			row(c, pressed.pack(), pressed.on(), mx - (pressX - pressed.x()), my - (pressY - pressed.y()), columnWidth,
				false);
		}

		PaneDrop.draw(c, textRenderer, vw, vh, mx, my);
		PaneToast.draw(c, textRenderer, vw, vh, mx, my);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	/** 0..1 for a part that starts after the delay. */
	private float appear(float delay, float time) {
		return PaneAnim.enabled() ? PaneAnim.easeOut((intro - delay) / time) : 1f;
	}

	private List<ResourcePackProfile> list(boolean on) {
		return on ? organizer().pane$enabled() : organizer().pane$disabled();
	}

	/** Works out where the dragged pack would land, and scrolls when it is held near an edge. */
	private void drag(float dt) {
		over = null;
		if (!dragging) {
			return;
		}
		if (mx >= leftX && mx < leftX + columnWidth + 6f) {
			over = false;
		} else if (mx >= rightX && mx < rightX + columnWidth + 6f) {
			over = true;
		}
		if (over == null || over == false && pressed.pack().isRequired()) {
			over = null;
			return;
		}
		PaneScroll scroll = over ? right : left;
		if (my < columnTop + 14f) {
			scroll.wheel(dt * 8f);
		} else if (my > columnTop + columnView - 14f) {
			scroll.wheel(-dt * 8f);
		}
		List<ResourcePackProfile> rest = new ArrayList<>(list(over));
		rest.remove(pressed.pack());
		// nothing goes above or below the packs that are pinned there
		int low = 0;
		while (low < rest.size() && rest.get(low).isPinned()) {
			low++;
		}
		int high = rest.size();
		while (high > low && rest.get(high - 1).isPinned()) {
			high--;
		}
		float at = my - (pressY - pressed.y()) - columnTop + scroll.pos;
		gap = Math.max(low, Math.min(high, Math.round(at / STEP)));
	}

	private void column(DrawContext c, String title, boolean on, float x, float w, float dt,
			List<ResourcePackProfile> floating) {
		List<ResourcePackProfile> packs = list(on);
		PaneScroll scroll = on ? right : left;
		PaneKit.mid(c, textRenderer, title, x + 2f, columnTop - 10f, PaneUi.TEXT_DIM, 0.75f, true);
		boolean target = over != null && over == on;
		int count = packs.size() - (dragging && packs.contains(pressed.pack()) ? 1 : 0) + (target ? 1 : 0);
		scroll.update(count * STEP, columnView, dt);
		c.enableScissor((int) x, (int) columnTop, (int) (x + w), (int) (columnTop + columnView));
		if (target) {
			float at = columnTop + gap * STEP - scroll.pos;
			PaneUi.rrect(c, x, at, columnWidth, ROW, 8f, PaneUi.fade(PaneUi.accent(), 0.16f));
			PaneUi.rrectBorder(c, x, at, columnWidth, ROW, 8f, 1f, PaneUi.accent());
		}
		float ease = PaneAnim.enabled() ? 1f - (float) Math.exp(-dt * 16f) : 1f;
		int index = 0;
		// a copy: a click on a button changes the list
		for (ResourcePackProfile pack : List.copyOf(packs)) {
			if (dragging && pack == pressed.pack()) {
				continue;
			}
			if (target && index == gap) {
				index++;
			}
			float wanted = index++ * STEP;
			Pos p = places.get(pack.getId());
			if (p == null) {
				p = new Pos();
				p.x = x;
				p.y = wanted;
				p.on = on;
				places.put(pack.getId(), p);
			} else if (p.on != on) {
				// same spot on the screen, now counted in the other column
				p.y += scroll.pos - (p.on ? right : left).pos;
				p.on = on;
			}
			p.x += (x - p.x) * ease;
			p.y += (wanted - p.y) * ease;
			boolean settled = Math.abs(x - p.x) < 1f && Math.abs(wanted - p.y) < 1f;
			if (Math.abs(x - p.x) >= 1f) {
				floating.add(pack);
				continue;
			}
			float at = columnTop + p.y - scroll.pos;
			if (at + ROW > columnTop && at < columnTop + columnView) {
				// rows that are not fully visible get no buttons, so nothing hidden can be clicked
				boolean live = !dragging && settled && at >= columnTop - 1f
					&& at + ROW <= columnTop + columnView + 1f;
				// the packs slide in one after the other, each column from its own side
				float in = appear(90f + 45f * Math.min(index - 1, 9), 300f);
				float alpha = PaneUi.alpha;
				PaneUi.alpha = alpha * in;
				if (PaneUi.alpha > 0.04f) {
					row(c, pack, on, p.x + (on ? 36f : -36f) * (1f - in), at, columnWidth, live);
				}
				PaneUi.alpha = alpha;
				if (!dragging && !pack.isPinned()) {
					rows.add(new Row(pack, on, p.x, at, columnWidth));
				}
			}
		}
		c.disableScissor();
		scroll.bar(c, x + w - 3f, columnTop, columnView, false);
	}

	private void row(DrawContext c, ResourcePackProfile pack, boolean on, float x, float y, float w, boolean live) {
		String id = pack.getId();
		boolean hot = live && !PaneDrop.open() && PaneKit.in(mx, my, x, y, w, ROW);
		float hv = PaneAnim.approach(("pack." + id).intern(), hot ? 1f : 0f, 16f);
		boolean held = dragging && pressed.pack() == pack;
		PaneUi.rrect(c, x, y, w, ROW, 8f, held ? 0xF52A3040 : PaneUi.fade(0x40FFFFFF, 0.38f + 0.4f * hv));
		if (held || hv > 0.01f) {
			PaneUi.rrectBorder(c, x, y, w, ROW, 8f, 1f, PaneUi.fade(PaneUi.accent(), held ? 1f : hv));
		}
		if (!pack.isPinned()) {
			PaneUi.vector(c, "grip", x + 7f, y + 20f, 9f, PaneUi.fade(0xFFFFFFFF, 0.3f + 0.5f * hv));
		}
		PaneImages.Tex icon = icon(pack);
		if (icon != null) {
			icon.draw(c, x + 14f, y + 3f, 34f, 34f);
		} else {
			PaneUi.rrect(c, x + 14f, y + 3f, 34f, 34f, 6f, PaneUi.fade(PaneUi.accent(), 0.35f));
			PaneUi.vector(c, "grid", x + 31f, y + 20f, 16f, 0xFFFFFFFF);
		}
		boolean fits = pack.getCompatibility().isCompatible();
		float tx = x + 54f;
		Path file = !on && id.startsWith("file/") ? folder.resolve(id.substring(5)) : null;
		// only what really lies in the folder; packs that come with a mod or the game have no file there
		boolean removable = file != null && file.normalize().startsWith(folder.normalize())
			&& onDisk.computeIfAbsent(file, java.nio.file.Files::exists);
		float room = w - 54f - (on || removable ? 52f : 30f);
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, pack.getDisplayName().getString(), room, 0.85f, true),
			tx, y + 10f, PaneUi.TEXT, 0.85f, true);
		String under = !fits ? "Made for another version"
			: pack.getDescription().getString().replace('\n', ' ').trim();
		// two lines of description, like the vanilla list
		String first = under;
		String second = "";
		if (PaneUi.width(textRenderer, under, 0.65f, false) > room) {
			int cut = under.length();
			while (cut > 1 && PaneUi.width(textRenderer, under.substring(0, cut), 0.65f, false) > room) {
				cut--;
			}
			int space = under.lastIndexOf(' ', cut);
			cut = space > 0 ? space : cut;
			first = under.substring(0, cut);
			second = PaneKit.fit(textRenderer, under.substring(cut).trim(), room, 0.65f, false);
		}
		int faint = fits ? PaneUi.TEXT_FAINT : 0xFFE8A84C;
		PaneKit.mid(c, textRenderer, first, tx, y + 22f, faint, 0.65f, false);
		PaneKit.mid(c, textRenderer, second, tx, y + 31f, faint, 0.65f, false);
		List<ResourcePackProfile> packs = list(on);
		int i = packs.indexOf(pack);
		float bx = x + w - 23f;
		if (!on) {
			if (removable && id.equals(removing) && System.currentTimeMillis() < removingUntil) {
				confirmDelete(c, pack, file, bx - 22f, y + 10f, live);
				return;
			}
			boolean sure = id.equals(asked);
			button(c, "add." + id, sure ? "warn" : "plus", "", bx, y + 10f, 20f, 20f, sure || hot,
				live ? () -> enable(pack) : null);
			if (removable) {
				button(c, "del." + id, "bin", "", bx - 22f, y + 10f, 20f, 20f, false,
					live ? () -> delete(pack, file) : null);
			}
			return;
		}
		// up above down at the edge, so the name keeps its room
		button(c, "up." + id, "up", "", bx, y + 3f, 19f, 16f, false,
			live && movable(packs, i, i - 1) ? () -> Collections.swap(packs, i, i - 1) : null);
		button(c, "down." + id, "down", "", bx, y + 21f, 19f, 16f, false,
			live && movable(packs, i, i + 1) ? () -> Collections.swap(packs, i, i + 1) : null);
		if (!pack.isRequired()) {
			button(c, "off." + id, "minus", "", bx - 22f, y + 10f, 20f, 20f, false, live ? () -> {
				packs.remove(pack);
				organizer().pane$disabled().add(0, pack);
			} : null);
		}
	}

	/** The second click: one wide red button over both small ones, so it cannot be mistaken. */
	private void confirmDelete(DrawContext c, ResourcePackProfile pack, Path file, float x, float y, boolean live) {
		boolean hot = live && !PaneDrop.open() && PaneKit.in(mx, my, x, y, 42f, 20f);
		PaneUi.rrect(c, x, y, 42f, 20f, 6f, hot ? 0xFFE8655C : PaneUi.RED);
		String label = "Delete?";
		float tw = PaneUi.width(textRenderer, label, 0.75f, true);
		PaneKit.mid(c, textRenderer, label, x + (42f - tw) / 2f, y + 10f, 0xFFFFFFFF, 0.75f, true);
		if (live) {
			areas.add(new Area(x, y, 42f, 20f, () -> delete(pack, file)));
		}
	}

	/** Cuts the corners off a pack picture. */
	private static java.awt.image.BufferedImage rounded(java.awt.image.BufferedImage in) {
		int size = 128;
		java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(size, size,
			java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = out.createGraphics();
		// pixel art stays crisp when it is made larger
		if (in.getWidth() < size) {
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
				java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		} else {
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
				java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		}
		g.drawImage(in, 0, 0, size, size, null);
		g.dispose();
		int r = 26;
		for (int y = 0; y < r; y++) {
			for (int x = 0; x < r; x++) {
				float cover = PaneAnim.clamp01(r - (float) Math.hypot(r - x - 0.5f, r - y - 0.5f) + 0.5f);
				for (int xx : new int[] {x, size - 1 - x}) {
					for (int yy : new int[] {y, size - 1 - y}) {
						int p = out.getRGB(xx, yy);
						out.setRGB(xx, yy, (Math.round((p >>> 24) * cover) << 24) | (p & 0xFFFFFF));
					}
				}
			}
		}
		return out;
	}

	/** The pack's own pack.png. A few are read per frame, so a long list does not stall the game. */
	private PaneImages.Tex icon(ResourcePackProfile pack) {
		String id = pack.getId();
		if (icons.containsKey(id) || loadedNow >= 2) {
			return icons.get(id);
		}
		loadedNow++;
		PaneImages.Tex made = null;
		try (ResourcePack files = pack.createResourcePack()) {
			InputSupplier<InputStream> png = files.openRoot("pack.png");
			if (png != null) {
				try (InputStream in = png.get()) {
					java.awt.image.BufferedImage img = PaneJars.small(javax.imageio.ImageIO.read(in));
					if (img != null) {
						made = PaneImages.texture(rounded(img));
					}
				}
			}
		} catch (Exception ignored) {
			// no picture: the plain tile is drawn
		}
		icons.put(id, made);
		return made;
	}

	private void releaseIcons() {
		for (PaneImages.Tex tex : icons.values()) {
			if (tex != null) {
				tex.close();
			}
		}
		icons.clear();
	}

	@Override
	public void removed() {
		releaseIcons();
		purge();
		super.removed();
	}

	private static boolean movable(List<ResourcePackProfile> packs, int from, int to) {
		return to >= 0 && to < packs.size() && !packs.get(from).isPinned() && !packs.get(to).isPinned();
	}

	private String removing;
	private long removingUntil;

	/** Two clicks, then a few seconds to undo. */
	private void delete(ResourcePackProfile pack, Path file) {
		if (!pack.getId().equals(removing) || System.currentTimeMillis() >= removingUntil) {
			removing = pack.getId();
			removingUntil = System.currentTimeMillis() + 3000L;
			PaneToast.info("Click once more to delete " + pack.getDisplayName().getString());
			return;
		}
		removing = null;
		purge(); // only the last one can be undone
		// moved aside first; really deleted when the undo time is over
		try {
			Path bin = folder.resolveSibling(".pane-deleted").resolve(Long.toString(System.nanoTime()));
			java.nio.file.Files.createDirectories(bin);
			trashed = java.nio.file.Files.move(file, bin.resolve(file.getFileName()));
			original = file;
			trashedUntil = System.currentTimeMillis() + 8000L;
			organizer().pane$disabled().remove(pack);
			PaneToast.info("Deleted " + pack.getDisplayName().getString());
		} catch (java.io.IOException e) {
			PaneToast.error("Could not delete it", "Another program may be using the file.");
		}
		rescan();
	}

	private Path trashed;
	private Path original;
	private long trashedUntil;

	private void restore() {
		if (trashed == null) {
			return;
		}
		try {
			java.nio.file.Files.move(trashed, original);
			java.nio.file.Files.delete(trashed.getParent());
			trashed = null;
		} catch (java.io.IOException e) {
			// the file stays in .pane-deleted, so nothing is lost
			PaneToast.error("Could not put it back", "Look in the .pane-deleted folder.");
			trashed = null;
		}
		rescan();
	}

	/** Deletes what can no longer be undone. */
	private void purge() {
		if (trashed == null) {
			return;
		}
		try (java.util.stream.Stream<Path> walk = java.nio.file.Files.walk(trashed.getParent())) {
			for (Path part : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
				java.nio.file.Files.delete(part);
			}
		} catch (java.io.IOException ignored) {
			// it stays in .pane-deleted
		}
		trashed = null;
	}

	/** False the first time for a pack made for another version. */
	private boolean allowed(ResourcePackProfile pack) {
		if (!pack.getCompatibility().isCompatible() && !pack.getId().equals(asked)) {
			asked = pack.getId();
			PaneToast.info("Made for another version. Add it once more to use it anyway.");
			return false;
		}
		asked = null;
		return true;
	}

	private void enable(ResourcePackProfile pack) {
		if (!allowed(pack)) {
			return;
		}
		List<ResourcePackProfile> on = organizer().pane$enabled();
		// on top, but below packs that are pinned there
		int at = 0;
		while (at < on.size() && on.get(at).isPinned()) {
			at++;
		}
		organizer().pane$disabled().remove(pack);
		on.add(at, pack);
	}

	private void button(DrawContext c, String id, String icon, String label, float x, float y, float w, float h,
			boolean primary, Runnable action) {
		if (action != null) {
			areas.add(new Area(x, y, w, h, action));
		}
		boolean blocked = PaneDrop.open();
		PaneKit.live(c, textRenderer, "packs." + id, icon, label, x, y, w, h, blocked ? -1f : mx, blocked ? -1f : my,
			primary, action != null);
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		float cx = (float) click.x() / k;
		float cy = (float) click.y() / k;
		if (click.button() != 0) {
			return super.mouseClicked(click, doubled);
		}
		if (PaneToast.click(cx, cy) || PaneDrop.click(cx, cy)) {
			PaneSound.click(1.0f);
			return true;
		}
		for (Area a : areas) {
			if (PaneKit.in(cx, cy, a.x(), a.y(), a.w(), a.h())) {
				PaneSound.click(1.0f);
				a.action().run();
				return true;
			}
		}
		for (Row r : rows) {
			if (PaneKit.in(cx, cy, r.x(), r.y(), r.w(), ROW) && cy >= columnTop && cy < columnTop + columnView) {
				pressed = r;
				pressX = cx;
				pressY = cy;
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double deltaX, double deltaY) {
		if (pressed == null) {
			return super.mouseDragged(click, deltaX, deltaY);
		}
		// a few pixels of play, so a plain click never moves anything
		dragging |= Math.abs((float) click.x() / k - pressX) + Math.abs((float) click.y() / k - pressY) > 3f;
		return true;
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (dragging) {
			drop();
		}
		pressed = null;
		dragging = false;
		over = null;
		return super.mouseReleased(click);
	}

	private void drop() {
		ResourcePackProfile pack = pressed.pack();
		// where it was let go is where it glides from
		Pos p = places.get(pack.getId());
		p.x = mx - (pressX - pressed.x());
		p.on = over != null ? over : pressed.on();
		p.y = my - (pressY - pressed.y()) - columnTop + (p.on ? right : left).pos;
		if (over == null || over && !pressed.on() && !allowed(pack)) {
			p.on = pressed.on();
			return;
		}
		list(pressed.on()).remove(pack);
		List<ResourcePackProfile> to = list(over);
		to.add(Math.min(gap, to.size()), pack);
		PaneSound.click(1.0f);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		(x / k < middle ? left : right).wheel(vertical);
		return true;
	}

	@Override
	public void onFilesDropped(List<Path> paths) {
		PaneDrop.start(paths, kind, folder);
	}

	@Override
	public void close() {
		PaneDrop.close();
		vanilla.close();
	}
}
