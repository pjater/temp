package dev.pane.mixin;

import dev.pane.PaneAnim;
import dev.pane.PaneConfig;
import dev.pane.PaneRender;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.recipebook.AnimatedResultButton;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Recipes pop in one after another: on opening, another tab or page, and "show craftable" / "show all". */
@Mixin(AnimatedResultButton.class)
public abstract class AnimatedResultButtonMixin {
	@Unique
	private boolean pane$scaled;

	@Inject(method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"), require = 0)
	private void pane$before(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		this.pane$scaled = false;
		if (!cfg.enabled || !cfg.themedGuis) {
			return;
		}
		ClickableWidget self = (ClickableWidget) (Object) this;
		float p = PaneRender.recipePop(self.getX(), self.getY());
		if (p < 0.999f) {
			float size = Math.max(0.001f, PaneAnim.easeOutBack(p));
			float cx = self.getX() + self.getWidth() / 2f;
			float cy = self.getY() + self.getHeight() / 2f;
			context.getMatrices().pushMatrix();
			context.getMatrices().translate(cx, cy);
			context.getMatrices().scale(size, size);
			context.getMatrices().translate(-cx, -cy);
			this.pane$scaled = true;
		}
	}

	@Inject(method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("RETURN"), require = 0)
	private void pane$after(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (this.pane$scaled) {
			this.pane$scaled = false;
			context.getMatrices().popMatrix();
		}
	}
}
