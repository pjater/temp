package dev.pane.mixin;

import dev.pane.PaneChatTime;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

/** Chat Timestamps. */
@Mixin(ChatHud.class)
public abstract class ChatTimeMixin {
	@Shadow
	@Final
	private List<ChatHudLine> messages;

	@Shadow
	private void refresh() {
	}

	@Unique
	private ChatHudLine pane$before;

	@ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V", at = @At("HEAD"), argsOnly = true, require = 0)
	private Text pane$time(Text message) {
		Text out = PaneChatTime.decorate(message, messages, this::refresh);
		pane$before = messages.isEmpty() ? null : messages.get(0);
		return out;
	}

	@Inject(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V", at = @At("TAIL"), require = 0)
	private void pane$timeDone(Text message, MessageSignatureData signature, MessageIndicator indicator,
			CallbackInfo ci) {
		PaneChatTime.added(messages, pane$before);
		pane$before = null;
	}

	@ModifyConstant(method = {"addMessage(Lnet/minecraft/client/gui/hud/ChatHudLine;)V", "addVisibleMessage"},
		constant = @Constant(intValue = 100), require = 0)
	private int pane$history(int vanilla) {
		return PaneChatTime.history(vanilla);
	}
}
