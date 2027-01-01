package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import dev.pane.PaneClient;
import dev.pane.PaneConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** options.txt always gets your normal brightness, never the Fullbright value. */
@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
	@Unique
	private boolean pane$lowered;

	@Inject(method = "write", at = @At("HEAD"), require = 0)
	private void pane$before(CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options != null && mc.options.getGamma().getValue() > 1.0) {
			PaneClient.setGamma(mc, PaneConfig.get().gammaBefore);
			pane$lowered = true;
		}
	}

	@Inject(method = "write", at = @At("RETURN"), require = 0)
	private void pane$after(CallbackInfo ci) {
		if (pane$lowered) {
			pane$lowered = false;
			PaneClient.setGamma(MinecraftClient.getInstance(), PaneClient.FULLBRIGHT);
		}
	}
}
