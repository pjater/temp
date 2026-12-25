package nl.pane;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The Right Shift menu: every client mod as a tile you click on or off, without leaving the game. */
public class PaneQuickScreen extends Screen {
	private record Tile(String name, BooleanSupplier on, Runnable flip) {
	}

	private static final int[] ZOOM_KEYS = {GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_Z};
	private static final String[] ZOOM_NAMES = {"C", "V", "Z"};

	private final Screen parent;
	private final List<Tile> tiles = new ArrayList<>();

	public PaneQuickScreen(Screen parent) {
		super(Text.literal("Client mods"));
		this.parent = parent;
		PaneConfig cfg = PaneConfig.get();
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			tiles.add(new Tile(m.label, () -> PaneHud.state(m).on, () -> PaneHud.state(m).on = !PaneHud.state(m).on));
		}
		tiles.add(new Tile("Zoom", () -> cfg.zoom, () -> cfg.zoom = !cfg.zoom));
		tiles.add(new Tile("Fullbright", () -> cfg.fullbright, () -> cfg.fullbright = !cfg.fullbright));
		tiles.add(new Tile("Toggle Sprint", () -> cfg.toggleSprint, () -> cfg.toggleSprint = !cfg.toggleSprint));
	}

	private static float panelW() {
		return 270f;
	}

	private static float panelH() {
		return 162f;
	}

	/** {x, y, w, h} of a tile; the two after the tiles are the buttons at the bottom. */
	private float[] box(int i) {
		float x = (this.width - panelW()) / 2f + 8f;
		float y = (this.height - panelH()) / 2f + 28f;
		if (i < tiles.size()) {
			return new float[] {x + (i % 3) * 86f, y + (i / 3) * 34f, 82f, 30f};
		}
		return new float[] {x + (i - tiles.size()) * 129f, y + 106f, 125f, 20f};
	}

	@Override
	public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
		c.fill(0, 0, this.width, this.height, 0x50000000);
	}

	@Override
	public void render(DrawContext c, int mouseX, int mouseY, float delta) {
		PaneUi.px = (float) this.client.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		float px = (this.width - panelW()) / 2f;
		float py = (this.height - panelH()) / 2f;
		PaneUi.glass(c, px, py, panelW(), panelH(), 10f);
		PaneUi.text(c, this.textRenderer, "Client mods", px + 10f, py + 10f, PaneUi.TEXT, 1.1f, true, false);
		for (int i = 0; i < tiles.size() + 2; i++) {
			float[] b = box(i);
			boolean hot = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + b[3];
			boolean tile = i < tiles.size();
			boolean on = tile && tiles.get(i).on().getAsBoolean();
			PaneUi.rrect(c, b[0], b[1], b[2], b[3], 7f,
				on ? PaneUi.fade(PaneUi.accent(), hot ? 0.75f : 0.55f) : (hot ? 0x40FFFFFF : 0x1CFFFFFF));
			String name = tile ? tiles.get(i).name() : (i == tiles.size() ? "Edit HUD" : "Zoom key: " + zoomName());
			float nw = PaneUi.width(this.textRenderer, name, 0.85f, false);
			PaneUi.text(c, this.textRenderer, name, b[0] + (b[2] - nw) / 2f, b[1] + (tile ? 7f : 6f), PaneUi.TEXT,
				0.85f, false, false);
			if (tile) {
				String state = on ? "On" : "Off";
				float sw = PaneUi.width(this.textRenderer, state, 0.65f, false);
				PaneUi.text(c, this.textRenderer, state, b[0] + (b[2] - sw) / 2f, b[1] + 19f,
					on ? PaneUi.TEXT : PaneUi.TEXT_FAINT, 0.65f, false, false);
			}
		}
	}

	private static String zoomName() {
		for (int i = 0; i < ZOOM_KEYS.length; i++) {
			if (ZOOM_KEYS[i] == PaneConfig.get().zoomKey) {
				return ZOOM_NAMES[i];
			}
		}
		return "C";
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		for (int i = 0; i < tiles.size() + 2; i++) {
			float[] b = box(i);
			if (click.button() != 0 || click.x() < b[0] || click.x() >= b[0] + b[2] || click.y() < b[1]
					|| click.y() >= b[1] + b[3]) {
				continue;
			}
			if (i < tiles.size()) {
				tiles.get(i).flip().run();
			} else if (i == tiles.size()) {
				this.client.setScreen(new PaneHudEditor(this));
			} else {
				int at = 0;
				for (int k = 0; k < ZOOM_KEYS.length; k++) {
					if (ZOOM_KEYS[k] == PaneConfig.get().zoomKey) {
						at = k;
					}
				}
				PaneConfig.get().zoomKey = ZOOM_KEYS[(at + 1) % ZOOM_KEYS.length];
			}
			PaneConfig.save();
			return true;
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			close();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		this.client.setScreen(parent);
	}
}
