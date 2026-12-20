package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import nl.coolmenu.CoolConfig;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tekent alle sliders (volume, FOV, render distance...) in de nieuwe stijl. */
@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin {
	@Shadow protected double value;

	@Inject(
		method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$drawSlider(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.enabled || !cfg.themedButtons) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world != null && !cfg.buttonsInWorld) {
			return;
		}
		CoolRender.drawSlider(context, (ClickableWidget) (Object) this, this.value);
		ci.cancel();
	}
}
