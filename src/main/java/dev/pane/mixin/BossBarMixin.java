package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.BossBarHud;
import dev.pane.PaneVanilla;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossBarHud.class)
public abstract class BossBarMixin {
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void pane$bossStart(DrawContext context, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.BOSS);
	}

	@Inject(method = "render", at = @At("RETURN"), require = 0)
	private void pane$bossEnd(DrawContext context, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

}
