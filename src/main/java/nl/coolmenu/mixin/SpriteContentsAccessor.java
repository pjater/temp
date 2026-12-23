package nl.coolmenu.mixin;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read access to a sprite's pixels, so the menu village can be painted once into a single texture. */
@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {
	@Accessor("image")
	NativeImage coolmenu$getImage();
}
