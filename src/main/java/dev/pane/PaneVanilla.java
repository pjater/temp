package dev.pane;

import net.minecraft.client.gui.DrawContext;

/** Where parts of the vanilla HUD stand: a shift from their normal place, as a part of the screen size. */
public final class PaneVanilla {
	/** The box of each part in its normal place is {from the middle or an edge, ...}; see box(). */
	public enum Part {
		HOTBAR("Hotbar"), STATUS("Health and food"), SCOREBOARD("Scoreboard"), BOSS("Boss bar"),
		EFFECTS("Effect icons"), ACTIONBAR("Action bar text");

		final String label;

		Part(String label) {
			this.label = label;
		}
	}

	private PaneVanilla() {
	}

	/** {x, y, w, h} of a part in its normal place. */
	static float[] box(Part part, float sw, float sh) {
		return switch (part) {
			case HOTBAR -> new float[] {sw / 2f - 91f, sh - 32f, 182f, 32f};
			case STATUS -> new float[] {sw / 2f - 91f, sh - 50f, 182f, 17f};
			case SCOREBOARD -> new float[] {sw - 92f, sh / 2f - 40f, 90f, 80f};
			case BOSS -> new float[] {sw / 2f - 91f, 2f, 182f, 18f};
			case EFFECTS -> new float[] {sw - 51f, 1f, 50f, 26f};
			case ACTIONBAR -> new float[] {sw / 2f - 70f, sh - 74f, 140f, 14f};
		};
	}

	static float[] offset(Part part) {
		return PaneConfig.get().vanilla.computeIfAbsent(part.name(), n -> new float[] {0f, 0f});
	}

	/** Always pushes, so pop() is safe even when the settings change in between. */
	public static void push(DrawContext c, Part part) {
		c.getMatrices().pushMatrix();
		PaneConfig cfg = PaneConfig.get();
		float[] o = cfg.vanilla.get(part.name());
		if (cfg.enabled && o != null) {
			c.getMatrices().translate(Math.round(o[0] * c.getScaledWindowWidth()),
				Math.round(o[1] * c.getScaledWindowHeight()));
		}
	}

	public static void pop(DrawContext c) {
		c.getMatrices().popMatrix();
	}
}
