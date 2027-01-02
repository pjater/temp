package dev.pane.mixin;

import dev.pane.PaneBox;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.client.gui.tooltip.TooltipPositioner;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Looks at each tooltip just before it is drawn, for the colour of a box. */
@Mixin(DrawContext.class)
public abstract class TooltipTintMixin {
	@Inject(method = "drawTooltipImmediately", at = @At("HEAD"), require = 0)
	private void pane$tint(TextRenderer tr, List<TooltipComponent> components, int x, int y,
			TooltipPositioner positioner, Identifier texture, CallbackInfo ci) {
		PaneBox.tint(components);
	}
}
