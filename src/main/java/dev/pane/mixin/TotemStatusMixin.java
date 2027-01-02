package dev.pane.mixin;

import dev.pane.PaneWarnings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.EntityStatuses;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server says when a totem saved you: the warnings then know where those effects came from. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class TotemStatusMixin {
	@Inject(method = "onEntityStatus", at = @At("TAIL"), require = 0)
	private void pane$totemUsed(EntityStatusS2CPacket packet, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (packet.getStatus() == EntityStatuses.USE_TOTEM_OF_UNDYING && mc.world != null && mc.player != null
				&& packet.getEntity(mc.world) == mc.player) {
			PaneWarnings.totemUsed();
		}
	}
}
