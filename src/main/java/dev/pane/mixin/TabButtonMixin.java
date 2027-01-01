package dev.pane.mixin;

import dev.pane.PaneTabs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TabButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the whole vanilla tab, including the dark box behind the open one and its off-centre label. */
@Mixin(TabButtonWidget.class)
public abstract class TabButtonMixin {
	@Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$tab(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (PaneTabs.active()) {
			PaneTabs.tab(context, (TabButtonWidget) (Object) this);
			ci.cancel();
		}
	}
}
