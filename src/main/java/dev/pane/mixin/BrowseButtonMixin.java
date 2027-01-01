package dev.pane.mixin;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import dev.pane.PaneBrowse;
import net.minecraft.text.Text;
import dev.pane.PaneBrowserScreen;
import dev.pane.PaneConfig;
import dev.pane.PaneStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

/** A "Get ..." button at the top right of the world, pack and shader screens. */
@Mixin(Screen.class)
public abstract class BrowseButtonMixin {
	@Shadow
	protected abstract <T extends Element & Drawable & Selectable> T addDrawableChild(T child);

	@Inject(method = {"init(II)V", "clearAndInit()V"}, at = @At("TAIL"), require = 0)
	private void pane$browse(CallbackInfo ci) {
		if (!PaneConfig.get().enabled) {
			return;
		}
		Screen screen = (Screen) (Object) this;
		MinecraftClient client = MinecraftClient.getInstance();
		PaneStore.Kind kind;
		Path folder;
		int width = screen.width;
		// by name, so Pane also starts without Iris
		if (screen.getClass().getName().equals("net.irisshaders.iris.gui.screen.ShaderPackScreen")) {
			folder = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");
			kind = PaneStore.Kind.SHADER;
		} else if (screen instanceof PackScreen) {
			folder = ((PackScreenAccessor) screen).pane$folder();
			kind = folder.equals(client.getResourcePackDir()) ? PaneStore.Kind.RESOURCEPACK : PaneStore.Kind.DATAPACK;
		} else if (screen instanceof SelectWorldScreen || screen instanceof CreateWorldScreen) {
			folder = client.getLevelStorage().getSavesDirectory();
			kind = PaneStore.Kind.WORLD;
		} else {
			return;
		}
		// init(II) runs again when you come back to a screen
		for (Element child : screen.children()) {
			if (child instanceof ClickableWidget w && PaneBrowse.is(w)) {
				return;
			}
		}
		ButtonWidget button = ButtonWidget.builder(Text.literal("Get " + kind.label),
			b -> PaneBrowserScreen.open(screen, kind, folder)).dimensions(width - 104, 4, 100, 20).build();
		PaneBrowse.add(button, screen);
		addDrawableChild(button);
	}
}
