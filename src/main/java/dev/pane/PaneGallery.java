package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/** The way into the screenshot viewer from outside this package. */
public final class PaneGallery {
	private PaneGallery() {
	}

	public static void open(Screen parent) {
		MinecraftClient.getInstance().setScreen(new PaneViewerScreen(parent, null));
	}
}
