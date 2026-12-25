package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

/** The HUD mods: what they are, how big they are and how they are drawn, in game and in the editor. */
public final class PaneHud {
	enum Mod {
		FPS("FPS", true, 0f, 0f),
		COORDS("Coordinates", true, 0f, 0.09f),
		PING("Ping", false, 0f, 0.18f),
		CPS("CPS", false, 0f, 0.27f),
		KEYS("Keystrokes", false, 1f, 0.45f),
		ARMOR("Armor", false, 1f, 1f);

		final String label;
		final boolean startOn;
		final float startX;
		final float startY;

		Mod(String label, boolean startOn, float startX, float startY) {
			this.label = label;
			this.startOn = startOn;
			this.startX = startX;
			this.startY = startY;
		}
	}

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
	private static final int BOX = 0x8C0E1016;

	private PaneHud() {
	}

	static PaneConfig.Hud state(Mod mod) {
		return PaneConfig.get().hud.computeIfAbsent(mod.name(),
			n -> new PaneConfig.Hud(mod.startOn, mod.startX, mod.startY));
	}

	static float width(Mod mod) {
		return switch (mod) {
			case FPS, PING -> 52f;
			case COORDS -> 118f;
			case CPS -> 62f;
			case KEYS -> 62f;
			case ARMOR -> 52f;
		};
	}

	static float height(Mod mod) {
		return switch (mod) {
			case FPS, PING, COORDS, CPS -> 15f;
			case KEYS -> 72f;
			case ARMOR -> SLOTS.length * 18f + 2f;
		};
	}

	/** Called at the end of the in-game HUD. */
	public static void render(DrawContext c) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!PaneConfig.get().enabled || mc.player == null || mc.options.hudHidden
				|| mc.getDebugHud().shouldShowDebugHud() || mc.currentScreen instanceof PaneHudEditor) {
			return;
		}
		float oldPx = PaneUi.px;
		float oldAlpha = PaneUi.alpha;
		PaneUi.px = (float) mc.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		int sw = c.getScaledWindowWidth();
		int sh = c.getScaledWindowHeight();
		for (Mod mod : Mod.values()) {
			PaneConfig.Hud s = state(mod);
			if (s.on) {
				draw(c, mod, s.x * (sw - width(mod)), s.y * (sh - height(mod)));
			}
		}
		PaneUi.px = oldPx;
		PaneUi.alpha = oldAlpha;
	}

	/** Draws one mod with its top left corner at x, y. Without a world it shows example values. */
	static void draw(DrawContext c, Mod mod, float x, float y) {
		MinecraftClient mc = MinecraftClient.getInstance();
		TextRenderer tr = mc.textRenderer;
		float w = width(mod);
		float h = height(mod);
		switch (mod) {
			case FPS -> label(c, tr, x, y, w, h, mc.getCurrentFps() + "", "FPS");
			case PING -> {
				String ms = "0";
				if (mc.player != null && mc.getNetworkHandler() != null) {
					PlayerListEntry me = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
					ms = me == null ? "--" : me.getLatency() + "";
				}
				label(c, tr, x, y, w, h, ms, "ms");
			}
			case COORDS -> {
				String at = mc.player == null ? "0  64  0"
					: (int) Math.floor(mc.player.getX()) + "  " + (int) Math.floor(mc.player.getY()) + "  "
						+ (int) Math.floor(mc.player.getZ());
				label(c, tr, x, y, w, h, at, "XYZ");
			}
			case CPS -> label(c, tr, x, y, w, h, PaneClient.cps(true) + " | " + PaneClient.cps(false), "CPS");
			case KEYS -> {
				key(c, tr, mc.options.forwardKey, "W", x + 21f, y, 20f, 18f);
				key(c, tr, mc.options.leftKey, "A", x, y + 20f, 20f, 18f);
				key(c, tr, mc.options.backKey, "S", x + 21f, y + 20f, 20f, 18f);
				key(c, tr, mc.options.rightKey, "D", x + 42f, y + 20f, 20f, 18f);
				key(c, tr, mc.options.attackKey, "LMB", x, y + 40f, 30.5f, 18f);
				key(c, tr, mc.options.useKey, "RMB", x + 31.5f, y + 40f, 30.5f, 18f);
				key(c, tr, mc.options.jumpKey, "SPACE", x, y + 60f, 62f, 12f);
			}
			case ARMOR -> armor(c, tr, mc, x, y, w, h);
		}
	}

	private static void label(DrawContext c, TextRenderer tr, float x, float y, float w, float h, String value,
			String unit) {
		PaneUi.rrect(c, x, y, w, h, 4f, BOX);
		float vw = PaneUi.width(tr, value, 0.9f, true);
		float uw = PaneUi.width(tr, unit, 0.7f, false);
		float at = x + (w - vw - uw - 4f) / 2f;
		PaneUi.text(c, tr, value, at, y + h / 2f - 4f, PaneUi.TEXT, 0.9f, true, false);
		PaneUi.text(c, tr, unit, at + vw + 4f, y + h / 2f - 3.1f, PaneUi.TEXT_DIM, 0.7f, false, false);
	}

	private static void key(DrawContext c, TextRenderer tr, KeyBinding binding, String name, float x, float y,
			float w, float h) {
		boolean down = binding.isPressed();
		PaneUi.rrect(c, x, y, w, h, 4f, down ? PaneUi.fade(PaneUi.accent(), 0.85f) : BOX);
		float tw = PaneUi.width(tr, name, 0.7f, true);
		PaneUi.text(c, tr, name, x + (w - tw) / 2f, y + h / 2f - 3.2f, PaneUi.TEXT, 0.7f, true, false);
	}

	private static void armor(DrawContext c, TextRenderer tr, MinecraftClient mc, float x, float y, float w,
			float h) {
		PaneUi.rrect(c, x, y, w, h, 4f, BOX);
		for (int i = 0; i < SLOTS.length; i++) {
			float ry = y + 1f + i * 18f;
			ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(SLOTS[i]);
			String left = "-";
			int color = PaneUi.TEXT_FAINT;
			if (!stack.isEmpty()) {
				c.getMatrices().pushMatrix();
				c.getMatrices().translate(x + 3f, ry + 1f);
				c.drawItem(stack, 0, 0);
				c.getMatrices().popMatrix();
				if (stack.isDamageable()) {
					int rest = stack.getMaxDamage() - stack.getDamage();
					float part = rest / (float) Math.max(1, stack.getMaxDamage());
					left = rest + "";
					color = part > 0.5f ? PaneUi.GREEN : (part > 0.2f ? PaneUi.YELLOW : PaneUi.RED);
				} else {
					left = stack.getCount() + "";
					color = PaneUi.TEXT;
				}
			} else if (mc.player == null) {
				PaneUi.rrect(c, x + 4f, ry + 2f, 14f, 14f, 3f, 0x30FFFFFF);
				left = "100";
				color = PaneUi.GREEN;
			}
			PaneUi.text(c, tr, left, x + 23f, ry + 5f, color, 0.75f, true, false);
		}
	}
}
