package dev.pane.mixin;

import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import dev.pane.PaneRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Creative has its own drawForeground: make the tab label light there too. */
@Mixin(CreativeInventoryScreen.class)
public abstract class CreativeScreenMixin {
	@ModifyArg(
		method = "drawForeground(Lnet/minecraft/client/gui/DrawContext;II)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)I"
		),
		index = 4,
		require = 0
	)
	private int pane$labelColor(int color) {
		if ((color & 0xFFFFFF) != 0x404040) {
			return color;
		}
		if (PaneRender.isRecolored() || (PaneRender.panelDrawn && PaneRender.isThemedContainer((Object) this))) {
			return 0xFFE6EAFF;
		}
		return color;
	}
}
