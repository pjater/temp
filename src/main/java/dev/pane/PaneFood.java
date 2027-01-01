package dev.pane;

import dev.pane.mixin.HungerManagerAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.component.type.ConsumableComponents;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.ApplyEffectsConsumeEffect;
import net.minecraft.item.consume.ConsumeEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.rule.GameRules;

import java.util.Random;

/**
 * Food Info: saturation and exhaustion on the hunger bar, what the food in your hand gives back, and the health
 * that follows from it. It only reads and draws, so it works on every server.
 */
public final class PaneFood {
	private static final Random RANDOM = new Random();
	private static final int[] HEART_SHAKE = new int[1000];
	private static final int[] FOOD_SHAKE = new int[10];
	private static int shakeTick = -1;
	/** When the food in your hand started flashing; 0 is not flashing. */
	private static long flashFrom;

	private PaneFood() {
	}

	/** What is really known about you: singleplayer can ask its own server, a server only tells part. */
	private record Stats(int food, float saturation, float exhaustion, boolean regeneration) {
	}

	/** A food item with what it gives. */
	record Meal(FoodComponent food, ConsumableComponent consumable) {
		boolean rotten() {
			for (ConsumeEffect effect : consumable.onConsumeEffects()) {
				if (effect instanceof ApplyEffectsConsumeEffect apply) {
					for (StatusEffectInstance status : apply.effects()) {
						if (status.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL) {
							return true;
						}
					}
				}
			}
			return false;
		}
	}

	/** AppleSkin itself is installed: then it draws, and we do not draw a second time on top of it. */
	static boolean appleSkin() {
		return FabricLoader.getInstance().isModLoaded("appleskin");
	}

	static boolean on() {
		PaneConfig cfg = PaneConfig.get();
		return cfg.enabled && cfg.food && !appleSkin();
	}

	static Meal meal(ItemStack stack) {
		FoodComponent food = stack.get(DataComponentTypes.FOOD);
		if (food == null || !stack.contains(DataComponentTypes.CONSUMABLE)) {
			return null;
		}
		return new Meal(food, stack.getOrDefault(DataComponentTypes.CONSUMABLE, ConsumableComponents.FOOD));
	}

	static boolean shift() {
		Window window = MinecraftClient.getInstance().getWindow();
		return InputUtil.isKeyPressed(window, 340) || InputUtil.isKeyPressed(window, 344);
	}

	private static Stats stats(PlayerEntity player) {
		MinecraftClient mc = MinecraftClient.getInstance();
		HungerManager hunger = player.getHungerManager();
		boolean regeneration = true;
		MinecraftServer server = mc.getServer();
		if (server != null) {
			ServerPlayerEntity own = server.getPlayerManager().getPlayer(player.getUuid());
			if (own != null) {
				hunger = own.getHungerManager();
				regeneration = ((ServerWorld) own.getEntityWorld()).getGameRules()
					.getValue(GameRules.NATURAL_HEALTH_REGENERATION);
			}
		}
		// on a server the exhaustion stays unknown: it is never sent to the game
		return new Stats(hunger.getFoodLevel(), hunger.getSaturationLevel(),
			((HungerManagerAccessor) hunger).pane$exhaustion(), regeneration);
	}

	/** The food in your hand that you could eat right now. */
	private static Meal held(PlayerEntity player) {
		Meal main = meal(player.getMainHandStack());
		if (main != null && player.canConsume(main.food().canAlwaysEat())) {
			return main;
		}
		if (!PaneConfig.get().foodOffhand) {
			return null;
		}
		Meal off = meal(player.getOffHandStack());
		return off != null && player.canConsume(off.food().canAlwaysEat()) ? off : null;
	}

	private static int white(float alpha) {
		return (Math.round(PaneAnim.clamp01(alpha) * 255f) << 24) | 0xFFFFFF;
	}

	/** Slowly in and out, like AppleSkin: 1.6 seconds for one round. */
	private static float flash() {
		long now = System.currentTimeMillis();
		if (flashFrom == 0L) {
			flashFrom = now;
		}
		float step = ((now - flashFrom) % 1600L) / 1600f * 4f;
		float wave = step < 2f ? -0.5f + step : 1.5f - (step - 2f);
		return PaneAnim.clamp01(wave) * PaneAnim.clamp01(PaneConfig.get().foodFlash);
	}

	/** The same jitter as the game's own hearts and hunger icons, drawn from the same random numbers. */
	private static void shake(PlayerEntity player, int hearts) {
		int tick = MinecraftClient.getInstance().inGameHud.getTicks();
		if (tick == shakeTick) {
			return;
		}
		shakeTick = tick;
		boolean on = PaneConfig.get().foodShake;
		HungerManager hunger = player.getHungerManager();
		boolean low = on && Math.ceil(player.getHealth()) <= 4;
		boolean starving = on && hunger.getSaturationLevel() <= 0f && tick % (hunger.getFoodLevel() * 3 + 1) == 0;
		RANDOM.setSeed(tick * 312871L);
		for (int i = Math.min(hearts, HEART_SHAKE.length) - 1; i >= 0; i--) {
			HEART_SHAKE[i] = low ? RANDOM.nextInt(2) : 0;
		}
		for (int i = 0; i < FOOD_SHAKE.length; i++) {
			FOOD_SHAKE[i] = starving ? RANDOM.nextInt(3) - 1 : 0;
		}
	}

	private static int hearts(PlayerEntity player) {
		double hearts = Math.ceil((player.getMaxHealth() + Math.ceil(player.getAbsorptionAmount())) / 2.0);
		return hearts < 0 || hearts > HEART_SHAKE.length ? 0 : (int) hearts;
	}

	/** Before the hunger bar: the exhaustion strip lies under the icons. */
	public static void underFood(DrawContext c, PlayerEntity player, int top, int right) {
		if (!on() || !PaneConfig.get().foodExhaustion) {
			return;
		}
		int width = (int) (PaneAnim.clamp01(stats(player).exhaustion() / PaneFoodMath.MAX_EXHAUSTION) * 81);
		if (width > 0) {
			PaneFoodIcons.exhaustion(c, right, top, width, white(0.75f));
		}
	}

	/** After the hunger bar: saturation, and what the food in your hand would add. */
	public static void overFood(DrawContext c, PlayerEntity player, int top, int right) {
		if (!on()) {
			return;
		}
		PaneConfig cfg = PaneConfig.get();
		shake(player, hearts(player));
		Stats stats = stats(player);
		if (cfg.foodSaturation) {
			saturation(c, right, top, 0f, stats.saturation(), white(1f));
		}
		Meal meal = held(player);
		if (meal == null) {
			flashFrom = 0L;
			return;
		}
		if (!cfg.foodPreview) {
			return;
		}
		float alpha = flash();
		int food = Math.min(20, stats.food() + meal.food().nutrition());
		boolean rotten = meal.rotten();
		for (int i = stats.food() / 2; i < (food + 1) / 2; i++) {
			int x = right - i * 8 - 9;
			int y = top + FOOD_SHAKE[i];
			sprite(c, rotten ? "hud/food_empty_hunger" : "hud/food_empty", x, y, white(alpha * 0.25f));
			boolean half = i * 2 + 1 == food;
			sprite(c, half ? (rotten ? "hud/food_half_hunger" : "hud/food_half")
				: (rotten ? "hud/food_full_hunger" : "hud/food_full"), x, y, white(alpha));
		}
		if (cfg.foodSaturation) {
			float gained = Math.min(meal.food().saturation(), food - stats.saturation());
			saturation(c, right, top, gained, stats.saturation(), white(alpha));
		}
	}

	private static void saturation(DrawContext c, int right, int top, float gained, float level, int color) {
		float total = Math.max(0f, Math.min(20f, level + gained));
		int from = gained != 0f ? (int) Math.max(level / 2f, 0f) : 0;
		for (int i = from; i < Math.ceil(total / 2f); i++) {
			float part = total / 2f - i;
			int quarter = part >= 1f ? 4 : part > 0.5f ? 3 : part > 0.25f ? 2 : 1;
			PaneFoodIcons.outline(c, right - i * 8 - 9, top + FOOD_SHAKE[i], quarter, color);
		}
	}

	private static void sprite(DrawContext c, String name, int x, int y, int color) {
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla(name), x, y, 9, 9, color);
	}

	/** After the hearts: the ones the food in your hand will bring back. */
	public static void overHealth(DrawContext c, PlayerEntity player, int left, int top, int rowHeight) {
		if (!on() || !PaneConfig.get().foodHealth) {
			return;
		}
		Meal meal = held(player);
		if (meal == null) {
			return;
		}
		Stats stats = stats(player);
		// with 18 food or more you are healing already, and poison and friends would make a guess useless
		if (stats.food() >= 18 || player.getEntityWorld().getDifficulty() == Difficulty.PEACEFUL
				|| player.hasStatusEffect(StatusEffects.POISON) || player.hasStatusEffect(StatusEffects.WITHER)
				|| player.hasStatusEffect(StatusEffects.REGENERATION)) {
			return;
		}
		float health = player.getHealth();
		float after = Math.min(health + healing(player, stats, meal), player.getMaxHealth());
		int hearts = hearts(player);
		if (after <= health || hearts == 0) {
			return;
		}
		shake(player, hearts);
		float alpha = flash();
		boolean hardcore = player.getEntityWorld().getLevelProperties().isHardcore();
		int whole = (int) Math.ceil(after);
		for (int i = (int) (Math.ceil(health) / 2.0); i < Math.min(hearts, (whole + 1) / 2); i++) {
			int x = left + i % 10 * 8;
			int y = top - i / 10 * rowHeight + HEART_SHAKE[i];
			sprite(c, hardcore ? "hud/heart/container_hardcore" : "hud/heart/container", x, y, white(alpha * 0.25f));
			boolean half = i * 2 + 1 == whole;
			sprite(c, half ? (hardcore ? "hud/heart/hardcore_half" : "hud/heart/half")
				: (hardcore ? "hud/heart/hardcore_full" : "hud/heart/full"), x, y, white(alpha));
		}
	}

	private static float healing(PlayerEntity player, Stats stats, Meal meal) {
		if (!player.canFoodHeal()) {
			return 0f;
		}
		float health = 0f;
		int food = Math.min(stats.food() + meal.food().nutrition(), 20);
		if (food >= 18 && stats.regeneration()) {
			float saturation = Math.min(stats.saturation() + meal.food().saturation(), food);
			health = PaneFoodMath.healing(food, saturation, stats.exhaustion());
		}
		for (ConsumeEffect effect : meal.consumable().onConsumeEffects()) {
			if (effect instanceof ApplyEffectsConsumeEffect apply) {
				for (StatusEffectInstance status : apply.effects()) {
					if (status.getEffectType() == StatusEffects.REGENERATION) {
						health += status.getDuration() / Math.max(50 >> status.getAmplifier(), 1);
						break;
					}
				}
			}
		}
		return health;
	}

	/** With F3 open: the exact numbers, above the hotbar where the F3 columns leave room. */
	public static void numbers(DrawContext c) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!on() || !PaneConfig.get().foodNumbers || mc.player == null || mc.options.hudHidden
				|| !mc.getDebugHud().shouldShowDebugHud() || mc.player.isCreative() || mc.player.isSpectator()) {
			return;
		}
		Stats stats = stats(mc.player);
		String line = String.format(java.util.Locale.ROOT, "hunger %d   saturation %.1f   exhaustion %s", stats.food(),
			stats.saturation(), mc.getServer() == null ? "unknown"
				: String.format(java.util.Locale.ROOT, "%.2f/4", stats.exhaustion()));
		c.drawTextWithShadow(mc.textRenderer, line, (c.getScaledWindowWidth() - mc.textRenderer.getWidth(line)) / 2,
			c.getScaledWindowHeight() - 72, 0xFFFFFFFF);
	}
}
