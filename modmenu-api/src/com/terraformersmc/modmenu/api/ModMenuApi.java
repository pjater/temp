package com.terraformersmc.modmenu.api;

import net.minecraft.class_2561;
import net.minecraft.class_437;

import java.util.Collections;
import java.util.Map;
import java.util.function.Consumer;

public interface ModMenuApi {
	static class_437 createModsScreen(class_437 previous) {
		return previous;
	}

	static class_2561 createModsButtonText() {
		return class_2561.method_43470("Mods");
	}

	default ConfigScreenFactory<?> getModConfigScreenFactory() {
		return screen -> null;
	}

	default UpdateChecker getUpdateChecker() {
		return null;
	}

	default Map<String, ConfigScreenFactory<?>> getProvidedConfigScreenFactories() {
		return Collections.emptyMap();
	}

	default Map<String, UpdateChecker> getProvidedUpdateCheckers() {
		return Collections.emptyMap();
	}

	default void attachModpackBadges(Consumer<String> consumer) {
	}
}
