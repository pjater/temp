package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.util.Identifier;
import nl.coolmenu.CoolConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Sharp text on every screen: the default font is swapped for the Poppins atlas that was rasterised for
 * the current GUI scale, so one font pixel is exactly one screen pixel (no nearest-neighbour downscaling).
 */
@Mixin(TextRenderer.class)
public abstract class TextRendererMixin {
	@ModifyVariable(method = "getGlyphs", at = @At("HEAD"), argsOnly = true)
	private StyleSpriteSource coolmenu$sharpFont(StyleSpriteSource source) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc == null || mc.getWindow() == null || !CoolConfig.get().enabled || !CoolConfig.get().customFont || !StyleSpriteSource.DEFAULT.equals(source)) {
			return source;
		}
		int step = Math.max(2, Math.min(24, (int) Math.round(mc.getWindow().getScaleFactor() * 2.0)));
		return new StyleSpriteSource.Font(Identifier.of("coolmenu", "medium_" + step));
	}
}
