package nl.coolmenu.mixin;

import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextIconButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import nl.coolmenu.CoolSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CoolMenu settings as a small icon button. Essential puts its own icon to the right of the bottom row
 * of options, so this one goes to the left of that row.
 */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
	@Unique private ClickableWidget coolmenu$button;

	protected OptionsScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "init()V", at = @At("TAIL"), require = 0)
	private void coolmenu$add(CallbackInfo ci) {
		TextIconButtonWidget button = TextIconButtonWidget.builder(Text.literal("CoolMenu Settings"),
				b -> this.client.setScreen(new CoolSettingsScreen(this)), true)
			.width(20).texture(Identifier.of("coolmenu", "icon/settings"), 12, 12).build();
		button.setTooltip(Tooltip.of(Text.literal("CoolMenu Settings")));
		this.coolmenu$button = this.addDrawableChild(button);
		coolmenu$place();
	}

	@Inject(method = "refreshWidgetPositions()V", at = @At("TAIL"), require = 0)
	private void coolmenu$moved(CallbackInfo ci) {
		coolmenu$place();
	}

	@Unique
	private void coolmenu$place() {
		if (this.coolmenu$button == null) {
			return;
		}
		int row = -1;
		for (Element e : this.children()) {
			if (e instanceof ClickableWidget w && w != this.coolmenu$button && w.getWidth() == 150) {
				row = Math.max(row, w.getY());
			}
		}
		if (row >= 0) {
			this.coolmenu$button.setPosition(this.width / 2 - 155 - 24, row);
		}
	}
}
