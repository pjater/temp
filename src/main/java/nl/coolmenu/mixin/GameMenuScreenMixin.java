package nl.coolmenu.mixin;

import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import nl.coolmenu.CoolConfig;
import nl.coolmenu.CoolGallery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Screenshot viewer button in the pause menu (while in a world or on a server). */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
	protected GameMenuScreenMixin(Text title) {
		super(title);
	}

	@Inject(method = "initWidgets()V", at = @At("TAIL"), require = 0)
	private void coolmenu$addScreenshots(CallbackInfo ci) {
		if (!CoolConfig.get().enabled) {
			return;
		}
		this.addDrawableChild(ButtonWidget.builder(Text.literal("Screenshots"), b -> CoolGallery.open(this))
			.dimensions(6, 6, 80, 20).build());
	}
}
