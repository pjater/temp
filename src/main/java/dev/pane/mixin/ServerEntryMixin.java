package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import dev.pane.PaneConfig;
import dev.pane.PaneFavorites;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The pin star on a server card. */
@Mixin(MultiplayerServerListWidget.ServerEntry.class)
public abstract class ServerEntryMixin {
	@Shadow @Final private MultiplayerScreen screen;
	@Shadow @Final private ServerInfo server;

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void pane$star(DrawContext context, int mouseX, int mouseY, boolean hovered, float delta,
			CallbackInfo ci) {
		if (!PaneConfig.get().enabled) {
			return;
		}
		MultiplayerServerListWidget.ServerEntry self = (MultiplayerServerListWidget.ServerEntry) (Object) this;
		PaneFavorites.star(context, self.getContentX() + self.getContentWidth(),
			self.getContentY() + self.getContentHeight(), PaneFavorites.server(server.address), hovered, mouseX,
			mouseY);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$pin(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		MultiplayerServerListWidget.ServerEntry self = (MultiplayerServerListWidget.ServerEntry) (Object) this;
		if (!PaneConfig.get().enabled || click.button() != 0 || !PaneFavorites.overStar(click.x(), click.y(),
				self.getContentX() + self.getContentWidth(), self.getContentY() + self.getContentHeight())) {
			return;
		}
		PaneFavorites.toggleServer(server.address);
		ServerList list = screen.getServerList();
		PaneFavorites.pinServers(list);
		MinecraftClient.getInstance().execute(() -> {
			// rebuilt after the click is over, not while the list is still handling it
			if (MinecraftClient.getInstance().currentScreen == screen) {
				MinecraftClient.getInstance().setScreen(screen);
			}
		});
		cir.setReturnValue(true);
	}

	/** While searching, rows do not line up with the saved list, so moving them is off. */
	@Inject(method = "swapEntries", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$noMove(int i, int j, CallbackInfo ci) {
		if (!PaneFavorites.serverQuery.isBlank()) {
			ci.cancel();
		}
	}
}
