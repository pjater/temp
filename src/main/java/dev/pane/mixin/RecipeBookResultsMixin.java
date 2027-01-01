package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.recipebook.RecipeBookResults;
import dev.pane.PaneConfig;
import dev.pane.PaneRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Recipes slide in when the book opens or another tab is chosen. */
@Mixin(RecipeBookResults.class)
public abstract class RecipeBookResultsMixin {
	@Unique
	private boolean pane$moved;

	@Inject(method = "draw(Lnet/minecraft/client/gui/DrawContext;IIIIF)V", at = @At("HEAD"), require = 0)
	private void pane$slideIn(DrawContext context, int x, int y, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		float p = PaneRender.recipeTransition();
		this.pane$moved = cfg.enabled && cfg.themedGuis && p < 0.999f;
		if (this.pane$moved) {
			context.getMatrices().pushMatrix();
			context.getMatrices().translate((1f - p) * 10f, 0f);
		}
	}

	@Inject(method = "draw(Lnet/minecraft/client/gui/DrawContext;IIIIF)V", at = @At("RETURN"), require = 0)
	private void pane$slideOut(DrawContext context, int x, int y, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (this.pane$moved) {
			this.pane$moved = false;
			context.getMatrices().popMatrix();
		}
	}
}
