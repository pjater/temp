package nl.coolmenu.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the vanilla text-field and checkbox sprites for smooth, code-drawn versions. */
@Mixin(DrawContext.class)
public abstract class DrawContextMixin {
	@Inject(
		method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$sprite(RenderPipeline pipeline, Identifier id, int x, int y, int w, int h, CallbackInfo ci) {
		if (CoolRender.drawThemedSprite((DrawContext) (Object) this, id, x, y, w, h)) {
			ci.cancel();
		}
	}

	@Inject(
		method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$spriteTinted(RenderPipeline pipeline, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (CoolRender.drawThemedSprite((DrawContext) (Object) this, id, x, y, w, h)) {
			ci.cancel();
		}
	}
}
