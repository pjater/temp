package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.text.Text;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/** The throwaway flat world the HUD editor opens when you are not playing. It is deleted afterwards. */
final class PaneEditorWorld {
	static final String NAME = "pane-hud-editor";
	/** Only a folder with this file in it is ever deleted. */
	private static final String MARKER = "pane-temporary";

	private enum State {
		IDLE, LOADING, EDITING, LEAVING
	}

	private static State state = State.IDLE;
	private static String folder = NAME;
	private static boolean cleanedAtStart;
	/** Ticks spent back on the title screen while waiting for the world. */
	private static int waited;

	private PaneEditorWorld() {
	}

	static void start(Screen parent) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Path saves = mc.getLevelStorage().getSavesDirectory();
		delete(saves.resolve(NAME));
		// a world of your own with that name is left alone
		folder = Files.exists(saves.resolve(NAME)) ? NAME + "-" + System.currentTimeMillis() : NAME;
		try {
			Files.createDirectories(saves.resolve(folder));
			Files.writeString(saves.resolve(folder).resolve(MARKER), "Made by the Pane HUD editor.");
		} catch (IOException ignored) {
		}
		state = State.LOADING;
		waited = 0;
		LevelInfo info = new LevelInfo(folder, GameMode.SURVIVAL, false, Difficulty.PEACEFUL, true,
			new GameRules(FeatureFlags.DEFAULT_ENABLED_FEATURES), DataConfiguration.SAFE_MODE);
		mc.createIntegratedServerLoader().createAndStart(folder, info, new GeneratorOptions(0L, false, false),
			WorldPresets::createTestOptions, parent);
	}

	/** True while the editor runs in the temporary world, so closing it must leave that world. */
	static boolean active() {
		return state == State.EDITING;
	}

	static void leave() {
		state = State.LEAVING;
	}

	static void tick(MinecraftClient mc) {
		if (!cleanedAtStart && mc.world == null) {
			cleanedAtStart = true;
			delete(mc.getLevelStorage().getSavesDirectory().resolve(NAME));
		}
		switch (state) {
			case LOADING -> {
				if (mc.world != null && mc.player != null && mc.currentScreen == null) {
					state = State.EDITING;
					mc.setScreen(new PaneHudEditor(null));
				} else if (mc.world == null
						&& (mc.currentScreen instanceof TitleScreen || mc.currentScreen instanceof PaneTitleScreen)
						&& ++waited > 100) {
					state = State.IDLE; // loading was cancelled or failed
				}
			}
			case LEAVING -> {
				if (mc.world != null) {
					mc.disconnect(Text.literal("Left the HUD editor"));
				} else if (!mc.isIntegratedServerRunning()) {
					delete(mc.getLevelStorage().getSavesDirectory().resolve(folder));
					state = State.IDLE;
				}
			}
			case EDITING -> {
				if (mc.world == null) {
					state = State.LEAVING;
				}
			}
			default -> {
			}
		}
	}

	private static void delete(Path world) {
		if (!Files.exists(world.resolve(MARKER))) {
			return;
		}
		try (Stream<Path> files = Files.walk(world)) {
			files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		} catch (IOException ignored) {
		}
	}
}
