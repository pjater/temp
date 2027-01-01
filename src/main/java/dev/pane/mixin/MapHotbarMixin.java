package dev.pane.mixin;

import dev.pane.PaneMapPeek;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells Map Peek that a slot belongs to the hotbar. */
@Mixin(InGameHud.class)
public abstract class MapHotbarMixin {
	@Inject(method = "renderHotbarItem", at = @At("HEAD"), require = 0)
	private void pane$hotbarStart(DrawContext context, int x, int y, RenderTickCounter counter, PlayerEntity player,
			ItemStack stack, int seed, CallbackInfo ci) {
		PaneMapPeek.hotbar(true);
	}

	@Inject(method = "renderHotbarItem", at = @At("RETURN"), require = 0)
	private void pane$hotbarEnd(DrawContext context, int x, int y, RenderTickCounter counter, PlayerEntity player,
			ItemStack stack, int seed, CallbackInfo ci) {
		PaneMapPeek.hotbar(false);
	}
}
