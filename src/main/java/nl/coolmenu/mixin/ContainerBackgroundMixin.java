package nl.coolmenu.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vervangt de texture van kisten, shulkers, hoppers en dispensers door een eigen paneel. */
@Mixin({GenericContainerScreen.class, ShulkerBoxScreen.class, HopperScreen.class, Generic3x3ContainerScreen.class})
public abstract class ContainerBackgroundMixin {
	@Inject(
		method = "drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$panel(DrawContext context, float delta, int mouseX, int mouseY, CallbackInfo ci) {
		if (!CoolRender.isThemedContainer((Object) this)) {
			return;
		}
		CoolRender.drawContainerPanel(context, (HandledScreen<?>) (Object) this);
		ci.cancel();
	}
}
