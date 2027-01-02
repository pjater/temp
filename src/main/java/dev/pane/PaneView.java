package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.entity.player.PlayerEntity;

/** Low Fire and Low Shield: both move something lower so you see more. */
public final class PaneView {
	private PaneView() {
	}

	private static boolean firePushed;
	private static boolean shieldPushed;

	public static boolean fireStart(MatrixStack matrices) {
		firePushed = false;
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.lowFire) {
			return false;
		}
		MinecraftClient client = MinecraftClient.getInstance();
		if (cfg.lowFireHide || cfg.lowFireImmune && client.player != null
				&& client.player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)) {
			return true;
		}
		matrices.push();
		matrices.translate(0f, -cfg.lowFireDrop / 100f, 0f);
		firePushed = true;
		return false;
	}

	public static void fireEnd(MatrixStack matrices) {
		if (firePushed) {
			matrices.pop();
			firePushed = false;
		}
	}

	public static void shieldStart(PlayerEntity player, ItemStack item, MatrixStack matrices) {
		shieldPushed = false;
		PaneConfig cfg = PaneConfig.get();
		if (!cfg.enabled || !cfg.lowShield || !item.isOf(Items.SHIELD)) {
			return;
		}
		int drop = player.isBlocking() ? cfg.lowShieldBlocking : cfg.lowShieldIdle;
		matrices.push();
		matrices.translate(0f, -drop / 100f, 0f);
		shieldPushed = true;
	}

	public static void shieldEnd(MatrixStack matrices) {
		if (shieldPushed) {
			matrices.pop();
			shieldPushed = false;
		}
	}

	/** The totem settings belong to the Totems mod: with that off, totems look as in the game. */
	public static boolean totemModOn() {
		return PaneHud.state(PaneHud.Mod.TOTEMS).on;
	}
}
