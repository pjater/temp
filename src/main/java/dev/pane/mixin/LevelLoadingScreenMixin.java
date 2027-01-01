package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import dev.pane.PaneConfig;
import dev.pane.PaneRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smooth, accent-coloured loading bar for "Loading terrain" (singleplayer and multiplayer). */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {
	@Inject(
		method = "drawLoadingBar(Lnet/minecraft/client/gui/DrawContext;IIIIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$bar(DrawContext context, int x, int y, int width, int height, float progress, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.overlay) {
			return;
		}
		PaneRender.drawLoadingBar(context, x, y, width, height, progress);
		ci.cancel();
	}
}
