package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import dev.pane.PaneFood;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Food Info on the hunger bar and the hearts. */
@Mixin(InGameHud.class)
public abstract class FoodHudMixin {
	@Inject(method = "renderFood", at = @At("HEAD"), require = 0)
	private void pane$underFood(DrawContext context, PlayerEntity player, int top, int right, CallbackInfo ci) {
		PaneFood.underFood(context, player, top, right);
	}

	@Inject(method = "renderFood", at = @At("RETURN"), require = 0)
	private void pane$overFood(DrawContext context, PlayerEntity player, int top, int right, CallbackInfo ci) {
		PaneFood.overFood(context, player, top, right);
	}

	@Inject(method = "renderHealthBar", at = @At("RETURN"), require = 0)
	private void pane$overHealth(DrawContext context, PlayerEntity player, int x, int y, int lines,
			int regeneratingHeartIndex, float maxHealth, int lastHealth, int health, int absorption, boolean blinking,
			CallbackInfo ci) {
		PaneFood.overHealth(context, player, x, y, lines);
	}
}
