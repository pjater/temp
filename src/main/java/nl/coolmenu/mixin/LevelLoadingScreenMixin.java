package nl.coolmenu.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import nl.coolmenu.CoolConfig;
import nl.coolmenu.CoolRender;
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
	private void coolmenu$bar(DrawContext context, int x, int y, int width, int height, float progress, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.enabled || !cfg.overlay) {
			return;
		}
		CoolRender.drawLoadingBar(context, x, y, width, height, progress);
		ci.cancel();
	}
}
