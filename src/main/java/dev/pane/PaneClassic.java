package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * The "Vanilla" style of the HUD mods: hotbar frames, the game's font and its own sprites, so they look like part
 * of Minecraft and follow your resource pack.
 */
final class PaneClassic {
	private static final Identifier SLOT = Identifier.ofVanilla("hud/hotbar_offhand_left");
	private static final StyleSpriteSource FONT = new StyleSpriteSource.Font(Identifier.of("pane", "vanilla"));
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

	private PaneClassic() {
	}

	private static Text text(String s) {
		return Text.literal(s).styled(style -> style.withFont(FONT));
	}

	private static int length(String s) {
		return MinecraftClient.getInstance().textRenderer.getWidth(text(s));
	}

	private static void write(DrawContext c, String s, float x, float y, int color) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.drawText(MinecraftClient.getInstance().textRenderer, text(s), 0, 0, color, true);
		c.getMatrices().popMatrix();
	}

	private static void sprite(DrawContext c, Identifier id, int x, int y, int w, int h) {
		PaneCompat.rawSprites = true;
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, id, x, y, w, h);
		PaneCompat.rawSprites = false;
	}

	/** One piece of the 29x24 off hand sprite, stretched to the given size. */
	private static void part(DrawContext c, int u, int v, int rw, int rh, float x, float y, float w, float h) {
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(w / rw, h / rh);
		PaneCompat.rawSprites = true;
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, SLOT, 29, 24, u, v, 0, 0, rw, rh);
		PaneCompat.rawSprites = false;
		c.getMatrices().popMatrix();
	}

	/** A hotbar frame of any size: the corners stay, the edges and the middle stretch. */
	private static void frame(DrawContext c, float w, float h) {
		if (!PaneHud.boxed()) {
			return;
		}
		int[] from = {0, 3, 19};
		int[] size = {3, 16, 3};
		float[] xs = {0, 3, w - 3};
		float[] ws = {3, w - 6, 3};
		float[] ys = {0, 3, h - 3};
		float[] hs = {3, h - 6, 3};
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				part(c, from[i], from[j] + 1, size[i], size[j], xs[i], ys[j], ws[i], hs[j]);
			}
		}
	}

	private static void slot(DrawContext c, int x) {
		if (PaneHud.boxed()) {
			part(c, 0, 1, 22, 22, x, 0, 22, 22);
		}
	}

	private static void item(DrawContext c, ItemStack stack, int x, String count) {
		c.drawItem(stack, x + 3, 3);
		c.drawStackOverlay(MinecraftClient.getInstance().textRenderer, stack, x + 3, 3, count);
	}

	/** The lines of the text mods. */
	private static List<String> lines(PaneHud.Mod mod) {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<String> out = new ArrayList<>();
		switch (mod) {
			case FPS -> out.add(mc.getCurrentFps() + " FPS");
			case PING -> out.add(PanePing.text() + " ms");
			case CPS -> out.add(PaneClient.cps(true) + " | " + PaneClient.cps(false) + " CPS");
			case COORDS -> {
				PaneConfig.Hud s = PaneHud.state(mod);
				boolean in = mc.player != null && mc.world != null;
				out.add("X: " + (in ? (int) Math.floor(mc.player.getX()) : 0));
				out.add("Y: " + (in ? (int) Math.floor(mc.player.getY()) : 64));
				out.add("Z: " + (in ? (int) Math.floor(mc.player.getZ()) : 0));
				if (s.facing) {
					String f = in ? mc.player.getHorizontalFacing().asString() : "north";
					out.add("Facing " + f);
				}
				if (s.biome) {
					out.add(!in ? "Plains" : mc.world.getBiome(mc.player.getBlockPos()).getKey()
						.map(k -> Text.translatable(k.getValue().toTranslationKey("biome")).getString())
						.orElse("Unknown"));
				}
			}
			default -> {
			}
		}
		return out;
	}

	/** What the armor row shows: what you wear and hold; all six slots when that is nothing. */
	private static List<EquipmentSlot> worn() {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<EquipmentSlot> out = new ArrayList<>();
		for (EquipmentSlot slot : SLOTS) {
			if (mc.player != null && !mc.player.getEquippedStack(slot).isEmpty()) {
				out.add(slot);
			}
		}
		return out.isEmpty() ? List.of(SLOTS) : out;
	}

	static float width(PaneHud.Mod mod) {
		return switch (mod) {
			case KEYS -> 62f;
			case ARMOR -> worn().size() * 20f + 2f;
			case EFFECTS -> Math.max(1, PaneHud.effects().size()) * 26f - 2f;
			case ARROWS, TOTEMS -> 22f;
			default -> lines(mod).stream().mapToInt(PaneClassic::length).max().orElse(40) + 12f;
		};
	}

	static float height(PaneHud.Mod mod) {
		PaneConfig.Hud s = PaneHud.state(mod);
		return switch (mod) {
			case KEYS -> 72f;
			case ARMOR -> s.numbers ? 32f : 22f;
			case EFFECTS -> s.timer ? 34f : 24f;
			case ARROWS, TOTEMS -> 22f;
			default -> lines(mod).size() * 10f + 10f;
		};
	}

	static void draw(DrawContext c, PaneHud.Mod mod, float w, float h) {
		MinecraftClient mc = MinecraftClient.getInstance();
		PaneConfig.Hud s = PaneHud.state(mod);
		int ink = PaneHud.ink();
		switch (mod) {
			case KEYS -> {
				key(c, mc.options.forwardKey, "W", 21, 0, 20, 20);
				key(c, mc.options.leftKey, "A", 0, 20, 20, 20);
				key(c, mc.options.backKey, "S", 21, 20, 20, 20);
				key(c, mc.options.rightKey, "D", 42, 20, 20, 20);
				key(c, mc.options.attackKey, "LMB", 0, 40, 31, 18);
				key(c, mc.options.useKey, "RMB", 31, 40, 31, 18);
				key(c, mc.options.jumpKey, "---", 0, 58, 62, 14);
			}
			case ARMOR -> armor(c, s, h);
			case EFFECTS -> effects(c, s);
			case ARROWS, TOTEMS -> {
				boolean totem = mod == PaneHud.Mod.TOTEMS;
				int amount = 0;
				if (mc.player != null) {
					var inv = mc.player.getInventory();
					for (int i = 0; i < inv.size(); i++) {
						ItemStack stack = inv.getStack(i);
						if (totem ? stack.isOf(Items.TOTEM_OF_UNDYING) : stack.isOf(Items.ARROW)
								|| stack.isOf(Items.SPECTRAL_ARROW) || stack.isOf(Items.TIPPED_ARROW)) {
							amount += stack.getCount();
						}
					}
				}
				slot(c, 0);
				if (mc.world != null) {
					item(c, new ItemStack(totem ? Items.TOTEM_OF_UNDYING : Items.ARROW), 0, amount + "");
				}
			}
			default -> {
				frame(c, w, h);
				List<String> lines = lines(mod);
				for (int i = 0; i < lines.size(); i++) {
					write(c, lines.get(i), 6f, 6f + i * 10f, ink);
				}
			}
		}
	}

	private static void armor(DrawContext c, PaneConfig.Hud s, float h) {
		MinecraftClient mc = MinecraftClient.getInstance();
		int x = 0;
		for (EquipmentSlot slot : worn()) {
			ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(slot);
			boolean hand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
			boolean low = !stack.isEmpty() && PaneWarnings.marked(stack, hand);
			slot(c, x);
			if (low) {
				PaneWarnings.halo(c, x + 11f, 11f);
			}
			if (!stack.isEmpty()) {
				item(c, stack, x, null);
				if (s.numbers && stack.isDamageable()) {
					String left = (stack.getMaxDamage() - stack.getDamage()) + "";
					float scale = Math.min(1f, 20f / length(left)) * 0.75f;
					c.getMatrices().pushMatrix();
					c.getMatrices().translate(x + 11f - length(left) * scale / 2f, 23f);
					c.getMatrices().scale(scale, scale);
					write(c, left, 0f, 0f, PaneHud.ink());
					c.getMatrices().popMatrix();
				}
			}
			if (low) {
				PaneWarnings.arrow(c, x + 11f, -2f, 0f, 1f);
			}
			x += 20;
		}
	}

	private static void effects(DrawContext c, PaneConfig.Hud s) {
		var list = PaneHud.effects();
		for (int i = 0; i < list.size(); i++) {
			var e = list.get(i);
			int x = i * 26;
			if (PaneHud.boxed()) {
				sprite(c, Identifier.ofVanilla("hud/effect_background"), x, 0, 24, 24);
			}
			PaneHud.sprite(c, e.icon(), x + 3, 3, 18);
			if (s.timer) {
				int sec = e.seconds();
				String time = sec < 0 ? "--" : sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60;
				write(c, time, x + 12f - length(time) / 2f, 26f, sec >= 0 && sec < 10 ? PaneUi.RED : PaneHud.ink());
			}
		}
	}

	private static void key(DrawContext c, KeyBinding binding, String name, int x, int y, int w, int h) {
		if (PaneHud.boxed()) {
			sprite(c, Identifier.ofVanilla(binding.isPressed() ? "widget/button_highlighted" : "widget/button"),
				x, y, w, h);
		}
		write(c, name, x + (w - length(name)) / 2f, y + (h - 8) / 2f,
			binding.isPressed() ? 0xFFFFFFA0 : PaneHud.ink());
	}
}
