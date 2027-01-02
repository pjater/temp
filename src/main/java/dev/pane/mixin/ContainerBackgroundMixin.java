package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.util.Identifier;
import dev.pane.PanePacks;
import dev.pane.PaneRender;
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
	private void pane$panel(DrawContext context, float delta, int mouseX, int mouseY, CallbackInfo ci) {
		Object self = this;
		String texture = self instanceof ShulkerBoxScreen ? "shulker_box" : self instanceof HopperScreen ? "hopper"
			: self instanceof Generic3x3ContainerScreen ? "dispenser" : "generic_54";
		if (!PaneRender.isThemedContainer(self)
			|| PanePacks.yields(Identifier.of("minecraft", "textures/gui/container/" + texture + ".png"))) {
			return;
		}
		PaneRender.drawContainerPanel(context, (HandledScreen<?>) (Object) this);
		ci.cancel();
	}

	/** With the game's own texture the colour goes on top of it. */
	@Inject(method = "drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V", at = @At("RETURN"), require = 0)
	private void pane$tint(DrawContext context, float delta, int mouseX, int mouseY, CallbackInfo ci) {
		HandledScreen<?> screen = (HandledScreen<?>) (Object) this;
		HandledScreenAccessor a = (HandledScreenAccessor) screen;
		// an injected cancel returns early, so this only runs when the game drew the background
		PaneRender.boxTint(context, screen, a.pane$getX(), a.pane$getY(), a.pane$getBackgroundWidth(),
			a.pane$getBackgroundHeight());
	}
}
