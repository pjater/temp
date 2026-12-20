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
 * Tekent alle gewone knoppen (ook die van andere mods) zelf, zonder texturen.
 * Knoppen met een eigen icoon (TexturedButtonWidget) blijven zoals ze zijn.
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
		if (!cfg.enabled || !cfg.themedButtons) {
			return;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world != null && !cfg.buttonsInWorld) {
			return;
		}
		ClickableWidget widget = (ClickableWidget) (Object) this;
		if (!CoolRender.shouldTheme(widget)) {
			return; // icoonknoppen en overige knoppen blijven zoals ze zijn
		}
		CoolRender.drawButton(context, widget);
		ci.cancel();
	}
}
