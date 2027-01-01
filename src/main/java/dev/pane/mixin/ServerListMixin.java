package dev.pane.mixin;

import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.AlwaysSelectedEntryListWidget;
import dev.pane.PaneFavorites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/** Leaves only the servers that match the search. */
@Mixin(MultiplayerServerListWidget.class)
public abstract class ServerListMixin
		extends AlwaysSelectedEntryListWidget<MultiplayerServerListWidget.Entry> {
	// never used: extending the list gives access to its protected methods
	private ServerListMixin() {
		super(null, 0, 0, 0, 0);
	}

	@Inject(method = "updateEntries", at = @At("TAIL"), require = 0)
	private void pane$filter(CallbackInfo ci) {
		if (PaneFavorites.serverQuery.isBlank()) {
			return;
		}
		List<MultiplayerServerListWidget.Entry> keep = new ArrayList<>();
		for (MultiplayerServerListWidget.Entry entry : this.children()) {
			if (entry instanceof MultiplayerServerListWidget.ServerEntry server
					&& PaneFavorites.matches(server.getServer().name, server.getServer().address)) {
				keep.add(entry);
			}
		}
		if (!keep.contains(this.getSelectedOrNull())) {
			this.setSelected(null);
		}
		this.replaceEntries(keep);
	}
}
