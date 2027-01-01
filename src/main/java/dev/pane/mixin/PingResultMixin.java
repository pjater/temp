package dev.pane.mixin;

import dev.pane.PanePing;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.query.PingResultS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The answer to a ping packet, for the Ping HUD mod. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class PingResultMixin {
	@Inject(method = "onPingResult", at = @At("HEAD"), require = 0)
	private void pane$ping(PingResultS2CPacket packet, CallbackInfo ci) {
		PanePing.answered(packet.startTime());
	}
}
