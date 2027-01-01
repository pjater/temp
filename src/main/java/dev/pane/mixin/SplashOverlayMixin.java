package dev.pane.mixin;

import dev.pane.PaneConfig;
import dev.pane.PaneSplash;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the drawing of the red loading screen. Finishing the reload happens in the overlay's tick, which stays
 * vanilla; it waits for the start time that the drawing sets, so that is set here too.
 */
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {
	@Shadow @Final private MinecraftClient client;
	@Shadow @Final private ResourceReload reload;
	@Shadow @Final private boolean reloading;
	@Shadow private long reloadStartTime;
	@Shadow private long reloadCompleteTime;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$splash(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		// Remove Reloading Screen does its own thing with this overlay
		if (!cfg.enabled || !cfg.overlay || FabricLoader.getInstance().isModLoaded("rrls")) {
			return;
		}
		ci.cancel();
		long now = Util.getMeasuringTimeMs();
		if (reloading && reloadStartTime == -1L) {
			reloadStartTime = now;
		}
		long doneFor = reloadCompleteTime == -1L ? -1L : now - reloadCompleteTime;
		float left = PaneSplash.draw(context, this, reload.getProgress(), reloading, doneFor, mouseX, mouseY, delta);
		if (left <= 0f) {
			client.setOverlay(null);
		}
	}
}
