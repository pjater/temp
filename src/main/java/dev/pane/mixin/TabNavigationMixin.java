package dev.pane.mixin;

import dev.pane.PaneTabs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TabNavigationWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TabNavigationWidget.class)
public abstract class TabNavigationMixin {
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void pane$bar(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (PaneTabs.active()) {
			TabNavigationWidget nav = (TabNavigationWidget) (Object) this;
			PaneTabs.bar(context, nav, nav.children());
		}
	}
}
