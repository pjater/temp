package dev.pane.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import dev.pane.PaneFoodTooltip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ItemStack.class)
public abstract class FoodTooltipMixin {
	@Inject(method = "getTooltip", at = @At("RETURN"), require = 0)
	private void pane$food(Item.TooltipContext context, PlayerEntity player, TooltipType type,
			CallbackInfoReturnable<List<Text>> cir) {
		PaneFoodTooltip.add((ItemStack) (Object) this, type, cir.getReturnValue());
	}
}
