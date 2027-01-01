package dev.pane;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The Pane title screen replaces the vanilla one, so buttons other mods add there would be lost.
 * This builds a vanilla title screen that is never shown and keeps every widget that is not vanilla.
 *
 * Each button gets an icon: its own when it is a small icon button, otherwise the icon of the mod
 * that added it, otherwise the first letter of its name.
 */
final class PaneModButtons {
	private static final Set<String> VANILLA = Set.of(
		"menu.singleplayer", "menu.multiplayer", "menu.online", "menu.options", "menu.quit",
		"menu.playdemo", "menu.resetdemo", "options.language", "options.accessibility", "title.credits");
	/** Libraries: a button is never "theirs". */
	private static final Set<String> NOT_OWNERS = Set.of("minecraft", "java", "fabricloader", "pane", "mixinextras");
	private static final int ICON_PIXELS = 48;
	private static final Map<String, Identifier> MOD_ICONS = new HashMap<>();
	private static int next;

	/**
	 * @param widget    the other mod's button when it is small enough to be its own icon, else null
	 * @param builtIn   name of one of Pane's own icons (Essential's buttons), else null
	 * @param modIcon   icon of the mod that added the button, else null
	 */
	record Entry(String label, Runnable action, ClickableWidget widget, String builtIn, Identifier modIcon) {
		Entry(String label, Runnable action, String builtIn) {
			this(label, action, null, builtIn, null);
		}
	}

	private PaneModButtons() {
	}

	static List<Entry> collect(MinecraftClient mc, DrawContext c, Runnable account, Consumer<String> error) {
		List<Entry> found = new ArrayList<>();
		Screen shown = mc.currentScreen;
		try {
			TitleScreen hidden = new TitleScreen();
			// some mods only add their button when the screen being built is the open one
			mc.currentScreen = hidden;
			hidden.init(mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
			drawUnseen(c, hidden);
			Set<Element> seen = Collections.newSetFromMap(new IdentityHashMap<>());
			for (Element e : hidden.children()) {
				if (!seen.add(e)) {
					continue;
				}
				if (!(e instanceof ClickableWidget w)) {
					continue;
				}
				String translation = null;
				if (w.getMessage().getContent() instanceof TranslatableTextContent t) {
					translation = t.getKey();
					if (VANILLA.contains(translation)) {
						continue;
					}
				}
				String label = w.getMessage().getString().trim();
				// our own button, and Essential's empty stand-ins (added properly below)
				if (label.startsWith("Pane") || label.startsWith("<essential_")) {
					continue;
				}
				boolean iconButton = w.getWidth() <= 24 && w.getHeight() <= 24;
				found.add(new Entry(label.isEmpty() ? "Mod button " + (found.size() + 1) : label, () -> press(hidden, w),
					iconButton ? w : null, null, modIcon(w, translation, label)));
			}
		} catch (Throwable t) {
			System.err.println("[Pane] Could not collect mod buttons: " + t);
		} finally {
			mc.currentScreen = shown;
		}
		if (PaneEssential.present()) {
			found.addAll(PaneEssential.buttons(account, error));
		}
		System.out.println("[Pane] Mod buttons found: " + found.stream().map(Entry::label).toList());
		return found;
	}

	/**
	 * Some mods (Easy Install's "Add Mods") only add their button while the title screen is drawn.
	 * So it is drawn once, clipped to nothing.
	 */
	private static void drawUnseen(DrawContext c, TitleScreen hidden) {
		c.enableScissor(0, 0, 0, 0);
		c.getMatrices().pushMatrix();
		try {
			hidden.render(c, -1000, -1000, 0f);
		} catch (Throwable t) {
			// the buttons added in init are still there
			System.err.println("[Pane] Could not draw the hidden title screen: " + t);
		} finally {
			c.getMatrices().popMatrix();
			c.disableScissor();
		}
	}

	/** Draws the icon of a button in a square of {@code size} at (x, y). */
	static void icon(DrawContext c, Entry entry, float x, float y, float size) {
		float cx = x + size / 2f;
		float cy = y + size / 2f;
		if (entry.widget() != null && drawWidget(c, entry.widget(), x, y, size)) {
			return;
		}
		if (entry.builtIn() != null) {
			int col = PaneUi.TEXT;
			switch (entry.builtIn()) {
				case "friends" -> PaneUi.iconFriends(c, cx, cy, col);
				case "gear" -> PaneUi.iconGear(c, cx, cy, col);
				case "camera" -> PaneUi.iconCamera(c, cx, cy, col);
				case "person" -> PaneUi.iconPerson(c, cx, cy, size * 0.36f, col);
				case "plus" -> PaneUi.iconPlus(c, cx, cy, size * 0.6f, col);
				default -> {
					// a shirt
					PaneUi.rrect(c, cx - 3.5f, cy - 5f, 7f, 11f, 1.2f, col);
					PaneUi.line(c, cx - 3f, cy - 3.8f, cx - 5.8f, cy - 1f, 2.6f, col);
					PaneUi.line(c, cx + 3f, cy - 3.8f, cx + 5.8f, cy - 1f, 2.6f, col);
					PaneUi.disc(c, cx, cy - 5.2f, 1.7f, PaneUi.HOLE);
				}
			}
			return;
		}
		if (entry.modIcon() != null) {
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(x, y);
			c.getMatrices().scale(size / ICON_PIXELS, size / ICON_PIXELS);
			c.drawTexture(RenderPipelines.GUI_TEXTURED, entry.modIcon(), 0, 0, 0f, 0f, ICON_PIXELS, ICON_PIXELS,
				ICON_PIXELS, ICON_PIXELS, PaneUi.a(0xFFFFFFFF));
			c.getMatrices().popMatrix();
			return;
		}
		PaneUi.rrect(c, x, y, size, size, 4f, PaneUi.fade(PaneUi.accent(), 0.45f));
		String letter = entry.label().substring(0, 1).toUpperCase();
		var tr = MinecraftClient.getInstance().textRenderer;
		PaneUi.text(c, tr, letter, cx - PaneUi.width(tr, letter, 0.95f, true) / 2f, cy - 4.2f, PaneUi.TEXT, 0.95f,
			true, false);
	}

	/** Lets the other mod's small button draw itself, moved and scaled into our row. */
	private static boolean drawWidget(DrawContext c, ClickableWidget w, float x, float y, float size) {
		float side = Math.max(1, Math.max(w.getWidth(), w.getHeight()));
		c.getMatrices().pushMatrix();
		try {
			c.getMatrices().translate(x, y);
			c.getMatrices().scale(size / side, size / side);
			c.getMatrices().translate((side - w.getWidth()) / 2f - w.getX(), (side - w.getHeight()) / 2f - w.getY());
			w.visible = true;
			w.render(c, -1000, -1000, 0f);
			return true;
		} catch (Throwable t) {
			return false;
		} finally {
			c.getMatrices().popMatrix();
		}
	}

	private static Identifier modIcon(ClickableWidget w, String translation, String label) {
		try {
			ModContainer mod = owner(w);
			if (mod == null) {
				mod = named(translation, label);
			}
			// its button is a plain vanilla one, so neither check above can tell whose it is
			if (mod == null && label.equalsIgnoreCase("Add Mods")) {
				mod = FabricLoader.getInstance().getModContainer("easy-install").orElse(null);
			}
			return mod == null ? null : texture(mod);
		} catch (Throwable t) {
			System.err.println("[Pane] No icon for " + label + ": " + t);
			return null;
		}
	}

	/** The mod whose code is in the button: its own class, or the action stored in one of its fields. */
	private static ModContainer owner(ClickableWidget w) {
		List<Class<?>> classes = new ArrayList<>();
		classes.add(w.getClass());
		for (Class<?> type = w.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
			for (Field f : type.getDeclaredFields()) {
				if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) {
					continue;
				}
				try {
					f.setAccessible(true);
					Object value = f.get(w);
					if (value != null) {
						classes.add(value.getClass());
					}
				} catch (Throwable ignored) {
				}
			}
		}
		for (Class<?> type : classes) {
			String name = type.getName();
			int lambda = name.indexOf("$$");
			if (lambda >= 0) {
				name = name.substring(0, lambda);
			}
			if (name.startsWith("net.minecraft.") || name.startsWith("java.") || name.startsWith("com.mojang.")) {
				continue;
			}
			String file = name.replace('.', '/') + ".class";
			for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
				if (!NOT_OWNERS.contains(mod.getMetadata().getId()) && mod.findPath(file).isPresent()) {
					return mod;
				}
			}
		}
		return null;
	}

	/** Fallback: the translation key or the label names the mod. */
	private static ModContainer named(String translation, String label) {
		String text = label.toLowerCase();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			String id = mod.getMetadata().getId();
			if (NOT_OWNERS.contains(id)) {
				continue;
			}
			if (translation != null && List.of(translation.split("\\.")).contains(id)) {
				return mod;
			}
			String name = mod.getMetadata().getName().toLowerCase();
			if (name.length() > 3 && text.contains(name)) {
				return mod;
			}
		}
		return null;
	}

	private static Identifier texture(ModContainer mod) throws Exception {
		String id = mod.getMetadata().getId();
		if (MOD_ICONS.containsKey(id)) {
			return MOD_ICONS.get(id);
		}
		Identifier made = null;
		Optional<Path> file = mod.getMetadata().getIconPath(ICON_PIXELS).flatMap(mod::findPath);
		if (file.isPresent()) {
			try (InputStream in = Files.newInputStream(file.get())) {
				BufferedImage source = ImageIO.read(in);
				if (source != null) {
					BufferedImage small = PaneImages.scale(source, ICON_PIXELS, ICON_PIXELS);
					NativeImage img = new NativeImage(ICON_PIXELS, ICON_PIXELS, true);
					for (int y = 0; y < ICON_PIXELS; y++) {
						for (int x = 0; x < ICON_PIXELS; x++) {
							img.setColorArgb(x, y, small.getRGB(x, y));
						}
					}
					Identifier name = Identifier.of("pane", "modicon/" + next++);
					MinecraftClient.getInstance().getTextureManager()
						.registerTexture(name, new NativeImageBackedTexture(name::toString, img));
					made = name;
				}
			}
		}
		MOD_ICONS.put(id, made);
		return made;
	}

	private static void press(TitleScreen hidden, ClickableWidget w) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Screen shown = mc.currentScreen;
		w.visible = true;
		w.active = true;
		// many mods expect the title screen their button sits on to be the open one
		mc.currentScreen = hidden;
		try {
			if (w instanceof PressableWidget p) {
				p.onPress(new MouseInput(0, 0));
			} else {
				Click click = new Click(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0,
					new MouseInput(0, 0));
				if (!w.mouseClicked(click, false)) {
					hidden.mouseClicked(click, false);
				}
			}
		} finally {
			if (mc.currentScreen == hidden) {
				mc.currentScreen = shown;
			}
		}
	}
}
