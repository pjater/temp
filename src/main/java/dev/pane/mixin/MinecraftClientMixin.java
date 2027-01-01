package dev.pane.mixin;

import dev.pane.PaneExitScreen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import dev.pane.PaneAnim;
import dev.pane.PaneConfig;
import dev.pane.PaneMusic;
import dev.pane.PaneRender;
import dev.pane.PaneTitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the vanilla title screen with the Pane main menu, and restarts the intro
 * transition at every screen that opens.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	/**
	 * Every path to the main menu (game start, disconnect, "Save and Quit", back buttons) goes through
	 * setScreen(new TitleScreen(...)), so swapping the argument here covers all of them. Only the exact
	 * vanilla class is replaced, so subclasses from other mods are left alone.
	 */
	@ModifyVariable(method = "setScreen(Lnet/minecraft/client/gui/screen/Screen;)V", at = @At("HEAD"), argsOnly = true, require = 0)
	private Screen pane$replaceTitle(Screen screen) {
		PaneConfig c = PaneConfig.get();
		if (screen instanceof PaneTitleScreen pane && !pane.inGame() && !(c.enabled && c.customTitle)) {
			return new TitleScreen();
		}
		// setScreen(null) outside a world makes vanilla create its own title screen afterwards
		boolean toTitle = screen == null && ((MinecraftClient) (Object) this).world == null;
		if (toTitle || screen != null && screen.getClass() == TitleScreen.class) {
			PaneConfig cfg = PaneConfig.get();
			if (cfg.enabled && cfg.customTitle) {
				return new PaneTitleScreen();
			}
		}
		return screen;
	}

	@Inject(method = "setScreen(Lnet/minecraft/client/gui/screen/Screen;)V", at = @At("HEAD"), require = 0)
	private void pane$screenChanged(Screen screen, CallbackInfo ci) {
		PaneAnim.screenOpened();
		PaneRender.panelDrawn = false;
	}

	@Inject(method = "scheduleStop()V", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$exit(CallbackInfo ci) {
		MinecraftClient mc = (MinecraftClient) (Object) this;
		PaneConfig c = PaneConfig.get();
		if (!c.enabled || !c.animations || PaneExitScreen.done) {
			return;
		}
		ci.cancel();
		if (!(mc.currentScreen instanceof PaneExitScreen)) {
			mc.setScreen(new PaneExitScreen(mc.currentScreen));
		}
	}

	@Inject(method = "tick()V", at = @At("TAIL"), require = 0)
	private void pane$music(CallbackInfo ci) {
		PaneMusic.tick();
		dev.pane.PaneClient.tick((MinecraftClient) (Object) this);
	}
}
