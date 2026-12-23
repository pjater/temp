package nl.coolmenu.mixin;

import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import nl.coolmenu.CoolSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CoolMenu settings as a normal row under the other options (main menu and in-game). */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin extends Screen {
	@Unique private ButtonWidget coolmenu$button;

	protected OptionsScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "init()V", at = @At("TAIL"), require = 0)
	private void coolmenu$add(CallbackInfo ci) {
		this.coolmenu$button = this.addDrawableChild(ButtonWidget.builder(Text.literal("CoolMenu Settings..."),
			b -> this.client.setScreen(new CoolSettingsScreen(this))).dimensions(0, 0, 310, 20).build());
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
		int bottom = 0;
		for (Element e : this.children()) {
			if (e instanceof ClickableWidget w && w != this.coolmenu$button && w.getWidth() == 150) {
				bottom = Math.max(bottom, w.getY() + w.getHeight());
			}
		}
		this.coolmenu$button.setPosition(this.width / 2 - 155, bottom + 4);
	}
}
