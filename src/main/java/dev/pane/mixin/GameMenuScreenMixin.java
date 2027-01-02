package dev.pane.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import dev.pane.PaneConfig;
import dev.pane.PaneHudEditor;
import dev.pane.PaneRestart;
import dev.pane.PaneTitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wardrobe, mods, the HUD editor and a restart button from the pause menu, so you never have to leave the world or server for them. */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
	private GameMenuScreenMixin() {
		super(null);
	}

	@Inject(method = "init()V", at = @At("TAIL"), require = 0)
	private void pane$buttons(CallbackInfo ci) {
		if (!PaneConfig.get().enabled) {
			return;
		}
		int bottom = 0;
		for (Element e : this.children()) {
			// only the button column counts; corner buttons of other mods stay where they are
			if (e instanceof ClickableWidget w && w instanceof ButtonWidget && w.getX() >= this.width / 2 - 104
					&& w.getX() + w.getWidth() <= this.width / 2 + 104) {
				bottom = Math.max(bottom, w.getY() + w.getHeight());
			}
		}
		if (bottom == 0) {
			return; // F3 + Esc: paused without a menu
		}
		int y = Math.min(bottom + 4, this.height - 22);
		int x = this.width / 2 - 102;
		this.addDrawableChild(ButtonWidget.builder(Text.literal("Wardrobe"),
				b -> MinecraftClient.getInstance().setScreen(new PaneTitleScreen(this, PaneTitleScreen.TAB_WARDROBE)))
			.dimensions(x, y, 66, 20).build());
		this.addDrawableChild(ButtonWidget.builder(Text.literal("Mods"),
				b -> MinecraftClient.getInstance().setScreen(new PaneTitleScreen(this, PaneTitleScreen.TAB_MODS)))
			.dimensions(x + 69, y, 66, 20).build());
		this.addDrawableChild(ButtonWidget.builder(Text.literal("HUD editor"), b -> PaneHudEditor.open(this))
			.dimensions(x + 138, y, 66, 20).build());
		this.addDrawableChild(ButtonWidget.builder(Text.literal("Restart"), b -> PaneRestart.restart())
			.dimensions(x + 207, y, 50, 20).build());
	}
}
