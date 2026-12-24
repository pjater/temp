package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.ReconfiguringScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import nl.coolmenu.CoolAnim;
import nl.coolmenu.CoolRender;
import nl.coolmenu.CoolScene;
import nl.coolmenu.CoolConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow public int width;
	@Shadow public int height;

	/** Outside a world every menu stands in front of the same miniature world as the main menu. */
	@Inject(
		method = "renderBackground(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$world(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		if (!cfg.enabled || !cfg.overlay || !cfg.customTitle || client == null || client.world != null
			|| (Object) this instanceof TitleScreen) {
			return;
		}
		CoolScene.draw(context, this.width, this.height, 0f, 0f);
		CoolScene.snow(context, this.width, this.height);
		// calm the picture down so the menu on top of it stays readable
		float fade = CoolAnim.openProgress(0f, 240f);
		context.fillGradient(0, 0, this.width, this.height, (int) (0x40 + 0x40 * fade) << 24 | 0x0A0C14,
			(int) (0x50 + 0x50 * fade) << 24 | 0x0A0C14);
		CoolRender.drawChrome(context, (Screen) (Object) this);
		ci.cancel();
	}

	@Inject(
		method = "renderBackground(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("TAIL"),
		require = 0
	)
	private void coolmenu$overlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		boolean title = (Object) this instanceof TitleScreen;
		if (!cfg.enabled || !cfg.overlay) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null) {
			return;
		}
		boolean loading = (Object) this instanceof LevelLoadingScreen || (Object) this instanceof ConnectScreen
			|| (Object) this instanceof ProgressScreen || (Object) this instanceof MessageScreen
			|| (Object) this instanceof ReconfiguringScreen;
		boolean inWorld = client.world != null && !loading;
		if (inWorld && !((Object) this instanceof GameMenuScreen)) {
			CoolRender.drawChrome(context, (Screen) (Object) this);
			return;
		}

		// plain dark veil in the colour of the main menu; it fades in with every new screen
		float fade = loading ? 1f : CoolAnim.openProgress(0f, 240f);
		int topAlpha = loading ? 255 : (int) (CoolConfig.DIM_ALPHA * fade);
		if (topAlpha > 0) {
			int bottomAlpha = Math.min(255, topAlpha + (int) (0x30 * fade));
			context.fillGradient(0, 0, this.width, this.height, (topAlpha << 24) | 0x0E1016, (bottomAlpha << 24) | 0x0A0C12);
		}

		CoolRender.drawParticles(context, this.width, this.height);
		CoolRender.drawChrome(context, (Screen) (Object) this);
	}
}
