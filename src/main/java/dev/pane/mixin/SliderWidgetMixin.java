package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import dev.pane.PaneConfig;
import dev.pane.PanePacks;
import dev.pane.PaneRender;
import dev.pane.PaneSlider;
import dev.pane.PaneSound;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws sliders in code (setting "Sliders") and gives them their sound. */
@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin implements PaneSlider {
	@Shadow protected double value;

	@Unique
	private double pane$before;

	@Unique
	private long pane$changedAt;

	@Override
	public boolean pane$adjusting() {
		// half a second after the last change covers the arrow keys
		return System.currentTimeMillis() - this.pane$changedAt < 500L || GLFW.glfwGetMouseButton(
			MinecraftClient.getInstance().getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
	}

	@Inject(method = "setValue(D)V", at = @At("HEAD"), require = 0)
	private void pane$remember(double next, CallbackInfo ci) {
		this.pane$before = this.value;
	}

	/** Both dragging and the arrow keys end up here. */
	@Inject(method = "setValue(D)V", at = @At("TAIL"), require = 0)
	private void pane$sound(double next, CallbackInfo ci) {
		if (this.value != this.pane$before) {
			this.pane$changedAt = System.currentTimeMillis();
			PaneSound.vanilla(this.value);
		}
	}

	@Inject(
		method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void pane$drawSlider(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.themeSliders || PanePacks.yieldsSprite("widget/slider")) {
			return;
		}
		PaneRender.drawSlider(context, (ClickableWidget) (Object) this, this.value);
		ci.cancel();
	}
}
