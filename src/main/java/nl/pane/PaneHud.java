package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** The HUD mods: what they are, how big they are and how they are drawn, in game and in the editor. */
public final class PaneHud {
	enum Mod {
		FPS("FPS", true, 0f, 0f),
		COORDS("Coordinates", true, 0f, 0.09f),
		PING("Ping", false, 0f, 0.18f),
		CPS("CPS", false, 0f, 0.27f),
		KEYS("Keystrokes", false, 1f, 0.45f),
		ARMOR("Armor", false, 1f, 1f),
		EFFECTS("Effects", false, 1f, 0f),
		COUNT("Arrows/totems", false, 0f, 1f);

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
	static final String[] COLOR_NAMES = {"White", "Theme", "Yellow", "Green", "Red", "Aqua", "Pink"};
	private static final int[] COLORS = {0xFFF2F4FA, 0, 0xFFFACC15, 0xFF4ADE80, 0xFFF87171, 0xFF22D3EE,
		0xFFF472B6};

	/** Average time the HUD takes per frame, in milliseconds; shown in the editor. */
	static float cost;
	/** Set from the mod that is being drawn. */
	private static boolean boxed = true;
	private static int ink = 0xFFF2F4FA;

	private PaneHud() {
	}

	static PaneConfig.Hud state(Mod mod) {
		return PaneConfig.get().hud.computeIfAbsent(mod.name(),
			n -> new PaneConfig.Hud(mod.startOn, mod.startX, mod.startY));
	}

	static float scale(Mod mod) {
		return Math.max(0.5f, Math.min(2f, state(mod).scale));
	}

	/** Size on screen, with the chosen scale. */
	static float width(Mod mod) {
		return baseWidth(mod) * scale(mod);
	}

	static float height(Mod mod) {
		return baseHeight(mod) * scale(mod);
	}

	private static float baseWidth(Mod mod) {
		return switch (mod) {
			case FPS, PING -> 52f;
			case COORDS -> 118f;
			case CPS -> 62f;
			case KEYS -> 62f;
			case ARMOR -> 52f;
			case EFFECTS -> 112f;
			case COUNT -> 46f;
		};
	}

	private static float baseHeight(Mod mod) {
		PaneConfig.Hud s = state(mod);
		return switch (mod) {
			case FPS, PING, CPS -> 15f;
			case COORDS -> 15f + (s.facing ? 11f : 0f) + (s.biome ? 11f : 0f);
			case KEYS -> 72f;
			case ARMOR -> SLOTS.length * 18f + 2f;
			case EFFECTS -> Math.max(1, effects().size()) * 13f + 4f;
			case COUNT -> 38f;
		};
	}

	private static List<StatusEffectInstance> effects() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return mc.player == null ? List.of() : new ArrayList<>(mc.player.getStatusEffects());
	}

	/** Called at the end of the in-game HUD. */
	public static void render(DrawContext c) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!PaneConfig.get().enabled || mc.player == null || mc.options.hudHidden
				|| mc.getDebugHud().shouldShowDebugHud() || mc.currentScreen instanceof PaneHudEditor) {
			return;
		}
		long started = System.nanoTime();
		float oldPx = PaneUi.px;
		float oldAlpha = PaneUi.alpha;
		PaneUi.px = (float) mc.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		int sw = c.getScaledWindowWidth();
		int sh = c.getScaledWindowHeight();
		for (Mod mod : Mod.values()) {
			PaneConfig.Hud s = state(mod);
			if (s.on && (mod != Mod.EFFECTS || !effects().isEmpty())) {
				draw(c, mod, s.x * (sw - width(mod)), s.y * (sh - height(mod)));
			}
		}
		PaneUi.px = oldPx;
		PaneUi.alpha = oldAlpha;
		cost += ((System.nanoTime() - started) / 1_000_000f - cost) * 0.02f;
	}

	/** Draws one mod with its top left corner at x, y. Without a world it shows example values. */
	static void draw(DrawContext c, Mod mod, float x, float y) {
		PaneConfig.Hud s = state(mod);
		float scale = scale(mod);
		boxed = s.background;
		int color = Math.floorMod(s.color, COLORS.length);
		ink = color == 1 ? PaneUi.accent() : COLORS[color];
		float oldPx = PaneUi.px;
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(scale, scale);
		// shapes and text are rasterised for the scaled size, so they stay sharp
		PaneUi.px = oldPx * scale;
		content(c, mod, baseWidth(mod), baseHeight(mod));
		PaneUi.px = oldPx;
		c.getMatrices().popMatrix();
	}

	private static void content(DrawContext c, Mod mod, float w, float h) {
		MinecraftClient mc = MinecraftClient.getInstance();
		TextRenderer tr = mc.textRenderer;
		float x = 0f;
		float y = 0f;
		switch (mod) {
			case FPS -> label(c, tr, w, mc.getCurrentFps() + "", "FPS");
			case PING -> {
				String ms = "0";
				if (mc.player != null && mc.getNetworkHandler() != null) {
					PlayerListEntry me = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
					ms = me == null ? "--" : me.getLatency() + "";
				}
				label(c, tr, w, ms, "ms");
			}
			case COORDS -> coords(c, tr, mc, w, h);
			case CPS -> label(c, tr, w, PaneClient.cps(true) + " | " + PaneClient.cps(false), "CPS");
			case KEYS -> {
				key(c, tr, mc.options.forwardKey, "W", x + 21f, y, 20f, 18f);
				key(c, tr, mc.options.leftKey, "A", x, y + 20f, 20f, 18f);
				key(c, tr, mc.options.backKey, "S", x + 21f, y + 20f, 20f, 18f);
				key(c, tr, mc.options.rightKey, "D", x + 42f, y + 20f, 20f, 18f);
				key(c, tr, mc.options.attackKey, "LMB", x, y + 40f, 30.5f, 18f);
				key(c, tr, mc.options.useKey, "RMB", x + 31.5f, y + 40f, 30.5f, 18f);
				key(c, tr, mc.options.jumpKey, "SPACE", x, y + 60f, 62f, 12f);
			}
			case ARMOR -> armor(c, tr, mc, w, h);
			case EFFECTS -> potions(c, tr, w, h);
			case COUNT -> counts(c, tr, mc, w, h);
		}
	}

	private static void box(DrawContext c, float w, float h) {
		if (boxed) {
			PaneUi.rrect(c, 0f, 0f, w, h, 4f, BOX);
		}
	}

	/** Without a background the text gets a shadow, so it stays readable against the sky. */
	private static float text(DrawContext c, TextRenderer tr, String s, float x, float y, int color, float size,
			boolean bold) {
		return PaneUi.text(c, tr, s, x, y, color, size, bold, !boxed);
	}

	private static void label(DrawContext c, TextRenderer tr, float w, String value, String unit) {
		box(c, w, 15f);
		float vw = PaneUi.width(tr, value, 0.9f, true);
		float uw = PaneUi.width(tr, unit, 0.7f, false);
		float at = (w - vw - uw - 4f) / 2f;
		text(c, tr, value, at, 3.5f, ink, 0.9f, true);
		text(c, tr, unit, at + vw + 4f, 4.4f, PaneUi.TEXT_DIM, 0.7f, false);
	}

	private static void coords(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h) {
		PaneConfig.Hud s = state(Mod.COORDS);
		box(c, w, h);
		String at = "0  64  0";
		String facing = "North (-Z)";
		String biome = "Plains";
		if (mc.player != null && mc.world != null) {
			at = (int) Math.floor(mc.player.getX()) + "  " + (int) Math.floor(mc.player.getY()) + "  "
				+ (int) Math.floor(mc.player.getZ());
			facing = switch (mc.player.getHorizontalFacing()) {
				case NORTH -> "North (-Z)";
				case SOUTH -> "South (+Z)";
				case WEST -> "West (-X)";
				default -> "East (+X)";
			};
			biome = mc.world.getBiome(mc.player.getBlockPos()).getKey()
				.map(k -> Text.translatable(k.getValue().toTranslationKey("biome")).getString()).orElse("Unknown");
		}
		float vw = PaneUi.width(tr, at, 0.9f, true);
		text(c, tr, at, (w - vw) / 2f, 3.5f, ink, 0.9f, true);
		float y = 14f;
		if (s.facing) {
			float fw = PaneUi.width(tr, facing, 0.75f, false);
			text(c, tr, facing, (w - fw) / 2f, y, PaneUi.TEXT_DIM, 0.75f, false);
			y += 11f;
		}
		if (s.biome) {
			float bw = PaneUi.width(tr, biome, 0.75f, false);
			text(c, tr, biome, (w - bw) / 2f, y, PaneUi.TEXT_DIM, 0.75f, false);
		}
	}

	private static void potions(DrawContext c, TextRenderer tr, float w, float h) {
		box(c, w, h);
		List<StatusEffectInstance> list = effects();
		if (list.isEmpty()) {
			text(c, tr, "Speed II", 5f, 5f, ink, 0.75f, false);
			text(c, tr, "1:30", w - 5f - PaneUi.width(tr, "1:30", 0.75f, true), 5f, PaneUi.TEXT_DIM, 0.75f, true);
			return;
		}
		for (int i = 0; i < list.size(); i++) {
			StatusEffectInstance e = list.get(i);
			String name = e.getEffectType().value().getName().getString();
			if (e.getAmplifier() > 0) {
				name += " " + (e.getAmplifier() + 1);
			}
			int seconds = e.getDuration() / 20;
			String time = e.isInfinite() ? "--" : seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
			float tw = PaneUi.width(tr, time, 0.75f, true);
			while (name.length() > 3 && PaneUi.width(tr, name, 0.75f, false) > w - tw - 14f) {
				name = name.substring(0, name.length() - 1);
			}
			float y = 5f + i * 13f;
			text(c, tr, name, 5f, y, ink, 0.75f, false);
			// red in the last ten seconds
			text(c, tr, time, w - 5f - tw, y, !e.isInfinite() && seconds < 10 ? PaneUi.RED : PaneUi.TEXT_DIM, 0.75f,
				true);
		}
	}

	private static void counts(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h) {
		box(c, w, h);
		int arrows = 0;
		int totems = 0;
		if (mc.player != null) {
			var inv = mc.player.getInventory();
			for (int i = 0; i < inv.size(); i++) {
				ItemStack stack = inv.getStack(i);
				if (stack.isOf(Items.ARROW) || stack.isOf(Items.SPECTRAL_ARROW) || stack.isOf(Items.TIPPED_ARROW)) {
					arrows += stack.getCount();
				} else if (stack.isOf(Items.TOTEM_OF_UNDYING)) {
					totems += stack.getCount();
				}
			}
			c.drawItem(new ItemStack(Items.ARROW), 3, 2);
			c.drawItem(new ItemStack(Items.TOTEM_OF_UNDYING), 3, 20);
		} else {
			PaneUi.rrect(c, 4f, 3f, 14f, 14f, 3f, 0x30FFFFFF);
			PaneUi.rrect(c, 4f, 21f, 14f, 14f, 3f, 0x30FFFFFF);
		}
		text(c, tr, arrows + "", 23f, 6f, ink, 0.85f, true);
		text(c, tr, totems + "", 23f, 24f, ink, 0.85f, true);
	}

	private static void key(DrawContext c, TextRenderer tr, KeyBinding binding, String name, float x, float y,
			float w, float h) {
		boolean down = binding.isPressed();
		if (down || boxed) {
			PaneUi.rrect(c, x, y, w, h, 4f, down ? PaneUi.fade(PaneUi.accent(), 0.85f) : BOX);
		}
		float tw = PaneUi.width(tr, name, 0.7f, true);
		text(c, tr, name, x + (w - tw) / 2f, y + h / 2f - 3.2f, ink, 0.7f, true);
	}

	private static void armor(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h) {
		box(c, w, h);
		for (int i = 0; i < SLOTS.length; i++) {
			float ry = 1f + i * 18f;
			ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(SLOTS[i]);
			String left = "-";
			int color = PaneUi.TEXT_FAINT;
			if (!stack.isEmpty()) {
				c.getMatrices().pushMatrix();
				c.getMatrices().translate(3f, ry + 1f);
				c.drawItem(stack, 0, 0);
				c.getMatrices().popMatrix();
				if (stack.isDamageable()) {
					int rest = stack.getMaxDamage() - stack.getDamage();
					float part = rest / (float) Math.max(1, stack.getMaxDamage());
					left = rest + "";
					color = part > 0.5f ? PaneUi.GREEN : (part > 0.2f ? PaneUi.YELLOW : PaneUi.RED);
				} else {
					left = stack.getCount() + "";
					color = ink;
				}
			} else if (mc.player == null) {
				PaneUi.rrect(c, 4f, ry + 2f, 14f, 14f, 3f, 0x30FFFFFF);
				left = "100";
				color = PaneUi.GREEN;
			}
			text(c, tr, left, 23f, ry + 5f, color, 0.75f, true);
		}
	}
}
