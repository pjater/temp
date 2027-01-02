package dev.pane.mixin;

import net.minecraft.client.gui.screen.world.WorldListWidget;
import net.minecraft.world.level.storage.LevelSummary;
import dev.pane.PaneConfig;
import dev.pane.PaneWorldOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** Pinned worlds first, then your own order; new worlds come first, newest on top. */
@Mixin(WorldListWidget.class)
public abstract class WorldListMixin {
	@ModifyVariable(method = "showSummaries", at = @At("HEAD"), argsOnly = true, require = 0)
	private List<LevelSummary> pane$pinned(List<LevelSummary> summaries) {
		if (!PaneConfig.get().enabled || summaries == null) {
			return summaries;
		}
		return PaneWorldOrder.sort(summaries);
	}
}
