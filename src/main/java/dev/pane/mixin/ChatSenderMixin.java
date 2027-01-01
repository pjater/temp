package dev.pane.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.message.MessageHandler;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.text.Text;
import dev.pane.PaneAvatars;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.time.Instant;

/** Remembers who a message is from while it goes into the chat. */
@Mixin(MessageHandler.class)
public abstract class ChatSenderMixin {
	@Inject(method = "processChatMessageInternal", at = @At("HEAD"), require = 0)
	private void pane$chatFrom(MessageType.Parameters params, SignedMessage message, Text decorated,
			GameProfile sender, boolean onlySecure, Instant received, CallbackInfoReturnable<Boolean> cir) {
		PaneAvatars.fromPlayer(message.getSender());
	}

	@Inject(method = "processChatMessageInternal", at = @At("RETURN"), require = 0)
	private void pane$chatDone(CallbackInfoReturnable<Boolean> cir) {
		PaneAvatars.done();
	}

	@Inject(method = "onGameMessage", at = @At("HEAD"), require = 0)
	private void pane$serverFrom(Text message, boolean overlay, CallbackInfo ci) {
		if (!overlay) {
			PaneAvatars.fromServer();
		}
	}

	@Inject(method = "onGameMessage", at = @At("RETURN"), require = 0)
	private void pane$serverDone(Text message, boolean overlay, CallbackInfo ci) {
		PaneAvatars.done();
	}

	@Inject(method = "onProfilelessMessage", at = @At("HEAD"), require = 0)
	private void pane$unsignedFrom(Text content, MessageType.Parameters params, CallbackInfo ci) {
		PaneAvatars.fromServer();
	}

	@Inject(method = "onProfilelessMessage", at = @At("RETURN"), require = 0)
	private void pane$unsignedDone(Text content, MessageType.Parameters params, CallbackInfo ci) {
		PaneAvatars.done();
	}
}
