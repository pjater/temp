package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.screen.world.WorldListWidget;
import dev.pane.PaneConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla greys out only the icon of a hovered world or server. The whole card lights up instead
 * (see ListCardsMixin), and the icon just gets a light shade so the play arrow stays readable.
 */
@Mixin({WorldListWidget.WorldEntry.class, MultiplayerServerListWidget.ServerEntry.class,
	MultiplayerServerListWidget.LanServerEntry.class})
public abstract class ListHoverMixin {
	@Redirect(
		method = "render",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V"),
		require = 0
	)
	private void pane$iconShade(DrawContext context, int x1, int y1, int x2, int y2, int color) {
		boolean icon = x2 - x1 == 32 && y2 - y1 == 32;
		PaneConfig cfg = PaneConfig.get();
		context.fill(x1, y1, x2, y2, icon && cfg.enabled && cfg.themedGuis ? 0x40000000 : color);
	}
}
