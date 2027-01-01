package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import dev.pane.PaneSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The head in the player list. */
@Mixin(value = PlayerListEntry.class, priority = 2000)
public abstract class OwnListSkinMixin {
	@Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true, require = 0)
	private void pane$skin(CallbackInfoReturnable<SkinTextures> cir) {
		PlayerListEntry self = (PlayerListEntry) (Object) this;
		if (self.getProfile().id().equals(MinecraftClient.getInstance().getSession().getUuidOrNull())) {
			cir.setReturnValue(PaneSkin.apply(cir.getReturnValue()));
		}
	}
}
