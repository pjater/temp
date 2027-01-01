package dev.pane.mixin;

import net.minecraft.client.gui.screen.pack.PackScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.nio.file.Path;

@Mixin(PackScreen.class)
public interface PackScreenAccessor {
	@Accessor("file")
	Path pane$folder();
}
