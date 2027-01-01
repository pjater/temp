package dev.pane.mixin;

import net.minecraft.client.gui.screen.world.WorldListWidget;
import net.minecraft.world.level.storage.LevelSummary;
import dev.pane.PaneConfig;
import dev.pane.PaneFavorites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Pinned worlds first; the rest stays newest first. */
@Mixin(WorldListWidget.class)
public abstract class WorldListMixin {
	@ModifyVariable(method = "showSummaries", at = @At("HEAD"), argsOnly = true, require = 0)
	private List<LevelSummary> pane$pinned(List<LevelSummary> summaries) {
		if (!PaneConfig.get().enabled || summaries == null) {
			return summaries;
		}
		List<LevelSummary> sorted = new ArrayList<>(summaries);
		// sorting on two values: pinned, then the normal order
		sorted.sort(Comparator.<LevelSummary, Boolean>comparing(s -> !PaneFavorites.world(s.getName()))
			.thenComparing(Comparator.naturalOrder()));
		return sorted;
	}
}
