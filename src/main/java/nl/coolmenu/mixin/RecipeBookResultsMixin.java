package nl.coolmenu.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.recipebook.RecipeBookResults;
import nl.coolmenu.CoolConfig;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Recipes slide in when the book opens or another tab is chosen. */
@Mixin(RecipeBookResults.class)
public abstract class RecipeBookResultsMixin {
	@Unique
	private boolean coolmenu$moved;

	@Inject(method = "draw(Lnet/minecraft/client/gui/DrawContext;IIIIF)V", at = @At("HEAD"), require = 0)
	private void coolmenu$slideIn(DrawContext context, int x, int y, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		float p = CoolRender.recipeTransition();
		this.coolmenu$moved = cfg.enabled && cfg.themedGuis && p < 0.999f;
		if (this.coolmenu$moved) {
			context.getMatrices().pushMatrix();
			context.getMatrices().translate((1f - p) * 10f, 0f);
		}
	}

	@Inject(method = "draw(Lnet/minecraft/client/gui/DrawContext;IIIIF)V", at = @At("RETURN"), require = 0)
	private void coolmenu$slideOut(DrawContext context, int x, int y, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (this.coolmenu$moved) {
			this.coolmenu$moved = false;
			context.getMatrices().popMatrix();
		}
	}
}
