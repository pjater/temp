package dev.pane.mixin;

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
import dev.pane.PaneAnim;
import dev.pane.PaneBackdrop;
import dev.pane.PaneRender;
import dev.pane.PaneScene;
import dev.pane.PaneConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow public int width;
	@Shadow public int height;

	/** The fade after opening a mod's settings. */
	@Inject(method = "renderWithTooltip", at = @At("TAIL"), require = 0)
	private void pane$reveal(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		dev.pane.PaneOpenFx.reveal(context, this.width, this.height);
		if ((Object) this instanceof net.minecraft.client.gui.screen.world.SelectWorldScreen) {
			dev.pane.PaneWorldOrder.frame(mouseY);
		}
	}

	/** Outside a world every menu stands in front of the same miniature world as the main menu. */
	@Inject(
		method = "renderBackground(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$world(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		if (!cfg.enabled || !cfg.overlay || client == null || client.world != null
			|| (Object) this instanceof TitleScreen) {
			return;
		}
		PaneScene.draw(context, this.width, this.height, 0f, 0f);
		PaneScene.weather(context, this.width, this.height);
		// calm the picture down so the menu on top of it stays readable
		float fade = PaneAnim.openProgress(0f, 240f);
		context.fillGradient(0, 0, this.width, this.height, (int) (0x40 + 0x40 * fade) << 24 | 0x0A0C14,
			(int) (0x50 + 0x50 * fade) << 24 | 0x0A0C14);
		PaneRender.drawChrome(context, (Screen) (Object) this);
		ci.cancel();
	}

	/** The vanilla title screen keeps its buttons and gets the background world behind them. */
	@Inject(
		method = "renderPanoramaBackground(Lnet/minecraft/client/gui/DrawContext;F)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$backdrop(DrawContext context, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.enabled && cfg.overlay && (Object) this instanceof TitleScreen) {
			PaneBackdrop.draw(context, this.width, this.height);
			ci.cancel();
		}
	}

	@Inject(
		method = "renderBackground(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("TAIL"),
		require = 0
	)
	private void pane$overlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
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
			PaneRender.drawChrome(context, (Screen) (Object) this);
			return;
		}

		// plain dark veil in the colour of the main menu; it fades in with every new screen
		float fade = loading ? 1f : PaneAnim.openProgress(0f, 240f);
		int topAlpha = loading ? 255 : (int) (PaneConfig.DIM_ALPHA * fade);
		if (topAlpha > 0) {
			int bottomAlpha = Math.min(255, topAlpha + (int) (0x30 * fade));
			context.fillGradient(0, 0, this.width, this.height, (topAlpha << 24) | 0x0E1016, (bottomAlpha << 24) | 0x0A0C12);
		}

		PaneRender.drawParticles(context, this.width, this.height);
		PaneRender.drawChrome(context, (Screen) (Object) this);
	}
}
