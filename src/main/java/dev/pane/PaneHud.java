package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.component.DataComponentTypes;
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

public final class PaneHud {
	enum Mod {
		FPS("FPS", true, 0f, 0f, "Badge", "Text", "Vanilla"),
		COORDS("Coordinates", true, 0f, 0.09f, "Card", "Line", "Vanilla"),
		PING("Ping", false, 0f, 0.3f, "Badge", "Text", "Vanilla"),
		CPS("CPS", false, 0f, 0.39f, "Badge", "Text", "Vanilla"),
		KEYS("Keystrokes", false, 1f, 0.45f, "Glass", "Outline", "Vanilla"),
		ARMOR("Armor", false, 1f, 1f, "Vertical", "Horizontal", "Vanilla"),
		EFFECTS("Effects", false, 1f, 0f, "Cards", "Icons", "Text", "Vanilla"),
		ARROWS("Arrows", false, 0f, 1f, "Icon", "Text", "Vanilla"),
		TOTEMS("Totems", false, 0.08f, 1f, "Icon", "Text", "Vanilla");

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

	record Effect(String id, String name, Identifier icon, int color, int seconds, float part) {
	}

	/** The longest duration seen per effect, so its bar knows how full it is. */
	private static final Map<String, Integer> LONGEST = new HashMap<>();

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static final int BOX = 0x8C0E1016;
	static final String[] COLOR_NAMES = {"White", "Theme", "Yellow", "Green", "Red", "Aqua", "Pink"};
	static final int[] COLORS = {0xFFF2F4FA, 0, 0xFFE0B04A, 0xFF7DB45C, 0xFFCF4E45, 0xFF22D3EE,
		0xFFF472B6};

	/** Average time the HUD takes per frame, in milliseconds; shown in the editor. */
	static float cost;
	/** Where the red armor marker comes from, so it stays on screen: from the right, and from below. */
	private static boolean markRight;
	private static boolean markBelow;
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

	static float width(Mod mod) {
		return baseWidth(mod) * scale(mod);
	}

	static float height(Mod mod) {
		return baseHeight(mod) * scale(mod);
	}

	static int style(Mod mod) {
		return Math.floorMod(state(mod).style, mod.styles.length);
	}

	static boolean vanilla(Mod mod) {
		return style(mod) == mod.styles.length - 1;
	}

	static int ink() {
		return ink;
	}

	static boolean boxed() {
		return boxed;
	}

	private static float baseWidth(Mod mod) {
		int style = style(mod);
		if (vanilla(mod)) {
			return PaneClassic.width(mod);
		}
		return switch (mod) {
			case FPS, PING -> style == 0 ? 66f : 52f;
			case CPS -> style == 0 ? 78f : 62f;
			case COORDS -> style == 0 ? 104f : 118f;
			case KEYS -> 62f;
			case ARMOR -> armorWidth(style);
			case EFFECTS -> style == 0 ? 118f : style == 1 ? Math.max(1, effects().size()) * 28f - 2f : 112f;
			case ARROWS, TOTEMS -> style == 0 ? 46f : 62f;
		};
	}

	private static float baseHeight(Mod mod) {
		PaneConfig.Hud s = state(mod);
		int style = style(mod);
		if (vanilla(mod)) {
			return PaneClassic.height(mod);
		}
		return switch (mod) {
			case FPS, PING, CPS -> style == 0 ? 18f : 15f;
			case COORDS -> (style == 0 ? 37f : 15f) + (s.facing ? 11f : 0f) + (s.biome ? 11f : 0f);
			case KEYS -> 72f;
			case ARMOR -> style == 0 ? armorSlots().size() * 18f + 2f : 20f + (s.numbers ? 9f : 0f) + (s.bar ? 5f : 0f);
			case EFFECTS -> style == 0 ? Math.max(1, effects().size()) * 26f - 2f
				: style == 1 ? 23f + (s.timer ? 9f : 0f) + (s.bar ? 5f : 0f)
				: Math.max(1, effects().size()) * 13f + 4f;
			case ARROWS, TOTEMS -> style == 0 ? 20f : 15f;
		};
	}

	/** While one HUD frame is drawn the effects are read once and shared. */
	private static boolean inFrame;
	private static List<Effect> frameEffects;

	static List<Effect> effects() {
		if (inFrame && frameEffects != null) {
			return frameEffects;
		}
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
		if (inFrame) {
			frameEffects = out;
		}
		return out;
	}

	private static boolean visible(Mod mod) {
		PaneConfig.Hud s = state(mod);
		return s.on && (!s.hold || PaneBinds.held("hud." + mod.name()));
	}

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
		inFrame = true;
		frameEffects = null;
		for (Mod mod : Mod.values()) {
			PaneConfig.Hud s = state(mod);
			if (visible(mod) && (mod != Mod.EFFECTS || !effects().isEmpty())) {
				draw(c, mod, s.x * (sw - width(mod)), s.y * (sh - height(mod)));
			}
		}
		inFrame = false;
		frameEffects = null;
		PaneWarnings.render(c);
		PaneWarnings.markers(c, visible(Mod.ARMOR));
		PaneWarnings.flight(c);
		PaneWarnings.effectFlight(c);
		if (PaneEditorWorld.active() && mc.currentScreen == null) {
			String hint = !PaneBinds.get("editor").isUnbound()
				? PaneBinds.keyName("editor") + ": back to the HUD editor" : "Esc, then HUD editor to go back";
			float hw = PaneUi.width(mc.textRenderer, hint, 0.8f, false) + 16f;
			PaneUi.rrect(c, (sw - hw) / 2f, 24f, hw, 15f, 7.5f, 0xC0151821);
			PaneUi.text(c, mc.textRenderer, hint, (sw - hw) / 2f + 8f, 28f, PaneUi.TEXT, 0.8f, false, false);
		}
		PaneUi.px = oldPx;
		PaneUi.alpha = oldAlpha;
		cost += ((System.nanoTime() - started) / 1_000_000f - cost) * 0.02f;
	}

	static void icon(DrawContext c, Mod mod, float cx, float cy, int color) {
		PaneUi.vector(c, "m_" + mod.name().toLowerCase(java.util.Locale.ROOT), cx, cy, 11f, color);
	}

	static void draw(DrawContext c, Mod mod, float x, float y) {
		PaneConfig.Hud s = state(mod);
		float scale = scale(mod);
		boxed = s.background;
		int color = Math.floorMod(s.color, COLORS.length);
		ink = color == 1 ? PaneUi.accent() : COLORS[color];
		float oldPx = PaneUi.px;
		markRight = x + width(mod) / 2f < c.getScaledWindowWidth() / 2f;
		markBelow = y < 14f;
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
		if (vanilla(mod)) {
			PaneClassic.draw(c, mod, w, h);
			return;
		}
		switch (mod) {
			case FPS -> {
				int fps = mc.getCurrentFps();
				stat(c, tr, mod, w, fps + "", "FPS", fps >= 60 ? PaneUi.accent() : fps >= 30 ? PaneUi.YELLOW : PaneUi.RED);
			}
			case PING -> {
				int latency = PanePing.get();
				stat(c, tr, mod, w, PanePing.text(), "ms",
					latency < 100 ? PaneUi.GREEN : latency < 200 ? PaneUi.YELLOW : PaneUi.RED);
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
			case ARROWS -> count(c, tr, mc, w, h, style, false);
			case TOTEMS -> count(c, tr, mc, w, h, style, true);
		}
	}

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

	static void sprite(DrawContext c, Identifier icon, float x, float y, int size) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		PaneRender.plainEffectIcon = true;
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, icon, 0, 0, size, size);
		PaneRender.plainEffectIcon = false;
		c.getMatrices().popMatrix();
	}

	private static void potions(DrawContext c, TextRenderer tr, float w, float h, int style) {
		PaneConfig.Hud s = state(Mod.EFFECTS);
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
			int timeColor = ending ? PaneUi.fade(PaneUi.RED, pulse) : style == 1 ? ink : PaneUi.TEXT_DIM;
			float tw = s.timer ? PaneUi.width(tr, time, 0.75f, true) : 0f;
			int tile = PaneRender.lerp(0xFF1A1D26, e.color(), 0.35f);
			if (style == 0) {
				float y = i * 26f;
				if (boxed) {
					PaneUi.rrect(c, 0f, y, w, 24f, 6f, BOX);
				}
				PaneUi.rrect(c, 2f, y + 2f, 20f, 20f, 5f, tile);
				sprite(c, e.icon(), 4f, y + 4f, 16);
				PaneWarnings.effectTarget(c, e.icon(), 2f, y + 2f, 22f, y + 22f);
				// without a bar the text sits in the middle of the card
				float ty = s.bar ? y + 5f : y + 9f;
				String name = e.name();
				while (name.length() > 3 && PaneUi.width(tr, name, 0.75f, true) > w - tw - 36f) {
					name = name.substring(0, name.length() - 1);
				}
				text(c, tr, name, 27f, ty, ink, 0.75f, true);
				if (s.timer) {
					text(c, tr, time, w - 5f - tw, ty, timeColor, 0.75f, true);
				}
				if (s.bar) {
					PaneUi.rrect(c, 27f, y + 17f, w - 32f, 2.5f, 1.2f, 0x30FFFFFF);
					PaneUi.rrect(c, 27f, y + 17f, Math.max(2.5f, (w - 32f) * e.part()), 2.5f, 1.2f, e.color());
				}
			} else if (style == 1) {
				// tile, then the time, then the bar: each on its own line
				float x = i * 28f;
				if (boxed) {
					PaneUi.rrect(c, x, 0f, 26f, h, 6f, BOX);
				}
				PaneUi.rrect(c, x + 3f, 1.5f, 20f, 20f, 5f, tile);
				sprite(c, e.icon(), x + 5f, 3.5f, 16);
				PaneWarnings.effectTarget(c, e.icon(), x + 3f, 1.5f, x + 23f, 21.5f);
				if (s.timer) {
					text(c, tr, time, x + 13f - tw / 2f, 24f, timeColor, 0.75f, true);
				}
				if (s.bar) {
					float by = s.timer ? 33f : 24f;
					PaneUi.rrect(c, x + 3f, by, 20f, 2.5f, 1.2f, 0x30FFFFFF);
					PaneUi.rrect(c, x + 3f, by, Math.max(2.5f, 20f * e.part()), 2.5f, 1.2f, e.color());
				}
			} else {
				float y = 5f + i * 13f;
				String name = e.name();
				while (name.length() > 3 && PaneUi.width(tr, name, 0.75f, false) > w - tw - 14f) {
					name = name.substring(0, name.length() - 1);
				}
				text(c, tr, name, 5f, y, ink, 0.75f, false);
				PaneWarnings.effectTarget(c, e.icon(), 0f, y + 1f, w + 1f, y + 9f);
				if (s.timer) {
					text(c, tr, time, w - 5f - tw, y, timeColor, 0.75f, true);
				}
			}
		}
	}

	private static void count(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h, int style,
			boolean totem) {
		int amount = 0;
		if (mc.player != null) {
			var inv = mc.player.getInventory();
			for (int i = 0; i < inv.size(); i++) {
				ItemStack stack = inv.getStack(i);
				if (totem ? stack.isOf(Items.TOTEM_OF_UNDYING)
						: stack.isOf(Items.ARROW) || stack.isOf(Items.SPECTRAL_ARROW) || stack.isOf(Items.TIPPED_ARROW)) {
					amount += stack.getCount();
				}
			}
		}
		if (style == 1) {
			label(c, tr, w, amount + "", totem ? "totems" : "arrows");
			return;
		}
		box(c, w, h);
		if (mc.world != null) {
			c.drawItem(new ItemStack(totem ? Items.TOTEM_OF_UNDYING : Items.ARROW), 3, 2);
		} else {
			icon(c, totem ? Mod.TOTEMS : Mod.ARROWS, 11f, 10f, ink);
		}
		text(c, tr, amount + "", 23f, 6f, ink, 0.85f, true);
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

	/** What one armor or hand slot shows: a value, its colour and how full the bar is (below 0: empty). */
	private record Gear(ItemStack stack, String value, int color, float part) {
	}

	private static Gear gear(EquipmentSlot slot) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(slot);
		if (stack.isEmpty()) {
			return new Gear(stack, "-", PaneUi.TEXT_FAINT, -1f);
		}
		// an unbreakable item is not "damageable", but it did have durability
		if (stack.contains(DataComponentTypes.UNBREAKABLE) && stack.contains(DataComponentTypes.MAX_DAMAGE)) {
			return new Gear(stack, "Unbreakable", PaneUi.GREEN, 1f);
		}
		if (stack.isDamageable()) {
			int rest = stack.getMaxDamage() - stack.getDamage();
			float part = rest / (float) Math.max(1, stack.getMaxDamage());
			return new Gear(stack, rest + "", part > 0.5f ? PaneUi.GREEN : (part > 0.2f ? PaneUi.YELLOW : PaneUi.RED),
				part);
		}
		// no durability: how full the stack in this slot is
		return new Gear(stack, stack.getCount() + "", ink,
			Math.min(1f, stack.getCount() / (float) Math.max(1, stack.getMaxCount())));
	}

	/** The slots the armor mod shows; empty ones stay unless that is switched off. */
	static List<EquipmentSlot> armorSlots() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<EquipmentSlot> out = new ArrayList<>();
		boolean hide = state(Mod.ARMOR).hideEmpty;
		for (EquipmentSlot slot : SLOTS) {
			if (!hide || mc.player != null && !mc.player.getEquippedStack(slot).isEmpty()) {
				out.add(slot);
			}
		}
		// never nothing at all: the HUD editor needs something to drag
		return out.isEmpty() ? List.of(SLOTS) : out;
	}

	/** The outline vanilla shows in an empty slot of this kind. */
	static void placeholder(DrawContext c, EquipmentSlot slot, int x, int y) {
		String name = switch (slot) {
			case HEAD -> "helmet";
			case CHEST -> "chestplate";
			case LEGS -> "leggings";
			case FEET -> "boots";
			case OFFHAND -> "shield";
			default -> "sword";
		};
		if (!vanilla(Mod.ARMOR)) {
			PaneUi.vector(c, "slot_" + name, x + 8f, y + 8f, 15f, 0x80DCE2F5);
			return;
		}
		PaneCompat.rawSprites = true;
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla("container/slot/" + name), x, y, 16, 16);
		PaneCompat.rawSprites = false;
	}

	private static float cell(TextRenderer tr, Gear gear) {
		return state(Mod.ARMOR).numbers ? Math.max(22f, PaneUi.width(tr, gear.value(), 0.65f, true) + 4f) : 22f;
	}

	private static float armorWidth(int style) {
		PaneConfig.Hud s = state(Mod.ARMOR);
		TextRenderer tr = MinecraftClient.getInstance().textRenderer;
		if (style == 1) {
			float sum = 2f;
			for (EquipmentSlot slot : armorSlots()) {
				sum += cell(tr, gear(slot));
			}
			return sum;
		}
		if (!s.numbers) {
			return s.bar ? 56f : 22f;
		}
		float widest = 0f;
		for (EquipmentSlot slot : armorSlots()) {
			widest = Math.max(widest, PaneUi.width(tr, gear(slot).value(), 0.7f, true));
		}
		return Math.max(s.bar ? 56f : 22f, 27f + widest);
	}

	private static void armorBar(DrawContext c, Gear gear, float x, float y, float w) {
		PaneUi.rrect(c, x, y, w, 3f, 1.5f, 0x30FFFFFF);
		if (gear.part() >= 0f) {
			PaneUi.rrect(c, x, y, Math.max(3f, w * gear.part()), 3f, 1.5f, gear.color());
		}
	}

	private static void armor(DrawContext c, TextRenderer tr, MinecraftClient mc, float w, float h, int style) {
		PaneConfig.Hud s = state(Mod.ARMOR);
		box(c, w, h);
		float left = 1f;
		List<EquipmentSlot> slots = armorSlots();
		for (int i = 0; i < slots.size(); i++) {
			EquipmentSlot slot = slots.get(i);
			Gear gear = gear(slot);
			ItemStack stack = gear.stack();
			boolean row = style == 1;
			float cell = row ? cell(tr, gear) : 0f;
			int ix = row ? Math.round(left + (cell - 16f) / 2f) : 3;
			int iy = row ? 2 : 2 + i * 18;
			left += cell;
			boolean hand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
			boolean low = !stack.isEmpty() && PaneWarnings.marked(stack, hand);
			if (low) {
				PaneWarnings.halo(c, ix + 8f, iy + 8f);
			}
			if (!stack.isEmpty()) {
				c.drawItem(stack, ix, iy);
			} else {
				placeholder(c, slot, ix, iy);
			}
			if (row) {
				float ty = 20f;
				if (s.numbers) {
					float tw = PaneUi.width(tr, gear.value(), 0.65f, true);
					text(c, tr, gear.value(), ix + 8f - tw / 2f, ty, gear.color(), 0.65f, true);
					ty += 9f;
				}
				if (s.bar) {
					armorBar(c, gear, ix, ty, 16f);
				}
			} else {
				if (s.bar) {
					armorBar(c, gear, 23f, s.numbers ? iy + 10f : iy + 6.5f, w - 27f);
				}
				if (s.numbers) {
					text(c, tr, gear.value(), 23f, s.bar ? iy + 1.5f : iy + 5f, gear.color(), 0.7f, true);
				}
			}
			PaneWarnings.target(c, slot, ix + 14f, iy + 2f);
			if (low && !PaneWarnings.inFlight(slot)) {
				PaneWarnings.badge(c, ix + 14f, iy + 2f, 4f, false);
			}
		}
	}
}
