package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.WorldListWidget;
import net.minecraft.world.level.storage.LevelSummary;
import dev.pane.PaneConfig;
import dev.pane.PaneFavorites;
import dev.pane.PaneWorldOrder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The pin star, the move arrows and dragging on a world card. */
@Mixin(WorldListWidget.WorldEntry.class)
public abstract class WorldEntryMixin {
	@Shadow @Final private WorldListWidget parent;
	@Shadow @Final private LevelSummary level;

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void pane$star(DrawContext context, int mouseX, int mouseY, boolean hovered, float delta,
			CallbackInfo ci) {
		if (!PaneConfig.get().enabled) {
			return;
		}
		WorldListWidget.WorldEntry self = (WorldListWidget.WorldEntry) (Object) this;
		PaneFavorites.star(context, self.getContentX() + self.getContentWidth(),
			self.getContentY() + self.getContentHeight(), PaneFavorites.world(level.getName()), hovered, mouseX,
			mouseY);
		PaneWorldOrder.card(context, (WorldListAccessor) parent, level, self.getContentX(), self.getContentY(),
			self.getContentWidth(), self.getContentHeight(), hovered, mouseX, mouseY);
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$pin(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
		WorldListWidget.WorldEntry self = (WorldListWidget.WorldEntry) (Object) this;
		if (!PaneConfig.get().enabled || click.button() != 0) {
			return;
		}
		if (PaneWorldOrder.press((WorldListAccessor) parent, level, self.getContentX(), self.getContentY(),
				self.getContentWidth(), click.x(), click.y())) {
			cir.setReturnValue(true);
			return;
		}
		if (!PaneFavorites.overStar(click.x(), click.y(), self.getContentX() + self.getContentWidth(),
				self.getContentY() + self.getContentHeight())) {
			return;
		}
		PaneFavorites.toggleWorld(level.getName());
		MinecraftClient.getInstance().execute(() -> {
			WorldListAccessor list = (WorldListAccessor) parent;
			if (list.pane$levels() != null) {
				list.pane$show(list.pane$search(), list.pane$levels());
			}
		});
		cir.setReturnValue(true);
	}
}
