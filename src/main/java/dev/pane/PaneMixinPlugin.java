package dev.pane;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Our injections use require = 0, so a renamed method in Minecraft does not crash the game. This looks
 * whether each one is really called from the class it was meant for, and reports the ones that are not.
 */
public class PaneMixinPlugin implements IMixinConfigPlugin {
	private record Check(String feature, String... handlers) {
	}

	private static final Map<String, Check> CHECKS = Map.ofEntries(
		Map.entry("VanillaHudMixin", new Check("Moving the HUD", "pane$mainStart", "pane$mainEnd", "pane$statusStart",
			"pane$statusEnd", "pane$mountStart", "pane$mountEnd", "pane$scoreStart", "pane$scoreEnd",
			"pane$effectsStart", "pane$effectsEnd", "pane$actionStart", "pane$actionEnd")),
		Map.entry("BossBarMixin", new Check("Moving the boss bar", "pane$bossStart", "pane$bossEnd")),
		Map.entry("KeyRegisterMixin", new Check("Keys in Controls", "pane$registerKeys")),
		Map.entry("InGameHudMixin", new Check("HUD", "pane$hud", "pane$vitals")),
		Map.entry("FoodHudMixin", new Check("Food Info bars", "pane$underFood", "pane$overFood", "pane$overHealth")),
		Map.entry("FoodTooltipMixin", new Check("Food Info tooltips", "pane$food")),
		Map.entry("FoodLineMixin", new Check("Food Info tooltip icons", "pane$foodLine")),
		Map.entry("SmeltScreenMixin", new Check("Smelt Meter screens", "pane$smelt")),
		Map.entry("SmeltTooltipMixin", new Check("Smelt Meter tooltips", "pane$smeltLines")),
		Map.entry("RadarBarMixin", new Check("Head Radar", "pane$radar")),
		Map.entry("MapSlotMixin", new Check("Map Peek", "pane$mapSlot")),
		Map.entry("MapHotbarMixin", new Check("Map Peek on the hotbar", "pane$hotbarStart", "pane$hotbarEnd")),
		Map.entry("BoxTooltipMixin", new Check("Box Preview", "pane$box")),
		Map.entry("TotemStatusMixin", new Check("Warnings after a totem", "pane$totemUsed")),
		Map.entry("RecipeGroupButtonMixin", new Check("Recipe book tabs", "pane$before", "pane$after")),
		Map.entry("AnimatedResultButtonMixin", new Check("Recipe transitions", "pane$before", "pane$after")),
		Map.entry("BoxListMixin", new Check("Box Preview hiding the text list", "pane$boxList")),
		Map.entry("LowFireMixin", new Check("Low Fire", "pane$fireStart", "pane$fireEnd")),
		Map.entry("LowShieldMixin", new Check("Low Shield", "pane$shieldStart", "pane$shieldEnd")),
		Map.entry("ChatTimeMixin", new Check("Chat Timestamps", "pane$time", "pane$timeDone", "pane$history")),
		Map.entry("CrosshairMixin", new Check("Custom Crosshair", "pane$crosshair")),
		Map.entry("ChatSenderMixin", new Check("Chat Avatars senders", "pane$chatFrom", "pane$chatDone",
			"pane$serverFrom", "pane$serverDone")),
		Map.entry("ChatAvatarMixin", new Check("Chat Avatars", "pane$face", "pane$log")),
		Map.entry("ClickableWidgetMixin", new Check("Slider tooltips", "pane$sliderTooltip")),
		Map.entry("ZoomMixin", new Check("Zoom", "pane$zoom")),
		Map.entry("MouseMixin", new Check("CPS / zoom scroll", "pane$click", "pane$zoomWheel", "pane$lookX", "pane$lookY")),
		Map.entry("KeyboardMixin", new Check("Mod keys", "pane$keys")),
		Map.entry("GameOptionsMixin", new Check("Fullbright saving", "pane$before", "pane$after")),
		Map.entry("MultiplayerScreenMixin", new Check("Server search", "pane$search")),
		Map.entry("ServerListMixin", new Check("Server search filter", "pane$filter")),
		Map.entry("ServerEntryMixin", new Check("Server pins", "pane$star", "pane$pin", "pane$noMove")),
		Map.entry("WorldListMixin", new Check("World pin order", "pane$pinned")),
		Map.entry("WorldEntryMixin", new Check("World pins", "pane$star", "pane$pin")),
		Map.entry("BrowseButtonMixin", new Check("Browse buttons", "pane$browse")),
		Map.entry("CheatUtilsFontMixin", new Check("CheatUtils font", "pane$drawStart", "pane$drawEnd", "pane$sizeStart", "pane$sizeEnd")),
		Map.entry("ContainerBackgroundMixin", new Check("Container backgrounds", "pane$panel")),
		Map.entry("CreativeScreenMixin", new Check("Creative inventory labels", "pane$labelColor")),
		Map.entry("DrawContextMixin", new Check("Themed textures", "pane$sprite", "pane$spriteTinted", "pane$texture", "pane$textureTinted", "pane$textureRegion", "pane$fill")),
		Map.entry("EssentialMenuButtonMixin", new Check("Essential menu buttons", "pane$flat", "pane$colors")),
		Map.entry("GameMenuScreenMixin", new Check("Pause menu buttons", "pane$buttons")),
		Map.entry("HandledScreenMixin", new Check("Inventory labels", "pane$labelColor")),
		Map.entry("LevelLoadingScreenMixin", new Check("World loading bar", "pane$bar")),
		Map.entry("ListCardsMixin", new Check("List cards", "pane$card", "pane$noBox", "pane$noBackground", "pane$noLines")),
		Map.entry("ListHoverMixin", new Check("List hover", "pane$iconShade")),
		Map.entry("ListWidthMixin", new Check("List width", "pane$width")),
		Map.entry("LoadingScreenMixin", new Check("Loading screens", "pane$loading")),
		Map.entry("MinecraftClientMixin", new Check("Main menu and music", "pane$replaceTitle", "pane$screenChanged", "pane$exit", "pane$music")),
		Map.entry("OptionsScreenMixin", new Check("Options button", "pane$add", "pane$moved")),
		Map.entry("OwnListSkinMixin", new Check("Your skin and cape in the player list", "pane$skin")),
		Map.entry("OwnSkinMixin", new Check("Your skin and cape in game", "pane$skin")),
		Map.entry("PackScreenSwapMixin", new Check("Resource pack screen", "pane$packs")),
		Map.entry("PingResultMixin", new Check("Ping", "pane$ping")),
		Map.entry("PlayerEntityRendererMixin", new Check("3D Skin Layers", "pane$skinLayers")),
		Map.entry("PressableWidgetMixin", new Check("Themed buttons", "pane$drawButton", "pane$drawIconFrame")),
		Map.entry("RecipeBookResultsMixin", new Check("Recipe book animation", "pane$slideIn", "pane$slideOut")),
		Map.entry("ScreenMixin", new Check("Screen background", "pane$reveal", "pane$world", "pane$backdrop", "pane$overlay")),
		Map.entry("SliderWidgetMixin", new Check("Themed sliders", "pane$remember", "pane$sound", "pane$drawSlider")),
		Map.entry("SplashOverlayMixin", new Check("Loading overlay", "pane$splash")),
		Map.entry("TabButtonMixin", new Check("Themed tabs", "pane$tab")),
		Map.entry("TabNavigationMixin", new Check("Tab bar", "pane$bar")),
		Map.entry("TextRendererMixin", new Check("Sharp font", "pane$sharpFont")),
		Map.entry("TitleScreenMixin", new Check("Title screen button", "pane$addSettingsButton")));

	@Override
	public void postApply(String targetClassName, ClassNode target, String mixinClassName, IMixinInfo info) {
		Check check = CHECKS.get(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
		if (check == null) {
			return;
		}
		for (String handler : check.handlers()) {
			if (!called(target, handler)) {
				PaneHealth.broken(check.feature());
				LoggerFactory.getLogger("Pane").warn("{} does not work in this version: {} was not injected into {}",
					check.feature(), handler, targetClassName);
			}
		}
	}

	private static boolean called(ClassNode target, String handler) {
		for (MethodNode method : target.methods) {
			for (AbstractInsnNode insn : method.instructions.toArray()) {
				// Mixin renames handlers but keeps our name at the end
				if (insn instanceof MethodInsnNode call && call.name.endsWith(handler)) {
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo info) {
	}
}
