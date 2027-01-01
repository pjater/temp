package dev.pane.mixin;

import net.minecraft.client.gui.screen.pack.ResourcePackOrganizer;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ResourcePackOrganizer.class)
public interface PackOrganizerAccessor {
	@Accessor("enabledPacks")
	List<ResourcePackProfile> pane$enabled();

	@Accessor("disabledPacks")
	List<ResourcePackProfile> pane$disabled();

	@Accessor("resourcePackManager")
	ResourcePackManager pane$manager();
}
