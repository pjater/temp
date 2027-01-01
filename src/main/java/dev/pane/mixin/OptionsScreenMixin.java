package dev.pane.mixin;

import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextIconButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import dev.pane.PaneSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pane settings as a small icon button. Essential puts its own icon to the right of the bottom row
 * of options, so this one goes to the left of that row.
 */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
	@Unique private ClickableWidget pane$button;

	protected OptionsScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "init()V", at = @At("TAIL"), require = 0)
	private void pane$add(CallbackInfo ci) {
		TextIconButtonWidget button = TextIconButtonWidget.builder(Text.literal("Pane Settings"),
				b -> this.client.setScreen(new PaneSettingsScreen(this)), true)
			.width(20).texture(Identifier.of("pane", "icon/settings"), 12, 12).build();
		button.setTooltip(Tooltip.of(Text.literal("Pane Settings")));
		this.pane$button = this.addDrawableChild(button);
		pane$place();
	}

	@Inject(method = "refreshWidgetPositions()V", at = @At("TAIL"), require = 0)
	private void pane$moved(CallbackInfo ci) {
		pane$place();
	}

	@Unique
	private void pane$place() {
		if (this.pane$button == null) {
			return;
		}
		int row = -1;
		for (Element e : this.children()) {
			if (e instanceof ClickableWidget w && w != this.pane$button && w.getWidth() == 150) {
				row = Math.max(row, w.getY());
			}
		}
		if (row >= 0) {
			this.pane$button.setPosition(this.width / 2 - 155 - 24, row);
		}
	}
}
