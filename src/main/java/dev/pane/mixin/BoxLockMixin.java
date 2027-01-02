package dev.pane.mixin;

import dev.pane.PaneBox;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Box Preview: Ctrl keeps the preview in place. */
@Mixin(HandledScreen.class)
public abstract class BoxLockMixin {
	@Inject(method = "drawMouseoverTooltip", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$locked(DrawContext context, int mouseX, int mouseY, CallbackInfo ci) {
		if (PaneBox.drawLocked((HandledScreen<?>) (Object) this, context, mouseX, mouseY)) {
			ci.cancel();
		}
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$keepClicks(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		if (PaneBox.covers(click.x(), click.y())) {
			cir.setReturnValue(true);
		}
	}
}
