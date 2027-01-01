package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Talks to the Essential mod by reflection, so Pane also builds and runs without it.
 * Essential's title screen buttons are empty stand-ins that only work while Essential draws over the
 * vanilla screen, so their actions are called directly here.
 */
final class PaneEssential {
	record Saved(String name, String hash, boolean slim) {
	}

	private PaneEssential() {
	}

	static boolean present() {
		try {
			Class.forName("gg.essential.Essential", false, PaneEssential.class.getClassLoader());
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	static List<PaneModButtons.Entry> buttons(Runnable account, Consumer<String> error) {
		List<PaneModButtons.Entry> list = new ArrayList<>();
		list.add(new PaneModButtons.Entry("Invite / Host", () -> run(error, () -> {
			Class<?> bar = Class.forName("gg.essential.gui.menu.RightSideBarNew");
			call(bar.getField("Companion").get(null), "hostOrInviteButtonPressed");
		}), "plus"));
		list.add(screen("Social", "friends", "gg.essential.gui.friends.SocialMenu", error));
		list.add(screen("Wardrobe", "shirt", "gg.essential.gui.wardrobe.Wardrobe", error));
		list.add(screen("Pictures", "camera", "gg.essential.gui.screenshot.components.ScreenshotBrowser", error));
		list.add(new PaneModButtons.Entry("Settings", () -> run(error, () -> {
			Class<?> config = Class.forName("gg.essential.config.McEssentialConfig");
			Object instance = config.getField("INSTANCE").get(null);
			Object gui = config.getMethod("gui", String.class).invoke(instance, (Object) null);
			MinecraftClient.getInstance().setScreen((Screen) gui);
		}), "gear"));
		list.add(new PaneModButtons.Entry("Account", account, "person"));
		return list;
	}

	private static PaneModButtons.Entry screen(String label, String icon, String type, Consumer<String> error) {
		return new PaneModButtons.Entry(label, () -> run(error, () -> open(type)), icon);
	}

	/**
	 * Opens an Essential screen through GuiUtil.openScreen, like Essential's own buttons. That first
	 * arranges what the screen needs (terms of service, connection); building it directly skips that.
	 */
	private static void open(String type) throws Exception {
		Class<?> screen = Class.forName(type);
		for (Method m : Class.forName("gg.essential.util.GuiUtil").getMethods()) {
			if (!m.getName().equals("openScreen") || m.getParameterCount() != 2
				|| m.getParameterTypes()[0] != Class.class || !Modifier.isStatic(m.getModifiers())) {
				continue;
			}
			// a Kotlin function object, without needing Kotlin to build Pane
			Class<?> function = m.getParameterTypes()[1];
			Object factory = Proxy.newProxyInstance(function.getClassLoader(), new Class<?>[] {function},
				(self, method, args) -> switch (method.getName()) {
					case "invoke" -> screen.getConstructor().newInstance();
					case "equals" -> self == args[0];
					case "hashCode" -> System.identityHashCode(self);
					default -> "Pane screen factory";
				});
			m.invoke(null, screen, factory);
			return;
		}
		// an Essential version without that method
		MinecraftClient.getInstance().setScreen((Screen) screen.getConstructor().newInstance());
	}

	/** Opens Essential's own wardrobe, which makes Essential load the saved skins. */
	static void openWardrobe(Consumer<String> error) {
		run(error, () -> open("gg.essential.gui.wardrobe.Wardrobe"));
	}

	/** The skins saved in Essential's wardrobe. Empty until Essential has connected to its servers. */
	static List<Saved> skins() throws Exception {
		Object essential = Class.forName("gg.essential.Essential").getMethod("getInstance").invoke(null);
		Object manager = call(call(essential, "getConnectionManager"), "getSkinsManager");
		Object state = call(manager, "getSkins");
		Map<?, ?> map = (Map<?, ?>) call(state, "getUntracked");
		List<Saved> list = new ArrayList<>();
		for (Object item : map.values()) {
			Object skin = call(item, "getSkin");
			Enum<?> model = (Enum<?>) call(skin, "getModel");
			list.add(new Saved((String) call(item, "getName"), (String) call(skin, "getHash"), model.name().equals("ALEX")));
		}
		return list;
	}

	private static Object call(Object target, String name) throws Exception {
		Method m = target.getClass().getMethod(name);
		m.setAccessible(true);
		return m.invoke(target);
	}

	private interface Action {
		void run() throws Exception;
	}

	private static void run(Consumer<String> error, Action action) {
		try {
			action.run();
		} catch (Throwable t) {
			System.err.println("[Pane] Essential action failed: " + t);
			t.printStackTrace();
			error.accept("Essential could not open this");
		}
	}
}
