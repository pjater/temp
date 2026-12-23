package nl.coolmenu.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.util.Identifier;
import nl.coolmenu.CoolPacks;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the texture of chests, shulkers, hoppers and dispensers with a custom panel. */
@Mixin({GenericContainerScreen.class, ShulkerBoxScreen.class, HopperScreen.class, Generic3x3ContainerScreen.class})
public abstract class ContainerBackgroundMixin {
	@Inject(
		method = "drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$panel(DrawContext context, float delta, int mouseX, int mouseY, CallbackInfo ci) {
		Object self = this;
		String texture = self instanceof ShulkerBoxScreen ? "shulker_box" : self instanceof HopperScreen ? "hopper"
			: self instanceof Generic3x3ContainerScreen ? "dispenser" : "generic_54";
		if (!CoolRender.isThemedContainer(self)
			|| CoolPacks.yields(Identifier.of("minecraft", "textures/gui/container/" + texture + ".png"))) {
			return;
		}
		CoolRender.drawContainerPanel(context, (HandledScreen<?>) (Object) this);
		ci.cancel();
	}
}
