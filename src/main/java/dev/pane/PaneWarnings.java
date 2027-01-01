package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Short warnings at the top of the screen: armor nearly broken, out of totems, an effect running out. */
final class PaneWarnings {
	private record Warning(String text, String icon, long at) {
	}

	private static final long SHOW_MS = 3500L;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};
	private static final List<Warning> SHOWN = new ArrayList<>();
	private static final Set<EquipmentSlot> BROKEN = new HashSet<>();
	/** Effects that lasted long enough to be worth a warning, and whether they got one. */
	private static final Map<String, Boolean> EFFECTS = new HashMap<>();
	/** Effects that a potion you just used can give, with the ticks left to wait for them. */
	private static final Map<String, Integer> BREWED = new HashMap<>();
	/** Last seen duration per effect, to notice a new or renewed one. */
	private static final Map<String, Integer> LAST = new HashMap<>();
	/** Running effects that came from your own potion. */
	private static final Set<String> FROM_POTION = new HashSet<>();
	private static ItemStack[] held = {ItemStack.EMPTY, ItemStack.EMPTY};
	/** Ticks after a world change in which missing effects are not forgotten yet. */
	private static int settle;
	private static int totems;
	private static Object world;
	/** Three beeps, high-low-high; counts the ticks while the alarm plays, -1 when quiet. */
	private static int alarm = -1;
	private static long exampleUntil;
	private static final int ALARM_RED = 0xFFC62F2A;
	private static final int MARK_RED = 0xFFFF3B30;

	private PaneWarnings() {
	}

	static void example() {
		exampleUntil = System.currentTimeMillis() + SHOW_MS;
		add("Your boots are almost broken", "m_armor");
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

	private static void sound(MinecraftClient mc) {
		if (alarm < 0) {
			return;
		}
		if (alarm % 4 == 0) {
			float pitch = alarm == 4 ? 1.05f : 1.6f;
			mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_BIT.value(), pitch, 0.7f));
		}
		alarm = alarm >= 8 ? -1 : alarm + 1;
	}

	/** Damageable and at or under the limit that was set. */
	private static boolean nearlyBroken(ItemStack stack) {
		return stack.isDamageable() && stack.getMaxDamage() - stack.getDamage()
			<= Math.max(1, stack.getMaxDamage() * PaneConfig.get().warnArmorPercent / 100);
	}

	/** Whether this piece of armor should carry the red marker. */
	static boolean marked(ItemStack stack) {
		PaneConfig cfg = PaneConfig.get();
		return cfg.warnings && cfg.warnArmor && cfg.warnMarker && chosen(stack) && nearlyBroken(stack);
	}

	/** False for armor pieces that were switched off under "Customize armor items". */
	private static boolean chosen(ItemStack stack) {
		return !PaneConfig.get().warnArmorOff.contains(Registries.ITEM.getId(stack.getItem()).toString());
	}

	/** Remembers which effects come from potions that you drink or throw yourself. */
	private static void potions(MinecraftClient mc) {
		BREWED.replaceAll((name, ticks) -> ticks - 1);
		BREWED.values().removeIf(ticks -> ticks <= 0);
		if (mc.player.isUsingItem() && mc.player.getActiveItem().isOf(Items.POTION)) {
			brew(mc.player.getActiveItem(), 40);
		}
		Hand[] hands = {Hand.MAIN_HAND, Hand.OFF_HAND};
		for (int i = 0; i < hands.length; i++) {
			ItemStack now = mc.player.getStackInHand(hands[i]);
			ItemStack before = held[i];
			// thrown: the use key with it in hand, or it left your hand while no screen was open
			if (before.isOf(Items.SPLASH_POTION) || before.isOf(Items.LINGERING_POTION)) {
				if (mc.currentScreen == null && (mc.options.useKey.isPressed() || now.isEmpty())) {
					brew(before, before.isOf(Items.LINGERING_POTION) ? 200 : 60);
				}
			}
			held[i] = now.copy();
		}
		if (settle > 0) {
			settle--;
		}
		Set<String> present = new HashSet<>();
		for (StatusEffectInstance e : mc.player.getStatusEffects()) {
			String name = e.getEffectType().value().getName().getString();
			present.add(name);
			Integer before = LAST.put(name, e.getDuration());
			if (before == null || e.getDuration() > before + 5) {
				if (BREWED.containsKey(name)) {
					FROM_POTION.add(name);
				} else if (before != null) {
					FROM_POTION.remove(name);
				}
			}
		}
		if (settle == 0) {
			LAST.keySet().retainAll(present);
			FROM_POTION.retainAll(present);
		}
	}

	private static void brew(ItemStack potion, int ticks) {
		PotionContentsComponent contents = potion.get(DataComponentTypes.POTION_CONTENTS);
		if (contents != null) {
			for (StatusEffectInstance e : contents.getEffects()) {
				BREWED.put(e.getEffectType().value().getName().getString(), ticks);
			}
		}
	}

	/** A red glow that throbs behind the item. */
	static void halo(DrawContext c, float cx, float cy) {
		float beat = PaneAnim.enabled() ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 130.0) : 1f;
		PaneUi.rrect(c, cx - 9f - beat, cy - 9f - beat, 18f + 2f * beat, 18f + 2f * beat, 5f,
			PaneUi.fade(MARK_RED, 0.25f + 0.4f * beat));
	}

	/** A red chevron that keeps jabbing at the item. (tx, ty) is its tip at rest, (dx, dy) the way it points. */
	static void arrow(DrawContext c, float tx, float ty, float dx, float dy) {
		float back = PaneAnim.enabled() ? 3f * (float) Math.abs(Math.sin(System.currentTimeMillis() / 170.0)) : 0f;
		float x = tx - dx * back;
		float y = ty - dy * back;
		float bx = x - dx * 4f;
		float by = y - dy * 4f;
		PaneUi.line(c, bx - dy * 4f, by + dx * 4f, x, y, 2f, MARK_RED);
		PaneUi.line(c, bx + dy * 4f, by - dx * 4f, x, y, 2f, MARK_RED);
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
				if (marked(stack)) {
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
			arrow(c, x + 8f, y - 11f, 0f, 1f);
			x += 22f;
		}
	}

	static void tick(MinecraftClient mc) {
		PaneConfig cfg = PaneConfig.get();
		sound(mc);
		if (mc.player == null || !mc.player.isAlive()) {
			BREWED.clear();
			LAST.clear();
			FROM_POTION.clear();
		}
		if (mc.player == null || mc.world != world || !mc.player.isAlive()) {
			settle = 40;
			// a new world or a death: start over, without warning about what is gone
			world = mc.world;
			BROKEN.clear();
			EFFECTS.clear();
			totems = 0;
			return;
		}
		// tracked even while warnings are off, so switching them on knows what is running
		potions(mc);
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
			}
		}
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
			String name = e.getEffectType().value().getName().getString();
			present.add(name);
			if (e.isInfinite() || e.isAmbient()) {
				continue;
			}
			if (e.getDuration() > (cfg.warnEffectSeconds + 5) * 20) {
				EFFECTS.put(name, false);
			} else if (e.getDuration() <= cfg.warnEffectSeconds * 20 && Boolean.FALSE.equals(EFFECTS.get(name))) {
				EFFECTS.put(name, true);
				if (cfg.warnEffect && (!cfg.warnPotionsOnly || FROM_POTION.contains(name))) {
					add(name + " ends in " + cfg.warnEffectSeconds + " seconds", "m_effects");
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
			// one solid red shape, no outlines
			PaneUi.rrect(c, x, at, width, 18f, 6f, ALARM_RED);
			float shake = PaneAnim.enabled() && age < 600f ? (float) Math.sin(age / 28f) * 1.6f * (1f - age / 600f) : 0f;
			PaneUi.vector(c, w.icon(), x + 13f + shake, at + 9f, 11f, 0xFFFFFFFF);
			PaneUi.text(c, tr, w.text(), x + 24f, at + 5f, 0xFFFFFFFF, 0.85f, true, false);
			y += 21f;
		}
		PaneUi.alpha = alpha;
	}
}
