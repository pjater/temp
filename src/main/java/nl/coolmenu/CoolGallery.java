package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/** The way into the screenshot viewer from outside this package. */
public final class CoolGallery {
	private CoolGallery() {
	}

	public static void open(Screen parent) {
		MinecraftClient.getInstance().setScreen(new CoolViewerScreen(parent, null));
	}
}
