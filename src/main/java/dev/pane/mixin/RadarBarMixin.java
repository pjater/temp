package dev.pane.mixin;

import dev.pane.PaneRadar;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.bar.Bar;
import net.minecraft.client.gui.hud.bar.LocatorBar;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Head Radar on top of the locator bar. */
@Mixin(LocatorBar.class)
public abstract class RadarBarMixin {
	@Inject(method = "renderAddons", at = @At("TAIL"), require = 0)
	private void pane$radar(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneRadar.render(context, tickCounter, ((Bar) this).getCenterY(MinecraftClient.getInstance().getWindow()));
	}
}
