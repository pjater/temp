package dev.pane.mixin;

import net.minecraft.client.gui.screen.world.WorldListWidget;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(WorldListWidget.class)
public interface WorldListAccessor {
	@Accessor("search")
	String pane$search();

	@Accessor("levels")
	List<LevelSummary> pane$levels();

	@Invoker("showSummaries")
	void pane$show(String search, List<LevelSummary> summaries);
}
