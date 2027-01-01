package dev.pane.mixin;

import dev.pane.PaneConfig;
import dev.pane.PanePackScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Opens Pane's pack screen wherever the game wants to open the vanilla one. */
@Mixin(MinecraftClient.class)
public abstract class PackScreenSwapMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen pane$packs(Screen screen) {
		return PaneConfig.get().enabled && screen != null && screen.getClass() == PackScreen.class
			? new PanePackScreen((PackScreen) screen) : screen;
	}
}
