package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The flat test world the HUD editor opens when you are not playing. It is kept and opened again next time.
 * You only leave it with the editor's Leave button or with Save and Quit.
 */
final class PaneEditorWorld {
	static final String NAME = "pane-hud-editor";
	/** Marks a world folder as the test world. */
	private static final String MARKER = "pane-temporary";

	private static boolean loading;
	private static boolean leaving;
	/** Ticks spent back on the title screen while waiting for the world. */
	private static int waited;
	private static MinecraftServer checked;
	private static boolean checkedResult;

	private PaneEditorWorld() {
	}

	static void start(Screen parent) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Path saves = mc.getLevelStorage().getSavesDirectory();
		// a world of your own with that name is left alone
		String folder = NAME;
		for (int n = 2; Files.exists(saves.resolve(folder)) && !Files.exists(saves.resolve(folder).resolve(MARKER)); n++) {
			folder = NAME + "-" + n;
		}
		loading = true;
		waited = 0;
		if (Files.exists(saves.resolve(folder).resolve("level.dat"))) {
			mc.createIntegratedServerLoader().start(folder, () -> mc.setScreen(parent));
			return;
		}
		try {
			Files.createDirectories(saves.resolve(folder));
			Files.writeString(saves.resolve(folder).resolve(MARKER), "The test world of the Pane HUD editor.");
		} catch (IOException ignored) {
		}
		LevelInfo info = new LevelInfo(folder, GameMode.SURVIVAL, false, Difficulty.PEACEFUL, true,
			new GameRules(FeatureFlags.DEFAULT_ENABLED_FEATURES), DataConfiguration.SAFE_MODE);
		mc.createIntegratedServerLoader().createAndStart(folder, info, new GeneratorOptions(0L, false, false),
			WorldPresets::createTestOptions, parent);
	}

	/** True while you are in the test world. */
	static boolean active() {
		MinecraftClient mc = MinecraftClient.getInstance();
		MinecraftServer server = mc.getServer();
		if (mc.world == null || server == null) {
			return false;
		}
		if (server != checked) {
			checked = server;
			checkedResult = Files.exists(server.getSavePath(WorldSavePath.ROOT).resolve(MARKER));
		}
		return checkedResult;
	}

	/** Leaves the test world on the next tick; the world is saved. */
	static void leave() {
		leaving = true;
	}

	static void tick(MinecraftClient mc) {
		if (leaving) {
			leaving = false;
			if (mc.world != null) {
				mc.disconnect(Text.literal("Saving the test world"));
				mc.setScreen(null);
			}
		}
		if (!loading) {
			return;
		}
		if (mc.world != null && mc.player != null && mc.currentScreen == null) {
			loading = false;
			if (active()) {
				mc.setScreen(new PaneHudEditor(null));
			}
		} else if (mc.world == null
				&& (mc.currentScreen instanceof TitleScreen || mc.currentScreen instanceof PaneTitleScreen)
				&& ++waited > 100) {
			loading = false; // loading was cancelled or failed
		}
	}
}
