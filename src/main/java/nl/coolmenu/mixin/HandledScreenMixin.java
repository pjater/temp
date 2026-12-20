package nl.coolmenu.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Maakt de labels ("Kist", "Inventaris") licht, zodat ze leesbaar zijn op het donkere paneel. */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
	@ModifyArg(
		method = "drawForeground(Lnet/minecraft/client/gui/DrawContext;II)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/DrawContext;drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)I"
		),
		index = 4,
		require = 0
	)
	private int coolmenu$labelColor(int color) {
		if (CoolRender.panelDrawn && CoolRender.isThemedContainer((Object) this)) {
			return 0xFFE6EAFF;
		}
		return color;
	}
}
