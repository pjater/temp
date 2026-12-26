package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The HUD mods: what they are, how big they are and how they are drawn, in game and in the editor. */
public final class PaneHud {
	enum Mod {
		FPS("FPS", true, 0f, 0f, "Badge", "Text"),
		COORDS("Coordinates", true, 0f, 0.09f, "Card", "Line"),
		PING("Ping", false, 0f, 0.3f, "Badge", "Text"),
		CPS("CPS", false, 0f, 0.39f, "Badge", "Text"),
		KEYS("Keystrokes", false, 1f, 0.45f, "Glass", "Outline"),
		ARMOR("Armor", false, 1f, 1f, "Bars", "Numbers", "Row"),
		EFFECTS("Effects", false, 1f, 0f, "Cards", "Icons", "Text"),
		COUNT("Arrows/totems", false, 0f, 1f, "Stacked", "Row");

		final String label;
		final boolean startOn;
		final float startX;
		final float startY;
		final String[] styles;

		Mod(String label, boolean startOn, float startX, float startY, String... styles) {
			this.label = label;
			this.startOn = startOn;
			this.startX = startX;
			this.startY = startY;
			this.styles = styles;
		}
	}

	/** An effect as the HUD shows it; seconds below 0 means forever. */
	private record Effect(String id, String name, Identifier icon, int color, int seconds, float part) {
	}

	/** The longest duration seen per effect, so its bar knows how full it is. */
	private static final Map<String, Integer> LONGEST = new HashMap<>();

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

	static int style(Mod mod) {
		return Math.floorMod(state(mod).style, mod.styles.length);
	}

	private static float baseWidth(Mod mod) {
		int style = style(mod);
		return switch (mod) {
			case FPS, PING -> style == 0 ? 66f : 52f;
			case CPS -> style == 0 ? 78f : 62f;
			case COORDS -> style == 0 ? 104f : 118f;
			case KEYS -> 62f;
			case ARMOR -> style == 0 ? 56f : style == 1 ? 52f : SLOTS.length * 22f + 2f;
			case EFFECTS -> style == 0 ? 118f : style == 1 ? Math.max(1, effects().size()) * 24f + 2f : 112f;
			case COUNT -> style == 0 ? 46f : 86f;
		};
	}

	private static float baseHeight(Mod mod) {
		PaneConfig.Hud s = state(mod);
		int style = style(mod);
		return switch (mod) {
			case FPS, PING, CPS -> style == 0 ? 18f : 15f;
			case COORDS -> (style == 0 ? 37f : 15f) + (s.facing ? 11f : 0f) + (s.biome ? 11f : 0f);
			case KEYS -> 72f;
			case ARMOR -> style == 2 ? 30f : SLOTS.length * 18f + 2f;
			case EFFECTS -> style == 0 ? Math.max(1, effects().size()) * 26f - 2f
				: style == 1 ? 32f : Math.max(1, effects().size()) * 13f + 4f;
			case COUNT -> style == 0 ? 38f : 20f;
		};
	}

	/** The effects you have; in the HUD editor two examples when you have none. */
	private static List<Effect> effects() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<Effect> out = new ArrayList<>();
		if (mc.player != null) {
			for (StatusEffectInstance e : mc.player.getStatusEffects()) {
				String name = e.getEffectType().value().getName().getString();
				if (e.getAmplifier() > 0) {
					name += " " + (e.getAmplifier() + 1);
				}
				int ticks = e.isInfinite() ? -1 : e.getDuration();
				int longest = Math.max(ticks, LONGEST.getOrDefault(name, ticks));
				LONGEST.put(name, longest);
				out.add(new Effect(name, name, InGameHud.getEffectTexture(e.getEffectType()),
					0xFF000000 | e.getEffectType().value().getColor(), ticks < 0 ? -1 : ticks / 20,
					ticks < 0 || longest <= 0 ? 1f : ticks / (float) longest));
			}
			LONGEST.keySet().removeIf(id -> out.stream().noneMatch(e -> e.id().equals(id)));
		}
		if (out.isEmpty() && (mc.player == null || mc.currentScreen instanceof PaneHudEditor)) {
			out.add(new Effect("speed", "Speed 2", Identifier.ofVanilla("mob_effect/speed"), 0xFF33EBFF, 90, 0.75f));
			out.add(new Effect("strength", "Strength", Identifier.ofVanilla("mob_effect/strength"), 0xFFFF9A3C, 8,
				0.15f));
		}
		return out;
	}

	/** Whether a mod is on screen right now: switched on, and its key held when it asks for that. */
	private static boolean visible(Mod mod) {
		PaneConfig.Hud s = state(mod);
		return s.on && (!s.hold || PaneKeys.down(s.key));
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
			if (visible(mod) && (mod != Mod.EFFECTS || !effects().isEmpty())) {
				draw(c, mod, s.x * (sw - width(mod)), s.y * (sh - height(mod)));
			}
		}
		PaneUi.px = oldPx;
		PaneUi.alpha = oldAlpha;
		cost += ((System.nanoTime() - started) / 1_000_000f - cost) * 0.02f;
	}

	/** The small picture of a mod, centred on cx, cy and about 10 units wide. */
	static void icon(DrawContext c, Mod mod, float cx, float cy, int color) {
		switch (mod) {
			case FPS -> {
				PaneUi.rrectBorder(c, cx - 5f, cy - 4.5f, 10f, 7.5f, 2f, 1.2f * PaneUi.px, color);
				PaneUi.rrect(c, cx - 2.5f, cy + 4f, 5f, 1.2f, 0.6f, color);
				PaneUi.line(c, cx - 2.5f, cy + 0.5f, cx - 0.5f, cy - 2f, 1f, color);
				PaneUi.line(c, cx - 0.5f, cy - 2f, cx + 2.5f, cy - 0.5f, 1f, color);
			}
			case PING -> {
				for (int i = 0; i < 3; i++) {
					float h = 3f + i * 3f;
					PaneUi.rrect(c, cx - 4.5f + i * 3.4f, cy + 4.5f - h, 2.2f, h, 1f, color);
				}
			}
			case CPS -> {
				PaneUi.rrectBorder(c, cx - 3.5f, cy - 5f, 7f, 10f, 3.5f, 1.2f * PaneUi.px, color);
				PaneUi.rrect(c, cx - 0.6f, cy - 3.5f, 1.2f, 3f, 0.6f, color);
			}
			case COORDS -> {
				PaneUi.circleRing(c, cx, cy, 5f, 1.1f, color);
				PaneUi.line(c, cx - 2f, cy + 2f, cx + 2f, cy - 2f, 1.8f, color);
				PaneUi.disc(c, cx + 2f, cy - 2f, 1.3f, PaneUi.RED);
			}
			case KEYS -> {
				PaneUi.rrect(c, cx - 1.7f, cy - 5f, 3.4f, 4.4f, 1f, color);
				for (int i = -1; i <= 1; i++) {
					PaneUi.rrect(c, cx - 1.7f + i * 4f, cy + 0.2f, 3.4f, 4.4f, 1f, color);
				}
			}
			case ARMOR -> {
				PaneUi.rrect(c, cx - 4.5f, cy - 5f, 9f, 6f, 1.5f, color);
				PaneUi.line(c, cx - 3f, cy + 1f, cx, cy + 4.5f, 2.6f, color);
				PaneUi.line(c, cx, cy + 4.5f, cx + 3f, cy + 1f, 2.6f, color);
			}
			case EFFECTS -> {
				PaneUi.rrect(c, cx - 1.8f, cy - 5f, 3.6f, 4f, 0.8f, color);
				PaneUi.disc(c, cx, cy + 1.5f, 3.8f, color);
			}
			case COUNT -> {
				PaneUi.line(c, cx - 4f, cy + 4f, cx + 4f, cy - 4f, 1.4f, color);
				PaneUi.line(c, cx + 4f, cy - 4f, cx + 0.5f, cy - 4f, 1.4f, color);
				PaneUi.line(c, cx + 4f, cy - 4f, cx + 4f, cy - 0.5f, 1.4f, color);
				PaneUi.line(c, cx - 4f, cy + 4f, cx - 4f, cy + 1.5f, 1.4f, color);
				PaneUi.line(c, cx - 4f, cy + 4f, cx - 1.5f, cy + 4f, 1.4f, color);
			}
		}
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
		int style = style(mod);
		float x = 0f;
		float y = 0f;
		switch (mod) {
			case FPS -> {
				int fps = mc.getCurrentFps();
				stat(c, tr, mod, w, fps + "", "FPS", fps >= 60 ? PaneUi.accent() : fps >= 30 ? PaneUi.YELLOW : PaneUi.RED);
			}
			case PING -> {
				String ms = "0";
				int latency = 0;
				if (mc.player != null && mc.getNetworkHandler() != null) {
					PlayerListEntry me = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
					latency = me == null ? 0 : me.getLatency();
					ms = me == null ? "--" : latency + "";
				}
				stat(c, tr, mod, w, ms, "ms", latency < 100 ? PaneUi.GREEN : latency < 200 ? PaneUi.YELLOW : PaneUi.RED);
			}
			case COORDS -> coords(c, tr, mc, w, h);
			case CPS -> stat(c, tr, mod, w, PaneClient.cps(true) + " | " + PaneClient.cps(false), "CPS",
				PaneUi.accent());
			case KEYS -> {
				key(c, tr, mc.options.forwardKey, "W", x + 21f, y, 20f, 18f);
				key(c, tr, mc.options.leftKey, "A", x, y + 20f, 20f, 18f);
				key(c, tr, mc.options.backKey, "S", x + 21f, y + 20f, 20f, 18f);
				key(c, tr, mc.options.rightKey, "D", x + 42f, y + 20f, 20f, 18f);
				key(c, tr, mc.options.attackKey, "LMB", x, y + 40f, 30.5f, 18f);
				key(c, tr, mc.options.useKey, "RMB", x + 31.5f, y + 40f, 30.5f, 18f);
				key(c, tr, mc.options.jumpKey, "SPACE", x, y + 60f, 62f, 12f);
			}
			case ARMOR -> armor(c, tr, mc, w, h, style);
			case EFFECTS -> potions(c, tr, w, h, style);
			case COUNT -> counts(c, tr, mc, w, h, style);
		}
	}

	/** One number: as a badge with a coloured icon tile, or as plain text. */
	private static void stat(DrawContext c, TextRenderer tr, Mod mod, float w, String value, String unit, int tone) {
		if (style(mod) == 1) {
			label(c, tr, w, value, unit);
			return;
		}
		box(c, w, 18f);
		PaneUi.rrect(c, 2f, 2f, 14f, 14f, 3.5f, PaneUi.fade(tone, 0.28f));
		icon(c, mod, 9f, 9f, tone);
		float used = text(c, tr, value, 20f, 5f, ink, 0.9f, true);
		text(c, tr, unit, 20f + used + 3f, 5.9f, PaneUi.TEXT_DIM, 0.7f, false);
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
		int[] at = {0, 64, 0};
		String facing = "North (-Z)";
		String letter = "N";
		String biome = "Plains";
		if (mc.player != null && mc.world != null) {
			at = new int[] {(int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()),
				(int) Math.floor(mc.player.getZ())};
			facing = switch (mc.player.getHorizontalFacing()) {
				case NORTH -> "North (-Z)";
				case SOUTH -> "South (+Z)";
				case WEST -> "West (-X)";
				default -> "East (+X)";
			};
			letter = facing.substring(0, 1);
			biome = mc.world.getBiome(mc.player.getBlockPos()).getKey()
				.map(k -> Text.translatable(k.getValue().toTranslationKey("biome")).getString()).orElse("Unknown");
		}
		float y;
		if (style(Mod.COORDS) == 0) {
			String[] axis = {"X", "Y", "Z"};
			int[] tone = {PaneUi.RED, PaneUi.GREEN, PaneUi.accent()};
			for (int i = 0; i < 3; i++) {
				float ry = 3f + i * 11f;
				PaneUi.rrect(c, 3f, ry, 10f, 10f, 3f, PaneUi.fade(tone[i], 0.3f));
				text(c, tr, axis[i], 5.6f, ry + 2f, tone[i], 0.7f, true);
				text(c, tr, at[i] + "", 17f, ry + 1.5f, ink, 0.85f, true);
			}
			PaneUi.circleRing(c, w - 17f, 18f, 11f, 1.2f, PaneUi.fade(PaneUi.accent(), 0.8f));
			float lw = PaneUi.width(tr, letter, 1.1f, true);
			text(c, tr, letter, w - 17f - lw / 2f, 13f, ink, 1.1f, true);
			y = 36f;
		} else {
			String line = at[0] + "  " + at[1] + "  " + at[2];
			float vw = PaneUi.width(tr, line, 0.9f, true);
			text(c, tr, line, (w - vw) / 2f, 3.5f, ink, 0.9f, true);
			y = 14f;
		}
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

	private static String clock(int seconds) {
		return seconds < 0 ? "--" : seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}

	private static void sprite(DrawContext c, Identifier icon, float x, float y, int size) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, icon, 0, 0, size, size);
		c.getMatrices().popMatrix();
	}

	private static void potions(DrawContext c, TextRenderer tr, float w, float h, int style) {
		List<Effect> list = effects();
		if (style == 2) {
			box(c, w, h);
		}
		for (int i = 0; i < list.size(); i++) {
			Effect e = list.get(i);
			String time = clock(e.seconds());
			// the last ten seconds pulse red
			boolean ending = e.seconds() >= 0 && e.seconds() < 10;
			float pulse = ending ? 0.6f + 0.4f * (float) Math.abs(Math.sin(System.currentTimeMillis() / 220.0)) : 1f;
			int timeColor = ending ? PaneUi.fade(PaneUi.RED, pulse) : PaneUi.TEXT_DIM;
			float tw = PaneUi.width(tr, time, 0.75f, true);
			if (style == 0) {
				float y = i * 26f;
				if (boxed) {
					PaneUi.rrect(c, 0f, y, w, 24f, 6f, BOX);
				}
				PaneUi.rrect(c, 2f, y + 2f, 20f, 20f, 5f, PaneUi.fade(e.color(), 0.35f));
				sprite(c, e.icon(), 4f, y + 4f, 16);
				String name = e.name();
				while (name.length() > 3 && PaneUi.width(tr, name, 0.75f, true) > w - tw - 36f) {
					name = name.substring(0, name.length() - 1);
				}
				text(c, tr, name, 27f, y + 5f, ink, 0.75f, true);
				text(c, tr, time, w - 5f - tw, y + 5f, timeColor, 0.75f, true);
				PaneUi.rrect(c, 27f, y + 17f, w - 32f, 2.5f, 1.2f, 0x30FFFFFF);
				PaneUi.rrect(c, 27f, y + 17f, Math.max(2.5f, (w - 32f) * e.part()), 2.5f, 1.2f, e.color());
			} else if (style == 1) {
				float x = i * 24f;
				if (boxed) {
					PaneUi.rrect(c, x, 0f, 22f, 32f, 6f, BOX);
				}
				sprite(c, e.icon(), x + 3f, 3f, 16);
				text(c, tr, time, x + 11f - tw / 2f, 21f, timeColor, 0.75f, true);
				PaneUi.rrect(c, x + 3f, 28.5f, Math.max(2f, 16f * e.part()), 1.8f, 0.9f, e.color());
			} else {
				float y = 5f + i * 13f;
				String name = e.name();
				while (name.length() > 3 && PaneUi.width(tr, name, 0.75f, false) > w - tw - 14f) {
					name = name.substring(0, name.length() - 1);
				}
				text(c, tr, name, 5f, y, ink, 0.75f, false);
				text(c, tr, time, w - 5f - tw, y, timeColor, 0.75f, true);
			}
		}
	}

	private static void counts(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h, int style) {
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
		}
		int tx = style == 0 ? 3 : 45;
		int ty = style == 0 ? 20 : 2;
		if (mc.world != null) {
			c.drawItem(new ItemStack(Items.ARROW), 3, 2);
			c.drawItem(new ItemStack(Items.TOTEM_OF_UNDYING), tx, ty);
		}
		text(c, tr, arrows + "", 23f, 6f, ink, 0.85f, true);
		text(c, tr, totems + "", tx + 20f, ty + 4f, ink, 0.85f, true);
	}

	private static void key(DrawContext c, TextRenderer tr, KeyBinding binding, String name, float x, float y,
			float w, float h) {
		// the colour fades in and out instead of blinking
		float p = PaneAnim.approach(("hud.key." + name).intern(), binding.isPressed() ? 1f : 0f, 28f);
		if (style(Mod.KEYS) == 0) {
			if (boxed) {
				PaneUi.rrect(c, x, y, w, h, 4f, BOX);
			}
		} else {
			PaneUi.rrectBorder(c, x, y, w, h, 4f, PaneUi.px, PaneUi.fade(ink, 0.7f));
		}
		if (p > 0.01f) {
			PaneUi.rrect(c, x, y, w, h, 4f, PaneUi.fade(PaneUi.accent(), 0.85f * p));
		}
		float tw = PaneUi.width(tr, name, 0.7f, true);
		text(c, tr, name, x + (w - tw) / 2f, y + h / 2f - 3.2f, ink, 0.7f, true);
	}

	private static void armor(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h, int style) {
		box(c, w, h);
		for (int i = 0; i < SLOTS.length; i++) {
			float ix = style == 2 ? 3f + i * 22f : 3f;
			float iy = style == 2 ? 2f : 2f + i * 18f;
			ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(SLOTS[i]);
			String value = "-";
			int color = PaneUi.TEXT_FAINT;
			float part = -1f;
			if (!stack.isEmpty()) {
				c.getMatrices().pushMatrix();
				c.getMatrices().translate(ix, iy);
				c.drawItem(stack, 0, 0);
				c.getMatrices().popMatrix();
				if (stack.isDamageable()) {
					int rest = stack.getMaxDamage() - stack.getDamage();
					part = rest / (float) Math.max(1, stack.getMaxDamage());
					value = rest + "";
					color = part > 0.5f ? PaneUi.GREEN : (part > 0.2f ? PaneUi.YELLOW : PaneUi.RED);
				} else {
					value = stack.getCount() + "";
					color = ink;
				}
			} else {
				PaneUi.rrect(c, ix + 1f, iy + 1f, 14f, 14f, 3f, 0x24FFFFFF);
			}
			if (style == 0) {
				PaneUi.rrect(c, 23f, iy + 10f, 29f, 3f, 1.5f, 0x30FFFFFF);
				if (part >= 0f) {
					PaneUi.rrect(c, 23f, iy + 10f, Math.max(3f, 29f * part), 3f, 1.5f, color);
				}
				text(c, tr, value, 23f, iy + 1.5f, color, 0.7f, true);
			} else if (style == 1) {
				text(c, tr, value, 23f, iy + 4f, color, 0.75f, true);
			} else {
				float tw = PaneUi.width(tr, value, 0.65f, true);
				text(c, tr, value, ix + 8f - tw / 2f, 20f, color, 0.65f, true);
			}
		}
	}
}
