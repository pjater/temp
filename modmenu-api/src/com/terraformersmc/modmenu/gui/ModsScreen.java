package com.terraformersmc.modmenu.gui;

import net.minecraft.class_2561;
import net.minecraft.class_437;

/**
 * An empty stand-in for Mod Menu's screen. Pane says it is "modmenu", so mods such as WalksyLib (2.0 and newer)
 * change this screen while the game starts, and stop the game when it is not there. Nothing opens it.
 */
public class ModsScreen extends class_437 {
	public ModsScreen(class_437 previous) {
		super(class_2561.method_43470("Mods"));
	}
}
