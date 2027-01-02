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

	static float width(PaneHud.Mod mod) {
		return switch (mod) {
			case KEYS -> 62f;
			case ARMOR -> armorWidth(PaneHud.state(mod));
			case EFFECTS -> Math.max(1, PaneHud.effects().size()) * 26f - 2f;
			case ARROWS, TOTEMS -> 22f;
			default -> lines(mod).stream().mapToInt(PaneClassic::length).max().orElse(40) + 12f;
		};
	}

	static float height(PaneHud.Mod mod) {
		PaneConfig.Hud s = PaneHud.state(mod);
		return switch (mod) {
			case KEYS -> 72f;
			case ARMOR -> s.vertical ? PaneHud.armorSlots().size() * 20f + 2f : s.numbers ? 32f : 22f;
			case EFFECTS -> 24f + (s.bar ? 4f : 0f) + (s.timer ? 10f : 0f);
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

	private static String durability(ItemStack stack) {
		return stack.isDamageable() ? (stack.getMaxDamage() - stack.getDamage()) + ""
			: stack.getCount() > 1 ? stack.getCount() + "" : "";
	}

	private static float armorWidth(PaneConfig.Hud s) {
		if (!s.vertical) {
			return PaneHud.armorSlots().size() * 20f + 2f;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		int widest = 0;
		for (EquipmentSlot slot : PaneHud.armorSlots()) {
			if (mc.player != null) {
				widest = Math.max(widest, length(durability(mc.player.getEquippedStack(slot))));
			}
		}
		return s.numbers && widest > 0 ? 25f + widest : 22f;
	}

	/** A piece of the hotbar, so the slots join exactly like in the game: every wall there, none doubled. */
	private static void strip(DrawContext c, int slots, boolean vertical) {
		if (!PaneHud.boxed()) {
			return;
		}
		if (slots == 1) {
			part(c, 0, 1, 22, 22, 0, 0, 22, 22);
			return;
		}
		c.getMatrices().pushMatrix();
		if (vertical) {
			c.getMatrices().translate(22f, 0f);
			c.getMatrices().rotate((float) (Math.PI / 2));
		}
		PaneCompat.rawSprites = true;
		Identifier bar = Identifier.ofVanilla("hud/hotbar");
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, bar, 182, 22, 0, 0, 0, 0, slots * 20 + 1, 22);
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, bar, 182, 22, 181, 0, slots * 20 + 1, 0, 1, 22);
		PaneCompat.rawSprites = false;
		c.getMatrices().popMatrix();
	}

	private static void armor(DrawContext c, PaneConfig.Hud s, float h) {
		MinecraftClient mc = MinecraftClient.getInstance();
		List<EquipmentSlot> slots = PaneHud.armorSlots();
		strip(c, slots.size(), s.vertical);
		for (int i = 0; i < slots.size(); i++) {
			EquipmentSlot slot = slots.get(i);
			ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getEquippedStack(slot);
			boolean hand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
			boolean low = !stack.isEmpty() && PaneWarnings.marked(stack, hand);
			int x = s.vertical ? 3 : 3 + i * 20;
			int y = s.vertical ? 3 + i * 20 : 3;
			if (stack.isEmpty()) {
				PaneHud.placeholder(c, slot, x, y);
			} else {
				c.drawItem(stack, x, y);
				if (stack.getCount() > 1) {
					String count = stack.getCount() + "";
					write(c, count, x + 17 - length(count), y + 9, 0xFFFFFFFF);
				}
				// the durability bar of the game, also on an item that is still whole
				if (s.bar && stack.isDamageable()) {
					float part = 1f - stack.getDamage() / (float) Math.max(1, stack.getMaxDamage());
					c.fill(x + 2, y + 13, x + 15, y + 15, 0xFF000000);
					c.fill(x + 2, y + 13, x + 2 + Math.round(13f * part), y + 14,
						0xFF000000 | net.minecraft.util.math.MathHelper.hsvToRgb(part / 3f, 1f, 1f));
				}
				String left = durability(stack);
				if (s.numbers && stack.isDamageable()) {
					if (s.vertical) {
						write(c, left, 25f, y + 4f, PaneHud.ink());
					} else {
						float scale = Math.min(1f, 20f / length(left)) * 0.75f;
						c.getMatrices().pushMatrix();
						c.getMatrices().translate(x + 8f - length(left) * scale / 2f, 23f);
						c.getMatrices().scale(scale, scale);
						write(c, left, 0f, 0f, PaneHud.ink());
						c.getMatrices().popMatrix();
					}
				}
			}
			PaneWarnings.target(c, slot, x + 14f, y + 2f);
			if (low && !PaneWarnings.inFlight(slot)) {
				PaneWarnings.badge(c, x + 14f, y + 2f, 4.5f, true);
			}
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
			PaneWarnings.effectTarget(c, e.icon(), x + 1f, 1f, x + 23f, 23f);
			if (s.bar) {
				c.fill(x + 3, 25, x + 21, 27, 0xFF000000);
				c.fill(x + 3, 25, x + 3 + Math.round(18f * e.part()), 26, e.color() | 0xFF000000);
			}
			if (s.timer) {
				int sec = e.seconds();
				String time = sec < 0 ? "--" : sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60;
				write(c, time, x + 12f - length(time) / 2f, s.bar ? 29f : 26f, sec >= 0 && sec < 10 ? PaneUi.RED : PaneHud.ink());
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
