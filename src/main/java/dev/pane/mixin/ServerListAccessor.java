package dev.pane.mixin;

import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiplayerServerListWidget.class)
public interface ServerListAccessor {
	@Invoker("updateEntries")
	void pane$updateEntries();
}
