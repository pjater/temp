package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import dev.pane.PaneLoading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class LoadingScreenMixin {
	@Inject(method = "renderWithTooltip", at = @At("TAIL"), require = 0)
	private void pane$loading(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneLoading.render(context, (Screen) (Object) this, mouseX, mouseY, delta);
	}
}
