package dev.pane.mixin;

import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import dev.pane.PaneBinds;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the Pane keys to Minecraft's controls before options.txt is read, so their choice is loaded too. */
@Mixin(GameOptions.class)
public abstract class KeyRegisterMixin {
	@Shadow
	@Final
	@Mutable
	public KeyBinding[] allKeys;

	@Inject(method = "load", at = @At("HEAD"), require = 0)
	private void pane$registerKeys(CallbackInfo ci) {
		allKeys = PaneBinds.addTo(allKeys);
	}
}
