package nl.coolmenu.mixin;

import nl.coolmenu.CoolConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.awt.Color;
import java.lang.reflect.Field;

/** Gives Essential's own menu buttons (Host, Social, Wardrobe, ...) the CoolMenu colours. */
@Pseudo
@Mixin(targets = "gg.essential.gui.common.MenuButton", remap = false)
public abstract class EssentialMenuButtonMixin {
	/** No stone texture: use Essential's flat drawing, which we can recolour. */
	@Inject(method = "extractComponent", at = @At("HEAD"), require = 0, remap = false)
	private void coolmenu$flat(CallbackInfo ci) {
		if (!CoolConfig.get().enabled || !CoolConfig.get().themeButtons) {
			return;
		}
		try {
			Field f = this.getClass().getDeclaredField("shouldBeRetextured");
			f.setAccessible(true);
			f.set(this, Boolean.FALSE);
		} catch (ReflectiveOperationException ignored) {
		}
	}

	@ModifyArgs(method = "extractDefaultButton", require = 0, remap = false,
		at = @At(value = "INVOKE", target = "Lgg/essential/gui/common/MenuButton$Companion;extractButton", remap = false))
	private void coolmenu$colors(Args args) {
		if (!CoolConfig.get().enabled || !CoolConfig.get().themeButtons) {
			return;
		}
		Color base = args.get(5);
		boolean hover = base.getRed() >= 80 || base.getBlue() > 150;
		Color accent = new Color(CoolConfig.get().accentColor());
		Color fill = hover ? accent.darker().darker() : new Color(20, 22, 28, 220);
		args.set(5, fill);
		args.set(6, fill);
		args.set(7, fill);
		args.set(8, hover ? accent : new Color(58, 62, 74));
	}
}
