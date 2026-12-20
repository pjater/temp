package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import nl.coolmenu.CoolRender;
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

	@Inject(
		method = "renderBackground(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("TAIL"),
		require = 0
	)
	private void coolmenu$overlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		boolean title = (Object) this instanceof TitleScreen;
		if (!cfg.enabled || !cfg.overlay) {
			if (title) {
				CoolRender.drawTitleLogo(context, this.width);
			}
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null) {
			return;
		}
		boolean inWorld = client.world != null;
		if (inWorld && !(cfg.themePauseMenu && (Object) this instanceof GameMenuScreen)) {
			return;
		}

		int accent = cfg.accentColor();

		int topAlpha = cfg.dimAlpha();
		if (topAlpha > 0) {
			int bottomAlpha = Math.min(255, topAlpha + 0x30);
			context.fillGradient(0, 0, this.width, this.height,
				(topAlpha << 24) | 0x080A18, (bottomAlpha << 24) | 0x050612);
		}

		int glow = 50;
		if (cfg.glowAnimation) {
			double t = (System.currentTimeMillis() % 6000L) / 6000.0;
			glow = (int) (45 + 30 * Math.sin(t * Math.PI * 2));
		}
		context.fillGradient(0, this.height * 2 / 3, this.width, this.height, accent, (glow << 24) | accent);

		context.fill(0, 0, this.width, 1, 0xFF000000 | accent);

		if (title) {
			CoolRender.drawTitleLogo(context, this.width);
		}
	}
}
