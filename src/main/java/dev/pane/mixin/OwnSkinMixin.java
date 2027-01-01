package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import dev.pane.PaneSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** High priority: applied after Essential's own skin changes, so Pane has the last word. */
@Mixin(value = AbstractClientPlayerEntity.class, priority = 2000)
public abstract class OwnSkinMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true, require = 0)
	private void pane$skin(CallbackInfoReturnable<SkinTextures> cir) {
		if ((Object) this == MinecraftClient.getInstance().player) {
			cir.setReturnValue(PaneSkin.apply(cir.getReturnValue()));
		}
	}
}
