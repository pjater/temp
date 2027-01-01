package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;

import java.util.List;

/** Custom Crosshair. */
public final class PaneCrosshair {
	private PaneCrosshair() {
	}

	/** True when ours was drawn and the game's own has to stay away. */
	public static boolean render(DrawContext c) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		// third person, spectating and the F3 axes stay the game's
		if (!cfg.enabled || !cfg.crosshair || client.player == null || client.player.isSpectator()
				|| !client.options.getPerspective().isFirstPerson()
				|| client.inGameHud.getDebugHud().shouldShowDebugHud()) {
			return false;
		}
		int x = c.getScaledWindowWidth() / 2;
		int y = c.getScaledWindowHeight() / 2;
		boolean aiming = cfg.crosshairAim && client.targetedEntity instanceof LivingEntity;
		List<int[]> rects = PaneCrosshairShape.rects(cfg.crosshairShape, cfg.crosshairSize, cfg.crosshairGap,
			cfg.crosshairThickness, cfg.crosshairDot);
		if (cfg.crosshairOutline) {
			for (int[] r : rects) {
				c.fill(x + r[0] - 1, y + r[1] - 1, x + r[2] + 1, y + r[3] + 1, 0xFF000000);
			}
		}
		int color = color(aiming ? cfg.crosshairAimColor : cfg.crosshairColor);
		for (int[] r : rects) {
			c.fill(x + r[0], y + r[1], x + r[2], y + r[3], color);
		}
		float ready = client.player.getAttackCooldownProgress(0f);
		if (cfg.crosshairCooldown && ready < 1f) {
			int top = y + cfg.crosshairGap + cfg.crosshairSize + 5;
			c.fill(x - 8, top, x + 8, top + 2, 0x80000000);
			c.fill(x - 8, top, x - 8 + Math.round(16f * ready), top + 2, color);
		}
		return true;
	}

	private static int color(int index) {
		int i = Math.floorMod(index, PaneHud.COLORS.length);
		return 0xFF000000 | (i == 1 ? PaneUi.accent() : PaneHud.COLORS[i]);
	}
}
