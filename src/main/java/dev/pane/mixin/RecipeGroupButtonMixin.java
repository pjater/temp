package dev.pane.mixin;

import dev.pane.PaneConfig;
import dev.pane.PaneRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.recipebook.RecipeGroupButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The icon of a recipe book tab slides along with its tab instead of jumping. */
@Mixin(RecipeGroupButtonWidget.class)
public abstract class RecipeGroupButtonMixin {
	@Unique
	private boolean pane$moved;

	@Inject(method = "renderIcons(Lnet/minecraft/client/gui/DrawContext;)V", at = @At("HEAD"), require = 0)
	private void pane$before(DrawContext context, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		this.pane$moved = cfg.enabled && cfg.themedGuis;
		if (this.pane$moved) {
			context.getMatrices().pushMatrix();
			context.getMatrices().translate(PaneRender.tabIconShift, 0f);
		}
	}

	@Inject(method = "renderIcons(Lnet/minecraft/client/gui/DrawContext;)V", at = @At("RETURN"), require = 0)
	private void pane$after(DrawContext context, CallbackInfo ci) {
		if (this.pane$moved) {
			this.pane$moved = false;
			context.getMatrices().popMatrix();
		}
	}
}
