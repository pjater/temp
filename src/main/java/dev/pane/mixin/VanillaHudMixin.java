package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import dev.pane.PaneVanilla;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves parts of the vanilla HUD to where they were put in the HUD editor. */
@Mixin(InGameHud.class)
public abstract class VanillaHudMixin {
	@Inject(method = "renderMainHud", at = @At("HEAD"), require = 0)
	private void pane$mainStart(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.HOTBAR);
	}

	@Inject(method = "renderMainHud", at = @At("RETURN"), require = 0)
	private void pane$mainEnd(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

	@Inject(method = "renderStatusBars", at = @At("HEAD"), require = 0)
	private void pane$statusStart(DrawContext context, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.STATUS);
	}

	@Inject(method = "renderStatusBars", at = @At("RETURN"), require = 0)
	private void pane$statusEnd(DrawContext context, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

	@Inject(method = "renderMountHealth", at = @At("HEAD"), require = 0)
	private void pane$mountStart(DrawContext context, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.STATUS);
	}

	@Inject(method = "renderMountHealth", at = @At("RETURN"), require = 0)
	private void pane$mountEnd(DrawContext context, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

	@Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("HEAD"), require = 0)
	private void pane$scoreStart(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.SCOREBOARD);
	}

	@Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("RETURN"), require = 0)
	private void pane$scoreEnd(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

	@Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), require = 0)
	private void pane$effectsStart(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.EFFECTS);
	}

	@Inject(method = "renderStatusEffectOverlay", at = @At("RETURN"), require = 0)
	private void pane$effectsEnd(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

	@Inject(method = "renderOverlayMessage", at = @At("HEAD"), require = 0)
	private void pane$actionStart(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.push(context, PaneVanilla.Part.ACTIONBAR);
	}

	@Inject(method = "renderOverlayMessage", at = @At("RETURN"), require = 0)
	private void pane$actionEnd(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
		PaneVanilla.pop(context);
	}

}
