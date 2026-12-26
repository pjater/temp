package nl.pane.mixin;

import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import nl.pane.PaneKeys;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD editor key and the keys of the client mods, only while you are playing. */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
	@Inject(method = "onKey", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$keys(long window, int action, KeyInput input, CallbackInfo ci) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (action == GLFW.GLFW_PRESS && client.currentScreen == null && client.world != null
				&& PaneKeys.press(input.key())) {
			ci.cancel();
		}
	}
}
