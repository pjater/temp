package nl.coolmenu.mixin;

import nl.coolmenu.CoolExitScreen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import nl.coolmenu.CoolAnim;
import nl.coolmenu.CoolConfig;
import nl.coolmenu.CoolMusic;
import nl.coolmenu.CoolRender;
import nl.coolmenu.CoolTitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the vanilla title screen with the CoolMenu main menu, and restarts the intro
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
	private Screen coolmenu$replaceTitle(Screen screen) {
		CoolConfig c = CoolConfig.get();
		if (screen instanceof CoolTitleScreen && !(c.enabled && c.customTitle)) {
			return new TitleScreen();
		}
		// setScreen(null) outside a world makes vanilla create its own title screen afterwards
		boolean toTitle = screen == null && ((MinecraftClient) (Object) this).world == null;
		if (toTitle || screen != null && screen.getClass() == TitleScreen.class) {
			CoolConfig cfg = CoolConfig.get();
			if (cfg.enabled && cfg.customTitle) {
				return new CoolTitleScreen();
			}
		}
		return screen;
	}

	@Inject(method = "setScreen(Lnet/minecraft/client/gui/screen/Screen;)V", at = @At("HEAD"), require = 0)
	private void coolmenu$screenChanged(Screen screen, CallbackInfo ci) {
		CoolAnim.screenOpened();
		CoolRender.panelDrawn = false;
	}

	@Inject(method = "scheduleStop()V", at = @At("HEAD"), cancellable = true, require = 0)
	private void coolmenu$exit(CallbackInfo ci) {
		MinecraftClient mc = (MinecraftClient) (Object) this;
		CoolConfig c = CoolConfig.get();
		if (!c.enabled || !c.animations || CoolExitScreen.done) {
			return;
		}
		ci.cancel();
		if (!(mc.currentScreen instanceof CoolExitScreen)) {
			mc.setScreen(new CoolExitScreen(mc.currentScreen));
		}
	}

	@Inject(method = "tick()V", at = @At("TAIL"), require = 0)
	private void coolmenu$music(CallbackInfo ci) {
		CoolMusic.tick();
	}
}
