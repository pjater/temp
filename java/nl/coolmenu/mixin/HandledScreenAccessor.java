package nl.coolmenu.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
	@Accessor("x")
	int coolmenu$getX();

	@Accessor("y")
	int coolmenu$getY();

	@Accessor("backgroundWidth")
	int coolmenu$getBackgroundWidth();

	@Accessor("backgroundHeight")
	int coolmenu$getBackgroundHeight();
}
