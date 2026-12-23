package nl.coolmenu.mixin;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import nl.coolmenu.CoolSettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "init()V", at = @At("TAIL"), require = 0)
	private void coolmenu$addSettingsButton(CallbackInfo ci) {
		this.addDrawableChild(ButtonWidget.builder(Text.literal("CoolMenu"),
			b -> this.client.setScreen(new CoolSettingsScreen(this)))
			.dimensions(6, 6, 70, 20).build());
	}
}
