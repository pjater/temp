package dev.pane.mixin;

import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.screen.pack.ResourcePackOrganizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PackScreen.class)
public interface PackScreenOrganizerAccessor {
	@Accessor("organizer")
	ResourcePackOrganizer pane$organizer();
}
