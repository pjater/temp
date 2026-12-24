package nl.coolmenu.mixin;

import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import nl.coolmenu.CoolSkinLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
	@Inject(method = "<init>", at = @At("TAIL"))
	@SuppressWarnings("unchecked")
	private void coolmenu$skinLayers(CallbackInfo ci) {
		var context = (FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel>) (Object) this;
		((LivingEntityRendererAccessor) this).coolmenu$addFeature(new CoolSkinLayers.Feature(context));
	}
}
