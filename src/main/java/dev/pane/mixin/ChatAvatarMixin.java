package dev.pane.mixin;

import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import dev.pane.PaneAvatars;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Chat Avatars: puts the face in a new message, and keeps it out of the log file. */
@Mixin(ChatHud.class)
public abstract class ChatAvatarMixin {
	@ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
		at = @At("HEAD"), argsOnly = true, require = 0)
	private Text pane$face(Text message) {
		return PaneAvatars.decorate(message);
	}

	@Redirect(method = "logChatMessage", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/text/Text;getString()Ljava/lang/String;"), require = 0)
	private String pane$log(Text message) {
		return PaneAvatars.logged(message);
	}
}
