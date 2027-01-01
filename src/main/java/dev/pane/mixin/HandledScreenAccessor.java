package dev.pane.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
	@Accessor("focusedSlot")
	net.minecraft.screen.slot.Slot pane$getFocusedSlot();

	@Accessor("x")
	int pane$getX();

	@Accessor("y")
	int pane$getY();

	@Accessor("backgroundWidth")
	int pane$getBackgroundWidth();

	@Accessor("backgroundHeight")
	int pane$getBackgroundHeight();
}
