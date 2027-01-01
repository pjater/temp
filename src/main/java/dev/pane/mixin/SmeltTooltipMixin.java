package dev.pane.mixin;

import dev.pane.PaneSmelt;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ItemStack.class)
public abstract class SmeltTooltipMixin {
	@Inject(method = "getTooltip", at = @At("RETURN"), require = 0)
	private void pane$smeltLines(Item.TooltipContext context, PlayerEntity player, TooltipType type,
			CallbackInfoReturnable<List<Text>> cir) {
		PaneSmelt.addTooltip((ItemStack) (Object) this, type, cir.getReturnValue());
	}
}
