package nl.pane.mixin;

import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import nl.pane.PaneConfig;
import nl.pane.PaneQuickScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opens the quick menu (Right Shift unless you picked another key). */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
	@Inject(method = "onKey", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$quickMenu(long window, int action, KeyInput input, CallbackInfo ci) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (action == GLFW.GLFW_PRESS && input.key() == PaneConfig.get().quickKey && client.currentScreen == null
				&& client.world != null && PaneConfig.get().enabled) {
			client.setScreen(new PaneQuickScreen(null));
			ci.cancel();
		}
	}
}
