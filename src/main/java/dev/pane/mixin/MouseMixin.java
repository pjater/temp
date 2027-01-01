package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import dev.pane.PaneClient;
import dev.pane.PaneKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts clicks for CPS, and lets the wheel and mouse speed follow the zoom. */
@Mixin(Mouse.class)
public abstract class MouseMixin {
	@Inject(method = "onMouseButton", at = @At("HEAD"), require = 0)
	private void pane$click(long window, MouseInput input, int action, CallbackInfo ci) {
		if (action == 1 && MinecraftClient.getInstance().currentScreen == null) {
			PaneClient.clicked(input.button());
			if (MinecraftClient.getInstance().world != null) {
				PaneKeys.pressMouse(input.button());
			}
		}
	}

	@Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$zoomWheel(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (vertical != 0 && PaneClient.zooming()) {
			PaneClient.zoomWheel(vertical);
			ci.cancel();
		}
	}

	@ModifyArg(method = "updateMouse", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V"), index = 0, require = 0)
	private double pane$lookX(double x) {
		return x * PaneClient.lookScale();
	}

	@ModifyArg(method = "updateMouse", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V"), index = 1, require = 0)
	private double pane$lookY(double y) {
		return y * PaneClient.lookScale();
	}
}
