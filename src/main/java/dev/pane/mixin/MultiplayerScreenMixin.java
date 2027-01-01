package dev.pane.mixin;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.ServerList;
import net.minecraft.text.Text;
import dev.pane.PaneConfig;
import dev.pane.PaneFavorites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A search box for the server list, and pinned servers on top. */
@Mixin(MultiplayerScreen.class)
public abstract class MultiplayerScreenMixin extends Screen {
	@Shadow protected MultiplayerServerListWidget serverListWidget;
	@Shadow private ServerList serverList;

	@Unique
	private boolean pane$opened;

	private MultiplayerScreenMixin() {
		super(null);
	}

	@Inject(method = "init()V", at = @At("TAIL"), require = 0)
	private void pane$search(CallbackInfo ci) {
		if (!PaneConfig.get().enabled) {
			PaneFavorites.serverQuery = "";
			return;
		}
		// a new screen starts empty; coming back from "Add server" or a resize keeps the search
		if (!pane$opened) {
			pane$opened = true;
			PaneFavorites.serverQuery = "";
		}
		// PaneLists puts it above the list when the themed layout is on
		TextFieldWidget search = new TextFieldWidget(this.textRenderer, 8, 6, 110, 18, Text.literal("Search"));
		search.setPlaceholder(Text.literal("Search servers..."));
		search.setText(PaneFavorites.serverQuery);
		search.setChangedListener(text -> {
			PaneFavorites.serverQuery = text;
			((ServerListAccessor) this.serverListWidget).pane$updateEntries();
			this.serverListWidget.setScrollY(0);
		});
		this.addDrawableChild(search);
		PaneFavorites.pinServers(this.serverList);
		this.serverListWidget.setServers(this.serverList);
	}
}
