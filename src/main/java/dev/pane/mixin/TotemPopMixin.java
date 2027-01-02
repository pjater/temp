package dev.pane.mixin;

import dev.pane.PaneConfig;
import dev.pane.PaneView;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Totem Pop: hides the item that flies up, or makes it smaller. */
@Mixin(InGameOverlayRenderer.class)
public abstract class TotemPopMixin {
	@Unique
	private boolean pane$scaled;

	@Inject(method = "renderFloatingItem", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$before(MatrixStack matrices, float progress, OrderedRenderCommandQueue queue, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		this.pane$scaled = false;
		if (!cfg.enabled || !PaneView.totemModOn()) {
			return;
		}
		if (!cfg.totemPop) {
			ci.cancel();
		} else if (cfg.totemSize < 0.999f) {
			// around the middle of the screen: the camera looks along the z axis
			matrices.push();
			matrices.scale(cfg.totemSize, cfg.totemSize, 1f);
			this.pane$scaled = true;
		}
	}

	@Inject(method = "renderFloatingItem", at = @At("RETURN"), require = 0)
	private void pane$after(MatrixStack matrices, float progress, OrderedRenderCommandQueue queue, CallbackInfo ci) {
		if (this.pane$scaled) {
			this.pane$scaled = false;
			matrices.pop();
		}
	}
}
