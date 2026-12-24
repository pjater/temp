package nl.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import nl.pane.PaneConfig;
import nl.pane.PanePacks;
import nl.pane.PaneRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws sliders in code (part of the "Buttons" setting). */
@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin {
	@Shadow protected double value;

	@Inject(
		method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$drawSlider(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.themeButtons || PanePacks.yieldsSprite("widget/slider")) {
			return;
		}
		PaneRender.drawSlider(context, (ClickableWidget) (Object) this, this.value);
		ci.cancel();
	}
}
