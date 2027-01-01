package dev.pane.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import dev.pane.PaneConfig;
import dev.pane.PanePacks;
import dev.pane.PaneRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Swaps vanilla sprites and textures for smooth, accent-coloured, animated drawings:
 * text fields, checkboxes, tooltips, slot highlight, creative tabs, list backgrounds,
 * separators and the container panels.
 */
@Mixin(DrawContext.class)
public abstract class DrawContextMixin {
	@Inject(
		method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$sprite(RenderPipeline pipeline, Identifier id, int x, int y, int w, int h, CallbackInfo ci) {
		if (PaneRender.drawThemedSprite((DrawContext) (Object) this, id, x, y, w, h, -1)) {
			ci.cancel();
		}
	}

	@Inject(
		method = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$spriteTinted(RenderPipeline pipeline, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (PaneRender.drawThemedSprite((DrawContext) (Object) this, id, x, y, w, h, color)) {
			ci.cancel();
		}
	}

	@Inject(
		method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$texture(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th, CallbackInfo ci) {
		if (PaneConfig.get().enabled && PaneRender.drawThemedTexture((DrawContext) (Object) this, id, x, y, u, v, w, h)) {
			ci.cancel();
		}
		if (!ci.isCancelled()) {
			Identifier other = PanePacks.recolored(id);
			if (other != null) {
				((DrawContext) (Object) this).drawTexture(pipeline, other, x, y, u, v, w, h, tw, th);
				ci.cancel();
			}
		}
	}

	/** The same, for the variant with a colour (tint). */
	@Inject(
		method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$textureTinted(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th, int color, CallbackInfo ci) {
		if (PaneConfig.get().enabled && PaneRender.drawThemedTexture((DrawContext) (Object) this, id, x, y, u, v, w, h)) {
			ci.cancel();
		}
		if (!ci.isCancelled()) {
			Identifier other = PanePacks.recolored(id);
			if (other != null) {
				((DrawContext) (Object) this).drawTexture(pipeline, other, x, y, u, v, w, h, tw, th, color);
				ci.cancel();
			}
		}
	}

	/** The same, for the variant with separate region sizes. */
	@Inject(
		method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIIIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$textureRegion(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int rw, int rh, int tw, int th, CallbackInfo ci) {
		if (PaneConfig.get().enabled && PaneRender.drawThemedTexture((DrawContext) (Object) this, id, x, y, u, v, w, h)) {
			ci.cancel();
		}
		if (!ci.isCancelled()) {
			Identifier other = PanePacks.recolored(id);
			if (other != null) {
				((DrawContext) (Object) this).drawTexture(pipeline, other, x, y, u, v, w, h, rw, rh, tw, th);
				ci.cancel();
			}
		}
	}

	@Inject(
		method = "fill(IIIII)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$fill(int x1, int y1, int x2, int y2, int color, CallbackInfo ci) {
		if ((color == 0xA0909090 || color == 0x80FFFFFF) && PaneRender.drawFillOverride((DrawContext) (Object) this, x1, y1, x2, y2, color)) {
			ci.cancel();
		}
	}
}
