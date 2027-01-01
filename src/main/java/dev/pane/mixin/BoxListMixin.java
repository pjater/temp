package dev.pane.mixin;

import dev.pane.PaneBox;
import net.minecraft.component.ComponentsAccess;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.Item;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/** Leaves out the game's text list while Box Preview shows the items. */
@Mixin(ContainerComponent.class)
public abstract class BoxListMixin {
	@Inject(method = "appendTooltip", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$boxList(Item.TooltipContext context, Consumer<Text> lines, TooltipType type,
			ComponentsAccess components, CallbackInfo ci) {
		if (PaneBox.hidesList()) {
			ci.cancel();
		}
	}
}
