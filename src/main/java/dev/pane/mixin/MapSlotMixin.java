package dev.pane.mixin;

import dev.pane.PaneMapPeek;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Map Peek in every slot: this runs right after the item icon is drawn. */
@Mixin(DrawContext.class)
public abstract class MapSlotMixin {
	@Inject(method = "drawStackOverlay(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V",
		at = @At("HEAD"), require = 0)
	private void pane$mapSlot(TextRenderer renderer, ItemStack stack, int x, int y, String count, CallbackInfo ci) {
		PaneMapPeek.slot((DrawContext) (Object) this, stack, x, y);
		dev.pane.PaneBox.icon((DrawContext) (Object) this, stack, x, y);
	}
}
