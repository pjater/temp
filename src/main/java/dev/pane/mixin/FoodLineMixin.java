package dev.pane.mixin;

import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.text.OrderedText;
import dev.pane.PaneFoodTooltip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Turns the carrier line of Food Info into its icons. */
@Mixin(TooltipComponent.class)
public interface FoodLineMixin extends TooltipComponent {
	@Inject(method = "of(Lnet/minecraft/text/OrderedText;)Lnet/minecraft/client/gui/tooltip/TooltipComponent;",
		at = @At("HEAD"), cancellable = true, require = 0)
	private static void pane$foodLine(OrderedText text, CallbackInfoReturnable<TooltipComponent> cir) {
		if (text instanceof PaneFoodTooltip.Line line) {
			cir.setReturnValue(line.component());
		}
	}
}
