package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every Pane key is a normal Minecraft key binding. It shows up under Options > Controls, is saved in options.txt
 * and takes part in Minecraft's own conflict marking, in both directions.
 */
public final class PaneBinds {
	private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of("pane", "keys"));
	private static final Map<String, KeyBinding> ALL = new LinkedHashMap<>();

	// the names double as translation keys and options.txt keys, so they must not contain a colon
	static {
		add("editor", "Pane HUD editor", GLFW.GLFW_KEY_RIGHT_SHIFT);
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			add("hud." + m.name(), "Pane " + m.label, GLFW.GLFW_KEY_UNKNOWN);
		}
		add("zoom", "Pane Zoom", GLFW.GLFW_KEY_C);
		add("fullbright", "Pane Fullbright", GLFW.GLFW_KEY_UNKNOWN);
		add("layers", "Pane 3D Skin Layers", GLFW.GLFW_KEY_UNKNOWN);
	}

	private PaneBinds() {
	}

	private static void add(String id, String name, int key) {
		ALL.put(id, new KeyBinding(name, InputUtil.Type.KEYSYM, key, CATEGORY));
	}

	static KeyBinding get(String id) {
		return ALL.get(id);
	}

	/** Puts our bindings behind the vanilla ones, once. */
	public static KeyBinding[] addTo(KeyBinding[] keys) {
		List<KeyBinding> out = new ArrayList<>(Arrays.asList(keys));
		for (KeyBinding b : ALL.values()) {
			if (!out.contains(b)) {
				out.add(b);
			}
		}
		return out.toArray(new KeyBinding[0]);
	}

	static boolean matches(String id, KeyInput input) {
		KeyBinding b = get(id);
		return !b.isUnbound() && b.matchesKey(input);
	}

	/** Whether the key or mouse button of this binding is physically down during play. */
	static boolean held(String id) {
		MinecraftClient mc = MinecraftClient.getInstance();
		KeyBinding b = get(id);
		if (b.isUnbound() || mc.currentScreen != null) {
			return false;
		}
		InputUtil.Key key = InputUtil.fromTranslationKey(b.getBoundKeyTranslationKey());
		if (key.getCategory() == InputUtil.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), key.getCode()) == GLFW.GLFW_PRESS;
		}
		if (key.getCategory() == InputUtil.Type.KEYSYM) {
			return InputUtil.isKeyPressed(mc.getWindow(), key.getCode());
		}
		return b.isPressed();
	}

	static String keyName(String id) {
		KeyBinding b = get(id);
		return b.isUnbound() ? "None" : b.getBoundKeyLocalizedText().getString();
	}

	/** The names of the other bindings, vanilla or not, that use the same key. */
	static List<String> clashes(String id) {
		List<String> out = new ArrayList<>();
		KeyBinding mine = get(id);
		if (mine.isUnbound()) {
			return out;
		}
		for (KeyBinding other : MinecraftClient.getInstance().options.allKeys) {
			if (other != mine && !other.isUnbound()
					&& other.getBoundKeyTranslationKey().equals(mine.getBoundKeyTranslationKey())) {
				out.add(Text.translatable(other.getId()).getString());
			}
		}
		return out;
	}

	/** A key picked in a Pane panel: Escape keeps the old one, Delete or Backspace clears it. */
	static void bind(String id, int pressed) {
		if (pressed == GLFW.GLFW_KEY_ESCAPE || pressed <= 0) {
			return;
		}
		boolean clear = pressed == GLFW.GLFW_KEY_DELETE || pressed == GLFW.GLFW_KEY_BACKSPACE;
		get(id).setBoundKey(clear ? InputUtil.UNKNOWN_KEY : InputUtil.Type.KEYSYM.createFromCode(pressed));
		store();
	}

	static void resetAll() {
		for (KeyBinding b : ALL.values()) {
			b.setBoundKey(b.getDefaultKey());
		}
		store();
	}

	private static void store() {
		KeyBinding.updateKeysByCode();
		MinecraftClient.getInstance().options.write();
	}

	/** Once: carries the keys chosen in earlier versions (pane.json) over to Minecraft's controls. */
	static void migrate(PaneConfig cfg) {
		if (cfg.keysMoved) {
			return;
		}
		move("editor", cfg.editorKey);
		move("zoom", cfg.zoomKey);
		move("fullbright", cfg.fullbrightKey);
		move("layers", cfg.layersKey);
		for (PaneHud.Mod m : PaneHud.Mod.values()) {
			move("hud." + m.name(), PaneHud.state(m).key);
		}
		cfg.keysMoved = true;
		store();
		PaneConfig.save();
	}

	private static void move(String id, int old) {
		KeyBinding b = get(id);
		// someone who already changed it in Controls keeps that
		if (b.isDefault()) {
			b.setBoundKey(old > 0 ? InputUtil.Type.KEYSYM.createFromCode(old) : InputUtil.UNKNOWN_KEY);
		}
	}
}
