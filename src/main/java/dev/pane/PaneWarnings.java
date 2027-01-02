package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.ApplyEffectsConsumeEffect;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Short warnings at the top of the screen: armor nearly broken, out of totems, an effect running out. */
public final class PaneWarnings {
	private record Warning(String text, String icon, long at) {
	}

	private static final long SHOW_MS = 3500L;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};
	private static final List<Warning> SHOWN = new ArrayList<>();
	private static final Set<EquipmentSlot> BROKEN = new HashSet<>();
	/** Effects that lasted long enough to be worth a warning, and whether they got one. */
	private static final Map<String, Boolean> EFFECTS = new HashMap<>();
	private enum Source {
		POTION, FOOD, TOTEM, OTHER
	}

	/** Where an effect came from; item is the food it came from, or null. */
	private record Origin(Source source, String item) {
	}

	private record Expected(Origin origin, int ticks) {
	}

	/** Effects that something you just used can give, with the ticks left to wait for them. */
	private static final Map<String, Expected> EXPECTED = new HashMap<>();
	/** Last seen duration and strength per effect, to notice a new or renewed one. */
	private static final Map<String, int[]> LAST = new HashMap<>();
	private static final Map<String, Origin> ORIGIN = new HashMap<>();
	/** Ticks since an effect was last given. */
	private static final Map<String, Integer> SINCE = new HashMap<>();
	/** The low item each hand was warned about, and when each item was last warned about. */
	private static final Map<EquipmentSlot, String> HAND_LOW = new HashMap<>();
	private static final Map<String, Long> HAND_WARNED = new HashMap<>();
	private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static ItemStack[] held = {ItemStack.EMPTY, ItemStack.EMPTY};
	/** Ticks after a world change in which missing effects are not forgotten yet. */
	private static int settle;
	private static int totems;
	/** Ticks in which new totem effects are still expected after the server said a totem was used. */
	private static int totemTicks;
	private static final Set<String> TOTEM_EFFECTS = Set.of("minecraft:regeneration", "minecraft:absorption",
		"minecraft:fire_resistance");
	private static Object world;
	static final String[] TONES = {"Alarm", "Chime", "Beep", "Deep"};
	private static final SoundEvent[] SOUNDS = {sound("alert"), sound("alert_chime"), sound("alert_beep"),
		sound("alert_deep")};
	static final String[] STYLES = {"Solid", "Glass", "Pulse", "Banner"};
	private static Identifier effectIcon;
	private static String effectName = "";
	private static int effectColor;
	private static long effectAt;
	/** 0 when the alarm has to sound on the next tick, -1 when quiet. */
	private static int alarm = -1;
	private static long exampleUntil;
	private static final int ALARM_RED = 0xFFC62F2A;
	private static final int MARK_RED = 0xFFFF3B30;

	private PaneWarnings() {
	}

	private static SoundEvent sound(String name) {
		return SoundEvent.of(Identifier.of("pane", name));
	}

	/** Called by the network handler when a totem saved you. */
	public static void totemUsed() {
		totemTicks = 20;
		// effects that were already picked up by a tick just before this
		for (String name : TOTEM_EFFECTS) {
			if (SINCE.getOrDefault(name, 100) <= 2) {
				ORIGIN.put(name, new Origin(Source.TOTEM, "totem"));
			}
		}
	}

	/** Plays the chosen alarm once, for the settings. */
	static void preview() {
		int tone = Math.floorMod(PaneConfig.get().warnTone, SOUNDS.length);
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(SOUNDS[tone], 1f, 0.6f));
	}

	static void example() {
		exampleUntil = System.currentTimeMillis() + SHOW_MS;
		add("Your boots are almost broken", "m_armor");
		fly(EquipmentSlot.FEET);
		flyEffect(Identifier.ofVanilla("mob_effect/fire_resistance"), "Fire Resistance", 0xFFFF9900);
	}

	private static void add(String text, String icon) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.warnPill) {
			SHOWN.removeIf(w -> w.text().equals(text));
			SHOWN.add(new Warning(text, icon, System.currentTimeMillis()));
			if (SHOWN.size() > 3) {
				SHOWN.remove(0);
			}
		}
		if (cfg.warnSound) {
			alarm = 0;
		}
	}

	private static void ring(MinecraftClient mc) {
		if (alarm < 0) {
			return;
		}
		preview();
		alarm = -1;
	}

	private static boolean nearlyBroken(ItemStack stack) {
		return stack.isDamageable() && stack.getMaxDamage() - stack.getDamage()
			<= Math.max(1, stack.getMaxDamage() * PaneConfig.get().warnArmorPercent / 100);
	}

	/** Whether this piece of gear should carry the red marker. Things in your hands always count. */
	static boolean marked(ItemStack stack, boolean inHand) {
		PaneConfig cfg = PaneConfig.get();
		return cfg.warnings && cfg.warnArmor && cfg.warnMarker && (inHand || chosen(stack)) && nearlyBroken(stack);
	}

	/** False for armor pieces that were switched off under "Customize armor items". */
	private static boolean chosen(ItemStack stack) {
		return !PaneConfig.get().warnArmorOff.contains(Registries.ITEM.getId(stack.getItem()).toString());
	}

	private static String id(StatusEffectInstance e) {
		return Registries.STATUS_EFFECT.getId(e.getEffectType().value()).toString();
	}

	private static void expect(StatusEffectInstance e, Origin origin, int ticks) {
		EXPECTED.put(id(e), new Expected(origin, ticks));
	}

	private static void potion(ItemStack potion, int ticks) {
		PotionContentsComponent contents = potion.get(DataComponentTypes.POTION_CONTENTS);
		if (contents != null) {
			for (StatusEffectInstance e : contents.getEffects()) {
				expect(e, new Origin(Source.POTION, null), ticks);
			}
		}
	}

	/** Golden apples, suspicious stew and other food that gives effects. */
	private static void food(ItemStack stack) {
		Origin origin = new Origin(Source.FOOD, stack.getName().getString());
		var consumable = stack.get(DataComponentTypes.CONSUMABLE);
		if (consumable != null) {
			for (var effect : consumable.onConsumeEffects()) {
				if (effect instanceof ApplyEffectsConsumeEffect apply) {
					apply.effects().forEach(e -> expect(e, origin, 40));
				}
			}
		}
		var stew = stack.get(DataComponentTypes.SUSPICIOUS_STEW_EFFECTS);
		if (stew != null) {
			stew.effects().forEach(e -> expect(e.createStatusEffectInstance(), origin, 40));
		}
	}

	/** Follows where every running effect came from. */
	private static void sources(MinecraftClient mc) {
		EXPECTED.replaceAll((name, x) -> new Expected(x.origin(), x.ticks() - 1));
		EXPECTED.values().removeIf(x -> x.ticks() <= 0);
		SINCE.replaceAll((name, ticks) -> ticks + 1);
		if (mc.player.isUsingItem()) {
			ItemStack using = mc.player.getActiveItem();
			if (using.isOf(Items.POTION)) {
				potion(using, 40);
			} else if (mc.player.getItemUseTimeLeft() <= 6) {
				food(using);
			}
		}
		Hand[] hands = {Hand.MAIN_HAND, Hand.OFF_HAND};
		for (int i = 0; i < hands.length; i++) {
			ItemStack now = mc.player.getStackInHand(hands[i]);
			ItemStack before = held[i];
			// thrown: the use key with it in hand, or it left your hand while no screen was open
			if (before.isOf(Items.SPLASH_POTION) || before.isOf(Items.LINGERING_POTION)) {
				if (mc.currentScreen == null && (mc.options.useKey.isPressed() || now.isEmpty())) {
					potion(before, before.isOf(Items.LINGERING_POTION) ? 200 : 60);
				}
			}
			held[i] = now.copy();
		}
		if (settle > 0) {
			settle--;
		}
		Set<String> present = new HashSet<>();
		for (StatusEffectInstance e : mc.player.getStatusEffects()) {
			String name = id(e);
			present.add(name);
			int[] before = LAST.put(name, new int[] {e.getDuration(), e.getAmplifier()});
			if (before == null || e.getDuration() > before[0] + 5 || e.getAmplifier() != before[1]) {
				SINCE.put(name, 0);
				Expected x = EXPECTED.get(name);
				if (totemTicks > 0 && TOTEM_EFFECTS.contains(name)) {
					ORIGIN.put(name, new Origin(Source.TOTEM, "totem"));
				} else if (x != null) {
					ORIGIN.put(name, x.origin());
				} else if (before != null || settle == 0) {
					ORIGIN.put(name, new Origin(Source.OTHER, null));
				}
			}
		}
		if (totemTicks > 0) {
			totemTicks--;
		}
		if (settle == 0) {
			LAST.keySet().retainAll(present);
			ORIGIN.keySet().retainAll(present);
			SINCE.keySet().retainAll(present);
		}
	}

	private static boolean wanted(PaneConfig cfg, String name, Origin origin) {
		if (cfg.warnEffectOff.contains(name)) {
			return false;
		}
		return switch (origin.source()) {
			case POTION -> cfg.warnFromPotion;
			case FOOD -> cfg.warnFromFood;
			case TOTEM -> cfg.warnFromTotem;
			case OTHER -> cfg.warnFromOther;
		};
	}

	/** Tools, shields and anything else with durability in your main or off hand. */
	private static void hands(MinecraftClient mc, PaneConfig cfg) {
		for (EquipmentSlot slot : HANDS) {
			ItemStack stack = mc.player.getEquippedStack(slot);
			if (!nearlyBroken(stack)) {
				HAND_LOW.remove(slot);
				continue;
			}
			String item = Registries.ITEM.getId(stack.getItem()).toString();
			if (cfg.warnArmor && !item.equals(HAND_LOW.put(slot, item))) {
				long now = System.currentTimeMillis();
				// switching back and forth does not sound the alarm every time
				if (now - HAND_WARNED.getOrDefault(item, 0L) > 30_000L) {
					HAND_WARNED.put(item, now);
					add(stack.getName().getString() + " is almost broken", "m_armor");
					fly(slot);
				}
			}
		}
	}

	/** A red glow that throbs behind the item. */
	static void halo(DrawContext c, float cx, float cy) {
		float beat = PaneAnim.enabled() ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 130.0) : 1f;
		PaneUi.rrect(c, cx - 9f - beat, cy - 9f - beat, 18f + 2f * beat, 18f + 2f * beat, 5f,
			PaneUi.fade(MARK_RED, 0.25f + 0.4f * beat));
	}

	/** Where each slot's badge sits on screen: x, y and the scale it is drawn at, and when that was seen. */
	private static final Map<EquipmentSlot, float[]> AT = new HashMap<>();
	private static final Map<EquipmentSlot, Long> SEEN = new HashMap<>();
	private static final long FLIGHT_MS = 1500L;
	private static EquipmentSlot flying;
	private static long flyAt;

	static void target(DrawContext c, EquipmentSlot slot, float x, float y) {
		var m = c.getMatrices();
		var at = m.transformPosition(x, y, new org.joml.Vector2f());
		AT.put(slot, new float[] {at.x, at.y, (float) Math.hypot(m.m00(), m.m01())});
		SEEN.put(slot, System.currentTimeMillis());
	}

	private static void fly(EquipmentSlot slot) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.warnFly && cfg.warnMarker) {
			flying = slot;
			flyAt = System.currentTimeMillis();
		}
	}

	static boolean inFlight(EquipmentSlot slot) {
		return flying == slot && System.currentTimeMillis() - flyAt < FLIGHT_MS;
	}

	/** A red dot with a white exclamation mark; pixel art for the Vanilla style. */
	static void badge(DrawContext c, float cx, float cy, float r, boolean pixel) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(cx, cy);
		if (pixel) {
			c.getMatrices().scale(r / 4.5f, r / 4.5f);
			c.getMatrices().translate(-4.5f, -4.5f);
			int[] inset = {3, 1, 1, 0, 0, 0, 1, 1, 3};
			for (int y = 0; y < 9; y++) {
				c.fill(inset[y], y, 9 - inset[y], y + 1, 0xFF3F0000);
			}
			for (int y = 1; y < 8; y++) {
				int in = inset[y] + 1;
				c.fill(in, y, 9 - in, y + 1, y < 3 ? 0xFFFF5555 : 0xFFD01818);
			}
			c.fill(4, 2, 5, 5, 0xFFFFFFFF);
			c.fill(4, 6, 5, 7, 0xFFFFFFFF);
		} else {
			PaneUi.disc(c, 0f, 0f, r, 0xFFFFFFFF);
			PaneUi.disc(c, 0f, 0f, r * 0.84f, MARK_RED);
			PaneUi.rrect(c, -r * 0.13f, -r * 0.55f, r * 0.26f, r * 0.68f, r * 0.13f, 0xFFFFFFFF);
			PaneUi.disc(c, 0f, r * 0.43f, r * 0.15f, 0xFFFFFFFF);
		}
		c.getMatrices().popMatrix();
	}

	/** The badge pops up large in the middle and then shoots to the item it is about. */
	static void flight(DrawContext c) {
		if (flying == null) {
			return;
		}
		long t = System.currentTimeMillis() - flyAt;
		if (t >= FLIGHT_MS) {
			flying = null;
			return;
		}
		int sw = c.getScaledWindowWidth();
		int sh = c.getScaledWindowHeight();
		boolean seen = System.currentTimeMillis() - SEEN.getOrDefault(flying, 0L) < 250L;
		float[] to = seen ? AT.get(flying) : new float[] {sw / 2f + 113f, sh - 17f, 1f};
		boolean pixel = PaneHud.vanilla(PaneHud.Mod.ARMOR);
		// about a third of what a totem takes up
		float big = Math.min(sw, sh) * 0.09f;
		float pop = PaneAnim.easeOutBack(PaneAnim.clamp01(t / 260f));
		float k = PaneAnim.clamp01((t - 850f) / (FLIGHT_MS - 850f));
		k = k * k * (3f - 2f * k);
		float cx = sw / 2f;
		float cy = sh * 0.4f;
		float shake = t > 260 && t < 850 ? (float) Math.sin(t / 35.0) * 2f * (1f - (t - 260) / 590f) : 0f;
		float x = cx + (to[0] - cx) * k + shake;
		float y = cy + (to[1] - cy) * k - (float) Math.sin(k * Math.PI) * 24f;
		float end = 4f * to[2];
		badge(c, x, y, big * pop + (end - big * pop) * k, pixel);
	}

	private static void flyEffect(Identifier icon, String name, int color) {
		if (PaneConfig.get().warnEffectFly && PaneAnim.enabled()) {
			effectIcon = icon;
			effectName = name;
			effectColor = color;
			effectAt = System.currentTimeMillis();
		}
	}

	/**
	 * An effect that is running out: its icon pops up with a ring that drains, then flies to the Effects HUD
	 * (or up into the warning when that mod is off).
	 */
	static void effectFlight(DrawContext c) {
		if (effectIcon == null) {
			return;
		}
		long t = System.currentTimeMillis() - effectAt;
		if (t >= 1900L) {
			effectIcon = null;
			return;
		}
		int sw = c.getScaledWindowWidth();
		int sh = c.getScaledWindowHeight();
		float toX = sw / 2f;
		float toY = sh * 0.16f + 9f;
		PaneConfig.Hud hud = PaneHud.state(PaneHud.Mod.EFFECTS);
		if (hud.on) {
			toX = hud.x * (sw - PaneHud.width(PaneHud.Mod.EFFECTS)) + 12f * PaneHud.scale(PaneHud.Mod.EFFECTS);
			toY = hud.y * (sh - PaneHud.height(PaneHud.Mod.EFFECTS)) + 12f * PaneHud.scale(PaneHud.Mod.EFFECTS);
		}
		float pop = PaneAnim.easeOutBack(PaneAnim.clamp01(t / 320f));
		float k = PaneAnim.clamp01((t - 1250f) / 650f);
		k = k * k * (3f - 2f * k);
		float x = sw / 2f + (toX - sw / 2f) * k;
		float y = sh * 0.3f + (toY - sh * 0.3f) * k - (float) Math.sin(k * Math.PI) * 30f;
		float r = Math.max(0.01f, 20f * pop * (1f - 0.65f * k));
		float alpha = PaneUi.alpha;
		PaneUi.alpha = 1f - PaneAnim.clamp01((k - 0.8f) / 0.2f);
		// two soft waves
		for (int i = 0; i < 2; i++) {
			float wave = PaneAnim.clamp01((t - i * 220f) / 700f);
			if (wave > 0f && wave < 1f) {
				PaneUi.circleRing(c, x, y, r + 16f * wave, 1.5f, PaneUi.fade(effectColor, 1f - wave));
			}
		}
		PaneUi.disc(c, x, y, r + 2f, 0xE0151821);
		int dots = 36;
		float left = 1f - PaneAnim.clamp01((t - 250f) / 1000f);
		for (int i = 0; i < dots; i++) {
			double a = -Math.PI / 2.0 + i * Math.PI * 2.0 / dots;
			PaneUi.disc(c, x + (float) Math.cos(a) * r, y + (float) Math.sin(a) * r, r * 0.075f,
				i < dots * left ? effectColor : 0x30FFFFFF);
		}
		int size = Math.max(1, Math.round(r * 1.1f));
		PaneHud.sprite(c, effectIcon, x - size / 2f, y - size / 2f, size);
		if (k < 0.2f) {
			var tr = MinecraftClient.getInstance().textRenderer;
			float w = PaneUi.width(tr, effectName, 0.8f, true);
			PaneUi.text(c, tr, effectName, x - w / 2f, y + r + 7f, PaneUi.fade(0xFFFFFFFF, pop * (1f - k * 5f)), 0.8f,
				true, true);
		}
		PaneUi.alpha = alpha;
	}

	/** Without the Armor HUD mod the nearly broken pieces are shown next to the hotbar. */
	static void markers(DrawContext c, boolean armorOnScreen) {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<ItemStack> low = new ArrayList<>();
		if (System.currentTimeMillis() < exampleUntil && PaneConfig.get().warnMarker) {
			low.add(new ItemStack(Items.DIAMOND_BOOTS));
		} else if (!armorOnScreen && mc.player != null) {
			for (EquipmentSlot slot : ARMOR) {
				ItemStack stack = mc.player.getEquippedStack(slot);
				if (marked(stack, false)) {
					low.add(stack);
				}
			}
			for (EquipmentSlot slot : HANDS) {
				ItemStack stack = mc.player.getEquippedStack(slot);
				if (marked(stack, true)) {
					low.add(stack);
				}
			}
		}
		float[] hotbar = PaneVanilla.offset(PaneVanilla.Part.HOTBAR);
		float x = c.getScaledWindowWidth() / 2f + 99f + hotbar[0] * c.getScaledWindowWidth();
		float y = c.getScaledWindowHeight() - 11f + hotbar[1] * c.getScaledWindowHeight();
		for (ItemStack stack : low) {
			halo(c, x + 8f, y);
			c.getMatrices().pushMatrix();
			c.getMatrices().translate(x, y - 8f);
			c.drawItem(stack, 0, 0);
			c.getMatrices().popMatrix();
			badge(c, x + 14f, y - 6f, 4.5f, PaneHud.vanilla(PaneHud.Mod.ARMOR));
			x += 22f;
		}
	}

	static void tick(MinecraftClient mc) {
		PaneConfig cfg = PaneConfig.get();
		ring(mc);
		if (mc.player == null || !mc.player.isAlive()) {
			EXPECTED.clear();
			LAST.clear();
			ORIGIN.clear();
			SINCE.clear();
		}
		if (mc.player == null || mc.world != world || !mc.player.isAlive()) {
			settle = 40;
			// a new world or a death: start over, without warning about what is gone
			world = mc.world;
			BROKEN.clear();
			HAND_LOW.clear();
			HAND_WARNED.clear();
			EFFECTS.clear();
			totems = 0;
			totemTicks = 0;
			return;
		}
		// tracked even while warnings are off, so switching them on knows what is running
		sources(mc);
		if (!cfg.enabled || !cfg.warnings) {
			return;
		}
		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = mc.player.getEquippedStack(slot);
			boolean low = nearlyBroken(stack);
			if (!low) {
				BROKEN.remove(slot);
			} else if (cfg.warnArmor && chosen(stack) && BROKEN.add(slot)) {
				add(stack.getName().getString() + " is almost broken", "m_armor");
				fly(slot);
			}
		}
		hands(mc, cfg);
		int now = 0;
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.size(); i++) {
			if (inv.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
				now += inv.getStack(i).getCount();
			}
		}
		if (now == 0 && totems > 0 && cfg.warnTotem) {
			add("No totems left", "m_totems");
		}
		totems = now;
		Set<String> present = new HashSet<>();
		for (StatusEffectInstance e : mc.player.getStatusEffects()) {
			String name = id(e);
			present.add(name);
			if (e.isInfinite() || e.isAmbient()) {
				continue;
			}
			if (e.getDuration() > (cfg.warnEffectSeconds + 5) * 20) {
				EFFECTS.put(name, false);
			} else if (e.getDuration() <= cfg.warnEffectSeconds * 20 && Boolean.FALSE.equals(EFFECTS.get(name))) {
				EFFECTS.put(name, true);
				Origin origin = ORIGIN.getOrDefault(name, new Origin(Source.OTHER, null));
				if (cfg.warnEffect && wanted(cfg, name, origin)) {
					String from = origin.item() == null ? "" : " (" + origin.item() + ")";
					add(e.getEffectType().value().getName().getString() + from + " ends in " + cfg.warnEffectSeconds
						+ " seconds", "m_effects");
					flyEffect(InGameHud.getEffectTexture(e.getEffectType()), e.getEffectType().value().getName()
						.getString(), 0xFF000000 | e.getEffectType().value().getColor());
				}
			}
		}
		EFFECTS.keySet().retainAll(present);
	}

	static void render(DrawContext c) {
		if (SHOWN.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		SHOWN.removeIf(w -> now - w.at() > SHOW_MS);
		var tr = MinecraftClient.getInstance().textRenderer;
		float y = c.getScaledWindowHeight() * 0.16f;
		float alpha = PaneUi.alpha;
		for (Warning w : SHOWN) {
			float age = now - w.at();
			float in = PaneAnim.enabled() ? PaneAnim.easeOut(PaneAnim.clamp01(age / 220f)) : 1f;
			PaneUi.alpha = in * PaneAnim.clamp01((SHOW_MS - age) / 300f);
			float width = PaneUi.width(tr, w.text(), 0.85f, true) + 32f;
			float x = (c.getScaledWindowWidth() - width) / 2f;
			float at = y - (1f - in) * 8f;
			int style = Math.floorMod(PaneConfig.get().warnStyle, STYLES.length);
			float beat = PaneAnim.enabled() ? 0.5f + 0.5f * (float) Math.sin(now / 140.0) : 1f;
			if (style == 0) {
				PaneUi.rrect(c, x, at, width, 18f, 6f, ALARM_RED);
			} else if (style == 1) {
				// dark glass with a red edge on the left and a bar that runs out with the message
				PaneUi.rrect(c, x, at, width, 18f, 6f, 0xE8151821);
				PaneUi.rrect(c, x + 3f, at + 3f, 2f, 12f, 1f, MARK_RED);
				PaneUi.rrect(c, x + 8f, at + 16f, (width - 16f) * (1f - age / SHOW_MS), 1f, 0.5f, MARK_RED);
			} else if (style == 2) {
				float grow = 2f * beat;
				PaneUi.rrect(c, x - grow, at - grow, width + 2f * grow, 18f + 2f * grow, 9f + grow,
					PaneUi.fade(MARK_RED, 0.35f * (1f - beat) + 0.1f));
				PaneUi.rrect(c, x, at, width, 18f, 9f, PaneRender.lerp(ALARM_RED, MARK_RED, beat));
				PaneUi.rrectBorder(c, x, at, width, 18f, 9f, 1f, 0x90FFFFFF);
			} else {
				// a band across the screen that fades out to both sides
				int sw = c.getScaledWindowWidth();
				float half = width / 2f + 90f * in;
				int steps = 24;
				for (int i = 0; i < steps; i++) {
					float from = sw / 2f - half + i * 2f * half / steps;
					float edge = 1f - Math.abs((i + 0.5f) / steps * 2f - 1f);
					PaneUi.rrect(c, from, at, 2f * half / steps, 18f, 0f,
						PaneUi.fade(ALARM_RED, Math.min(1f, edge * 2.2f)));
				}
			}
			float shake = PaneAnim.enabled() && age < 600f ? (float) Math.sin(age / 28f) * 1.6f * (1f - age / 600f) : 0f;
			PaneUi.vector(c, w.icon(), x + 13f + shake, at + 9f, 11f, 0xFFFFFFFF);
			PaneUi.text(c, tr, w.text(), x + 24f, at + 5f, 0xFFFFFFFF, 0.85f, true, false);
			y += 21f;
		}
		PaneUi.alpha = alpha;
	}
}
