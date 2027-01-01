package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.tooltip.TooltipState;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.sound.SoundManager;
import dev.pane.PaneAnim;
import dev.pane.PaneConfig;
import dev.pane.PaneSlider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Intro transition: buttons and fields slide into place, staggered from top to bottom. */
@Mixin(ClickableWidget.class)
public abstract class ClickableWidgetMixin {
	@Unique
	private boolean pane$pushed;

	@Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"), require = 0)
	private void pane$introIn(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		this.pane$pushed = false;
		if (!PaneAnim.enabled() || !PaneConfig.get().enabled) {
			return;
		}
		ClickableWidget w = (ClickableWidget) (Object) this;
		if (w.getHeight() > 48) {
			return; // lists and large widgets stay put
		}
		// after switching tabs the new page glides in from the side you went to
		float dx = dev.pane.PaneTabs.slide(w);
		float p = PaneAnim.msSinceOpen() > 600f ? 1f : PaneAnim.widgetIntro(w);
		if (p >= 0.999f && dx == 0f) {
			return;
		}
		context.getMatrices().pushMatrix();
		context.getMatrices().translate(dx, p >= 0.999f ? 0f : (1f - p) * 9f);
		this.pane$pushed = true;
	}

	@Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("RETURN"), require = 0)
	private void pane$introOut(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (this.pane$pushed) {
			this.pane$pushed = false;
			context.getMatrices().popMatrix();
		}
	}

	/** A redesigned slider shows its tooltip under the mouse only, and not while you are changing it. */
	@Redirect(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/tooltip/TooltipState;render(Lnet/minecraft/client/gui/DrawContext;IIZZLnet/minecraft/client/gui/ScreenRect;)V"),
		require = 0)
	private void pane$sliderTooltip(TooltipState tooltip, DrawContext context, int mouseX, int mouseY,
			boolean hovered, boolean focused, ScreenRect area) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.enabled && cfg.themeSliders && (Object) this instanceof PaneSlider slider) {
			hovered &= !slider.pane$adjusting();
			focused = false;
		}
		tooltip.render(context, mouseX, mouseY, hovered, focused, area);
	}

	/** Every button click goes through the "Click sounds" setting. */
	@Inject(method = "playDownSound(Lnet/minecraft/client/sound/SoundManager;)V", at = @At("HEAD"),
		cancellable = true, require = 0)
	private void pane$click(SoundManager manager, CallbackInfo ci) {
		if (PaneConfig.get().enabled) {
			dev.pane.PaneSound.click(1f);
			ci.cancel();
		}
	}

	/** A mouse click leaves a widget focused; only keyboard focus may look like hover. */
	@Inject(method = "isSelected()Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$selected(CallbackInfoReturnable<Boolean> cir) {
		if (!PaneConfig.get().enabled) {
			return;
		}
		ClickableWidget w = (ClickableWidget) (Object) this;
		cir.setReturnValue(w.isHovered()
			|| w.isFocused() && MinecraftClient.getInstance().getNavigationType().isKeyboard());
	}
}
