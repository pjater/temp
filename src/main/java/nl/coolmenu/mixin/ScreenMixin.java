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
		boolean loading = (Object) this instanceof LevelLoadingScreen || (Object) this instanceof ConnectScreen
			|| (Object) this instanceof ProgressScreen || (Object) this instanceof MessageScreen
			|| (Object) this instanceof ReconfiguringScreen;
		boolean inWorld = client.world != null && !loading;
		if (inWorld && !(cfg.themePauseMenu && (Object) this instanceof GameMenuScreen)) {
			return;
		}

		int accent = cfg.accentColor();

		// achtergrond vervaagt zacht in bij elk nieuw scherm (laadschermen blijven meteen dicht)
		float fade = loading ? 1f : CoolAnim.openProgress(0f, 240f);
		int topAlpha = loading ? 255 : (int) (cfg.dimAlpha() * fade);
		if (topAlpha > 0) {
			int bottomAlpha = Math.min(255, topAlpha + (int) (0x30 * fade));
			context.fillGradient(0, 0, this.width, this.height,
				(topAlpha << 24) | (CoolRender.pal(0xFF080A18) & 0xFFFFFF), (bottomAlpha << 24) | (CoolRender.pal(0xFF050612) & 0xFFFFFF));
		}

		int glow = 50;
		if (cfg.glowAnimation && cfg.animations) {
			double t = (System.currentTimeMillis() % 6000L) / 6000.0;
			glow = (int) (45 + 30 * Math.sin(t * Math.PI * 2));
		}
		glow = (int) (glow * fade);
		context.fillGradient(0, this.height * 2 / 3, this.width, this.height, accent, (glow << 24) | accent);

		CoolRender.drawParticles(context, this.width, this.height);

		// bovenlijn met een lichtbundel die erlangs glijdt
		int lineBase = 0xFF000000 | accent;
		CoolRender.drawSweep(context, 0, 0, this.width, 1, lineBase, CoolRender.lerp(lineBase, 0xFFFFFFFF, 0.6f), 4200L, 160);

		if (title) {
			CoolRender.drawTitleLogo(context, this.width);
		}
	}
}
