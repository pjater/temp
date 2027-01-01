package dev.pane.mixin;

import dev.pane.PaneCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the vanilla font in the CheatUtils status overlay. Does nothing without CheatUtils. */
@Pseudo
@Mixin(targets = "com.zergatul.cheatutils.font.VanillaFontRenderer", remap = false)
public abstract class CheatUtilsFontMixin {
	@Inject(method = "drawText", at = @At("HEAD"), require = 0)
	private void pane$drawStart(CallbackInfo ci) {
		PaneCompat.vanillaFont = true;
	}

	@Inject(method = "drawText", at = @At("RETURN"), require = 0)
	private void pane$drawEnd(CallbackInfo ci) {
		PaneCompat.vanillaFont = false;
	}

	@Inject(method = "getTextSize", at = @At("HEAD"), require = 0)
	private void pane$sizeStart(CallbackInfoReturnable<?> cir) {
		PaneCompat.vanillaFont = true;
	}

	@Inject(method = "getTextSize", at = @At("RETURN"), require = 0)
	private void pane$sizeEnd(CallbackInfoReturnable<?> cir) {
		PaneCompat.vanillaFont = false;
	}
}
