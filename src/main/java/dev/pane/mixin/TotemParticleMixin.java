package dev.pane.mixin;

import dev.pane.PaneConfig;
import dev.pane.PaneView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Totem Pop: no burst of totem particles when that is switched off. */
@Mixin(ParticleManager.class)
public abstract class TotemParticleMixin {
	@Inject(method = "addEmitter(Lnet/minecraft/entity/Entity;Lnet/minecraft/particle/ParticleEffect;I)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$totem(Entity entity, ParticleEffect effect, int age, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.enabled && PaneView.totemModOn() && !cfg.totemParticles && effect.getType() == ParticleTypes.TOTEM_OF_UNDYING
				&& (cfg.totemOthers || entity == MinecraftClient.getInstance().player)) {
			ci.cancel();
		}
	}
}
