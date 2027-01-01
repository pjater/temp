package dev.pane;

import dev.pane.mixin.PackOrganizerAccessor;
import dev.pane.mixin.PackScreenAccessor;
import dev.pane.mixin.PackScreenOrganizerAccessor;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.text.Text;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Pane's own screen for resource packs and data packs. The vanilla screen is kept behind it and never shown:
 * it holds the two lists, and closing it applies them exactly like vanilla would.
 */
public final class PanePackScreen extends Screen {
	private record Area(float x, float y, float w, float h, Runnable action) {
	}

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

	private void rescan() {
		changed = folder.toFile().lastModified();
		PanePackSwap.refresh(vanilla, Map.of());
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		super.render(c, mouseX, mouseY, delta);
		long now = System.nanoTime();
		float dt = lastFrame == 0L ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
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
		PaneUi.alpha = PaneAnim.openProgress(0f, 240f);
		areas.clear();
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(k, k);

		float w = Math.min(500f, vw - 20f);
		float h = vh - 20f;
		float x = (vw - w) / 2f;
		float y = 10f;
		middle = x + w / 2f;
		PaneUi.glass(c, x, y, w, h, 12f, 0xD914161C, PaneUi.BORDER);
		PaneKit.mid(c, textRenderer, kind == PaneStore.Kind.DATAPACK ? "Data packs" : "Resource packs",
			x + 12f, y + 16f, PaneUi.TEXT, 1.1f, true);
		button(c, "download", "Get more", x + w - 162f, y + 6f, 82f, 20f, false,
			() -> PaneBrowserScreen.open(this, kind, folder));
		button(c, "folder", "Folder", x + w - 76f, y + 6f, 68f, 20f, false,
			() -> net.minecraft.util.Util.getOperatingSystem().open(folder.toFile()));

		float column = (w - 30f) / 2f;
		column(c, "Available", organizer().pane$disabled(), false, left, x + 10f, y + 32f, column, h - 66f, dt);
		column(c, "Active (top wins)", organizer().pane$enabled(), true, right, x + 20f + column, y + 32f,
			column, h - 66f, dt);

		PaneKit.mid(c, textRenderer, "Drop files on the window to add them", x + 12f, y + h - 16f,
			PaneUi.TEXT_FAINT, 0.68f, false);
		button(c, "check", "Done", x + w - 86f, y + h - 28f, 76f, 20f, true, this::close);

		PaneDrop.draw(c, textRenderer, vw, vh, mx, my);
		PaneToast.draw(c, textRenderer, vw, vh, mx, my);
		c.getMatrices().popMatrix();
		PaneUi.alpha = 1f;
	}

	private void column(DrawContext c, String title, List<ResourcePackProfile> packs, boolean on,
			PaneScroll scroll, float x, float y, float w, float h, float dt) {
		PaneKit.mid(c, textRenderer, title, x + 2f, y + 6f, PaneUi.TEXT_DIM, 0.75f, true);
		float top = y + 16f;
		float view = h - 16f;
		scroll.update(packs.size() * 34f, view, dt);
		c.enableScissor((int) x, (int) top, (int) (x + w), (int) (top + view));
		for (int i = 0; i < packs.size(); i++) {
			float at = top + i * 34f - scroll.pos;
			// rows that are not fully visible get no buttons, so nothing hidden can be clicked
			if (at + 30f > top && at < top + view) {
				row(c, packs, i, on, x, at, w - 6f, at >= top - 1f && at + 30f <= top + view + 1f);
			}
		}
		c.disableScissor();
		scroll.bar(c, x + w - 3f, top, view, false);
	}

	private void row(DrawContext c, List<ResourcePackProfile> packs, int i, boolean on, float x, float y,
			float w, boolean live) {
		ResourcePackProfile pack = packs.get(i);
		PaneUi.rrect(c, x, y, w, 30f, 7f, 0x18FFFFFF);
		boolean fits = pack.getCompatibility().isCompatible();
		float room = w - (on ? 76f : 36f);
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, pack.getDisplayName().getString(), room, 0.8f, true),
			x + 8f, y + 10f, PaneUi.TEXT, 0.8f, true);
		String under = !fits ? "Made for another version"
			: pack.getDescription().getString().replace('\n', ' ');
		PaneKit.mid(c, textRenderer, PaneKit.fit(textRenderer, under, room, 0.65f, false), x + 8f, y + 21f,
			fits ? PaneUi.TEXT_FAINT : 0xFFE8A84C, 0.65f, false);
		float bx = x + w - 24f;
		if (!on) {
			boolean sure = pack.getId().equals(asked);
			button(c, sure ? "warn" : "right", "", bx, y + 5f, 20f, 20f, sure, live ? () -> enable(pack) : null);
			return;
		}
		button(c, "left", "", bx, y + 5f, 20f, 20f, false, live && !pack.isRequired() ? () -> {
			packs.remove(pack);
			organizer().pane$disabled().add(0, pack);
		} : null);
		button(c, "down", "", bx - 22f, y + 5f, 20f, 20f, false,
			live && movable(packs, i, i + 1) ? () -> Collections.swap(packs, i, i + 1) : null);
		button(c, "up", "", bx - 44f, y + 5f, 20f, 20f, false,
			live && movable(packs, i, i - 1) ? () -> Collections.swap(packs, i, i - 1) : null);
	}

	private static boolean movable(List<ResourcePackProfile> packs, int from, int to) {
		return to >= 0 && to < packs.size() && !packs.get(from).isPinned() && !packs.get(to).isPinned();
	}

	private void enable(ResourcePackProfile pack) {
		if (!pack.getCompatibility().isCompatible() && !pack.getId().equals(asked)) {
			asked = pack.getId();
			return;
		}
		asked = null;
		List<ResourcePackProfile> on = organizer().pane$enabled();
		// on top, but below packs that are pinned there
		int at = 0;
		while (at < on.size() && on.get(at).isPinned()) {
			at++;
		}
		organizer().pane$disabled().remove(pack);
		on.add(at, pack);
	}

	private void button(DrawContext c, String icon, String label, float x, float y, float w, float h,
			boolean primary, Runnable action) {
		boolean hot = action != null && !PaneDrop.open() && PaneKit.in(mx, my, x, y, w, h);
		if (action != null) {
			areas.add(new Area(x, y, w, h, action));
		}
		PaneKit.button(c, textRenderer, icon, label, x, y, w, h, hot ? 1f : 0f, primary, action != null);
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
		return super.mouseClicked(click, doubled);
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
