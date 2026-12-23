package nl.coolmenu.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import nl.coolmenu.CoolAnim;
import nl.coolmenu.CoolConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Intro-transitie: knoppen en velden schuiven gestaffeld (van boven naar beneden) op hun plek. */
@Mixin(ClickableWidget.class)
public abstract class ClickableWidgetMixin {
	@Unique
	private boolean coolmenu$pushed;

	@Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("HEAD"), require = 0)
	private void coolmenu$introIn(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		this.coolmenu$pushed = false;
		if (!CoolAnim.enabled() || !CoolConfig.get().enabled) {
			return;
		}
		ClickableWidget w = (ClickableWidget) (Object) this;
		if (w.getHeight() > 48 || CoolAnim.msSinceOpen() > 600f) {
			return; // lijsten en grote widgets blijven staan; na de intro kost dit niets
		}
		float p = CoolAnim.widgetIntro(w);
		if (p >= 0.999f) {
			return;
		}
		context.getMatrices().pushMatrix();
		context.getMatrices().translate(0f, (1f - p) * 9f);
		this.coolmenu$pushed = true;
	}

	@Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V", at = @At("RETURN"), require = 0)
	private void coolmenu$introOut(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (this.coolmenu$pushed) {
			this.coolmenu$pushed = false;
			context.getMatrices().popMatrix();
		}
	}

	/** A mouse click leaves a widget focused; only keyboard focus may look like hover. */
	@Inject(method = "isSelected()Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void coolmenu$selected(CallbackInfoReturnable<Boolean> cir) {
		if (!CoolConfig.get().enabled) {
			return;
		}
		ClickableWidget w = (ClickableWidget) (Object) this;
		cir.setReturnValue(w.isHovered()
			|| w.isFocused() && MinecraftClient.getInstance().getNavigationType().isKeyboard());
	}
}
