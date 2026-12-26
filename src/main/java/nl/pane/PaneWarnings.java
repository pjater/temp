package nl.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;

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
	private static int totems;
	private static Object world;

	private PaneWarnings() {
	}

	static void example() {
		add("Your helmet is almost broken", "m_armor");
	}

	private static void add(String text, String icon) {
		SHOWN.removeIf(w -> w.text().equals(text));
		SHOWN.add(new Warning(text, icon, System.currentTimeMillis()));
		if (SHOWN.size() > 3) {
			SHOWN.remove(0);
		}
		if (PaneConfig.get().warnSound) {
			MinecraftClient.getInstance().getSoundManager()
				.play(PositionedSoundInstance.ui(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.2f, 0.35f));
		}
	}

	static void tick(MinecraftClient mc) {
		PaneConfig cfg = PaneConfig.get();
		if (mc.player == null || mc.world != world || !mc.player.isAlive()) {
			// a new world or a death: start over, without warning about what is gone
			world = mc.world;
			BROKEN.clear();
			EFFECTS.clear();
			totems = 0;
			return;
		}
		if (!cfg.enabled || !cfg.warnings) {
			return;
		}
		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = mc.player.getEquippedStack(slot);
			boolean low = stack.isDamageable()
				&& stack.getMaxDamage() - stack.getDamage() <= Math.max(1, stack.getMaxDamage() * cfg.warnArmorPercent / 100);
			if (!low) {
				BROKEN.remove(slot);
			} else if (BROKEN.add(slot) && cfg.warnArmor) {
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
				if (cfg.warnEffect) {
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
			float width = PaneUi.width(tr, w.text(), 0.85f, false) + 30f;
			float x = (c.getScaledWindowWidth() - width) / 2f;
			float at = y - (1f - in) * 8f;
			PaneUi.rrect(c, x, at, width, 18f, 9f, 0xE6151821);
			PaneUi.rrectBorder(c, x, at, width, 18f, 9f, PaneUi.px, PaneUi.YELLOW);
			PaneUi.vector(c, w.icon(), x + 12f, at + 9f, 11f, PaneUi.YELLOW);
			PaneUi.text(c, tr, w.text(), x + 22f, at + 5f, PaneUi.TEXT, 0.85f, false, false);
			y += 21f;
		}
		PaneUi.alpha = alpha;
	}
}
