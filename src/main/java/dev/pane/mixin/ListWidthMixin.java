package dev.pane.mixin;

import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.screen.world.WorldListWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import dev.pane.PaneConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rows fill the new list panel. */
@Mixin({WorldListWidget.class, MultiplayerServerListWidget.class})
public abstract class ListWidthMixin {
	@Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$width(CallbackInfoReturnable<Integer> cir) {
		if (PaneConfig.get().enabled && PaneConfig.get().themedGuis) {
			cir.setReturnValue(((ClickableWidget) (Object) this).getWidth() - 24);
		}
	}
}
