package dev.pane.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.screen.world.WorldListWidget;
import net.minecraft.client.gui.widget.EntryListWidget;
import dev.pane.PaneAnim;
import dev.pane.PaneConfig;
import dev.pane.PaneUi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Worlds and servers as separate cards instead of rows on a dirt strip. */
@Mixin(EntryListWidget.class)
@SuppressWarnings("rawtypes")
public abstract class ListCardsMixin extends EntryListWidget {
	// never used: extending the list gives access to its protected Entry class
	private ListCardsMixin() {
		super(null, 0, 0, 0, 0);
	}

	private boolean pane$cards() {
		Object self = this;
		return PaneConfig.get().enabled && PaneConfig.get().themedGuis
			&& (self instanceof WorldListWidget || self instanceof MultiplayerServerListWidget);
	}

	@Inject(method = "renderEntry", at = @At("HEAD"), require = 0)
	private void pane$card(DrawContext context, int mouseX, int mouseY, float delta, EntryListWidget.Entry entry,
			CallbackInfo ci) {
		if (!pane$cards()) {
			return;
		}
		int x = entry.getContentX() - 2;
		int y = entry.getContentY() - 2;
		int w = entry.getContentWidth() + 4;
		int h = entry.getContentHeight() + 4;
		boolean picked = ((EntryListWidget<?>) (Object) this).getSelectedOrNull() == entry;
		boolean hot = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
		float hv = PaneAnim.approach(entry, hot ? 1f : 0f, 16f);
		PaneUi.rrect(context, x, y, w, h, 6f, picked ? PaneUi.fade(PaneUi.accent(), 0.35f) : 0x14FFFFFF);
		if (hv > 0.01f) {
			// the whole card answers the mouse, not just the icon
			PaneUi.rrect(context, x, y, w, h, 6f, PaneUi.fade(0x30FFFFFF, hv));
			PaneUi.rrect(context, x, y + 4, 2, h - 8, 1f, PaneUi.fade(PaneUi.accent(), hv));
		}
		if (picked) {
			PaneUi.rrectBorder(context, x, y, w, h, 6f, 2f, PaneUi.accent());
		} else if (hv > 0.01f) {
			PaneUi.rrectBorder(context, x, y, w, h, 6f, 1f, PaneUi.fade(0xA0FFFFFF, hv));
		}
	}

	@Inject(method = "drawSelectionHighlight", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$noBox(CallbackInfo ci) {
		if (pane$cards()) {
			ci.cancel();
		}
	}

	@Inject(method = "drawMenuListBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$noBackground(CallbackInfo ci) {
		if (pane$cards()) {
			ci.cancel();
		}
	}

	@Inject(method = "drawHeaderAndFooterSeparators", at = @At("HEAD"), cancellable = true, require = 0)
	private void pane$noLines(CallbackInfo ci) {
		if (pane$cards()) {
			ci.cancel();
		}
	}
}
