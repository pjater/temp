package dev.pane.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import dev.pane.PaneClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class ZoomMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
	private void pane$zoom(Camera camera, float tickProgress, boolean changingFov,
			CallbackInfoReturnable<Float> cir) {
		// the hand is drawn with changingFov off and keeps its size
		if (changingFov) {
			cir.setReturnValue(cir.getReturnValueF() / PaneClient.zoomFactor());
		}
	}
}
