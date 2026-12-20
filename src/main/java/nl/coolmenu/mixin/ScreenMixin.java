package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tekent een donkere overlay met blauwe gloed over de achtergrond van alle
 * menu's buiten een wereld (hoofdmenu, singleplayer, multiplayer, opties...).
 * De knoppen en widgets van andere mods blijven gewoon werken.
 */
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
		MinecraftClient client = MinecraftClient.getInstance();
		if (client == null || client.world != null) {
			return; // in een wereld laten we het pauzemenu met rust
		}

		// Donkere laag over de panorama
		context.fillGradient(0, 0, this.width, this.height, 0xA0080A18, 0xD0050612);

		// Zacht pulserende blauwe gloed onderaan
		double t = (System.currentTimeMillis() % 6000L) / 6000.0;
		int glow = (int) (45 + 30 * Math.sin(t * Math.PI * 2));
		int glowColor = (glow << 24) | 0x3B66FF;
		context.fillGradient(0, this.height * 2 / 3, this.width, this.height, 0x003B66FF, glowColor);

		// Dunne accentlijn bovenaan
		context.fill(0, 0, this.width, 1, 0xFF3B66FF);
	}
}
