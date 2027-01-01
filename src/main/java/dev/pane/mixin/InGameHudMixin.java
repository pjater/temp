package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import dev.pane.PaneHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void pane$vitals(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		dev.pane.PaneVitals.render(context, tickCounter);
	}

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void pane$hud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneHud.render(context);
		dev.pane.PaneFood.numbers(context);
	}
}
