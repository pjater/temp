package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import nl.coolmenu.CoolConfig;
import nl.coolmenu.CoolRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional pack-proof mode: draws plain text buttons in code (no textures).
 * Icon buttons are left untouched.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin {
	@Inject(
		method = "renderWidget(Lnet/minecraft/client/gui/DrawContext;IIF)V",
		at = @At("HEAD"),
		cancellable = true,
		require = 0
	)
	private void coolmenu$drawButton(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.enabled || !cfg.packProofButtons) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world != null && !cfg.buttonsInWorld) {
			return;
		}
		ClickableWidget widget = (ClickableWidget) (Object) this;
		if (!CoolRender.shouldTheme(widget)) {
			return; // icon buttons stay as they are
		}
		CoolRender.drawButton(context, widget);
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
	private void coolmenu$drawIconFrame(DrawContext context, CallbackInfo ci) {
		CoolConfig cfg = CoolConfig.get();
		if (!cfg.enabled || !cfg.themeIconButtons) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world != null && !cfg.buttonsInWorld) {
			return;
		}
		ClickableWidget widget = (ClickableWidget) (Object) this;
		boolean essential = widget.getClass().getName().startsWith("gg.essential");
		if (!essential && !CoolRender.isIconButton(widget)) {
			return; // text buttons are handled elsewhere
		}
		CoolRender.drawButtonFrame(context, widget);
		ci.cancel();
	}
}
