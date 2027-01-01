package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import dev.pane.PaneConfig;
import dev.pane.PanePacks;
import dev.pane.PaneRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws buttons in code (setting "Buttons"). With "Pack-proof" off, a resource pack that
 * brings its own button texture wins.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin {
	@Inject(
		method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$drawButton(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.enabled && dev.pane.PaneBrowse.is((ClickableWidget) (Object) this)) {
			dev.pane.PaneBrowse.draw(context, (ClickableWidget) (Object) this);
			ci.cancel();
			return;
		}
		if (!cfg.enabled || !cfg.themeButtons || PanePacks.yieldsSprite("widget/button")) {
			return;
		}
		ClickableWidget widget = (ClickableWidget) (Object) this;
		if (!PaneRender.shouldTheme(widget)) {
			return; // icon buttons stay as they are
		}
		PaneRender.drawButton(context, widget);
		ci.cancel();
	}

	/**
	 * Icon-only buttons (language, accessibility, ...) draw their frame through
	 * PressableWidget.drawButton and their icon separately. We replace only the frame.
	 */
	@Inject(
		method = "drawButton(Lnet/minecraft/client/gui/DrawContext;)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$drawIconFrame(DrawContext context, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.themeButtons || PanePacks.yieldsSprite("widget/button")) {
			return;
		}
		ClickableWidget widget = (ClickableWidget) (Object) this;
		boolean essential = widget.getClass().getName().startsWith("gg.essential");
		if (!essential && !PaneRender.isIconButton(widget)) {
			return; // text buttons are handled elsewhere
		}
		PaneRender.drawButtonFrame(context, widget);
		ci.cancel();
	}
}
