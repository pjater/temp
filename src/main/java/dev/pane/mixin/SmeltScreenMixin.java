package dev.pane.mixin;

import dev.pane.PaneSmelt;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smelt Meter on the furnace and brewing stand screens. */
@Mixin(HandledScreen.class)
public abstract class SmeltScreenMixin {
	@Inject(method = "renderMain", at = @At("TAIL"), require = 0)
	private void pane$smelt(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneSmelt.render(context, (HandledScreen<?>) (Object) this, mouseX, mouseY);
		dev.pane.PaneBox.remember((HandledScreen<?>) (Object) this);
		dev.pane.PaneMapPeek.preview(context, (HandledScreen<?>) (Object) this);
	}
}
