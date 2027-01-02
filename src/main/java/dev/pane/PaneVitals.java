package dev.pane;

import dev.pane.mixin.GameRendererFovAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.VehicleEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Health Bars: health above players, mobs and other entities you can see. */
public final class PaneVitals {
	private PaneVitals() {
	}

	private static final int LIMIT = 40;

	private record Mark(Entity entity, double x, double y, double depth) {
	}

	/** Drawn first on the HUD, so the hotbar and other parts stay on top. */
	public static void render(DrawContext c, RenderTickCounter counter) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		if (!cfg.enabled || !cfg.vitals || client.world == null || client.player == null
				|| client.options.hudHidden) {
			return;
		}
		Camera camera = client.gameRenderer.getCamera();
		Vec3d from = camera.getCameraPos();
		float progress = counter.getTickProgress(true);
		float fov = ((GameRendererFovAccessor) client.gameRenderer).pane$fov(camera, progress, true);
		List<Mark> marks = new ArrayList<>();
		for (Entity e : client.world.getEntities()) {
			if (!wanted(client, cfg, e)) {
				continue;
			}
			Vec3d pos = e.getLerpedPos(progress);
			double dx = pos.x - from.x;
			double dy = pos.y + e.getHeight() + cfg.vitalsLift - from.y;
			double dz = pos.z - from.z;
			if (dx * dx + dy * dy + dz * dz > (double) cfg.vitalsRange * cfg.vitalsRange) {
				continue;
			}
			double[] at = PaneVitalsMath.project(dx, dy, dz, camera.getYaw(), camera.getPitch(), fov,
				c.getScaledWindowWidth(), c.getScaledWindowHeight());
			// never through walls
			if (at == null || at[0] < -40 || at[0] > c.getScaledWindowWidth() + 40 || at[1] < -20
					|| at[1] > c.getScaledWindowHeight() + 20) {
				continue;
			}
			marks.add(new Mark(e, at[0], at[1], at[2]));
		}
		marks.sort(Comparator.comparingDouble(Mark::depth));
		// the line of sight is the costly test: nearest first, and no further than what is shown
		List<Mark> seen = new ArrayList<>();
		for (int i = 0; i < marks.size() && seen.size() < LIMIT; i++) {
			Entity e = marks.get(i).entity();
			if (client.player.canSee(e) && (cfg.vitalsShow != 2 || lookedAt(client, e, progress))) {
				seen.add(marks.get(i));
			}
		}
		// the farthest first, so near bars lie on top
		for (int i = seen.size() - 1; i >= 0; i--) {
			// screen units that one block covers at this depth
			float block = (float) (c.getScaledWindowHeight() / (2.0 * Math.tan(Math.toRadians(fov) / 2.0))
				/ Math.max(0.1, seen.get(i).depth()));
			draw(c, client.textRenderer, cfg, seen.get(i), block);
		}
	}

	private static boolean wanted(MinecraftClient client, PaneConfig cfg, Entity e) {
		if (e == client.player || e == client.getCameraEntity() || e.isRemoved() || e.isSpectator()
				|| e.isInvisible() || cfg.vitalsHidden.contains(typeId(e.getType()))) {
			return false;
		}
		if (!kind(cfg, e)) {
			return false;
		}
		// only what can be hurt can be "hurt only"
		return cfg.vitalsShow != 1 || e instanceof LivingEntity living && living.getHealth() < living.getMaxHealth()
			|| e instanceof VehicleEntity vehicle && vehicle.getDamageWobbleStrength() > 0f;
	}

	private static boolean kind(PaneConfig cfg, Entity e) {
		if (e instanceof PlayerEntity) {
			return cfg.vitalsPlayers;
		}
		if (e instanceof ArmorStandEntity stand) {
			return cfg.vitalsStands && !stand.isMarker();
		}
		if (e instanceof Monster) {
			return cfg.vitalsHostile;
		}
		if (e instanceof MobEntity) {
			return cfg.vitalsPassive;
		}
		if (e instanceof VehicleEntity) {
			return cfg.vitalsVehicles;
		}
		return cfg.vitalsOther;
	}

	private static boolean lookedAt(MinecraftClient client, Entity e, float progress) {
		Vec3d eye = client.player.getCameraPosVec(progress);
		Vec3d end = eye.add(client.player.getRotationVec(progress).multiply(PaneConfig.get().vitalsRange));
		return e.getBoundingBox().expand(0.25).raycast(eye, end).isPresent();
	}

	private static void draw(DrawContext c, TextRenderer tr, PaneConfig cfg, Mark mark, float block) {
		Entity e = mark.entity();
		float health = 0f;
		float max = 0f;
		float extra = 0f;
		int armor = 0;
		if (e instanceof LivingEntity living) {
			health = living.getHealth();
			max = living.getMaxHealth();
			extra = living.getAbsorptionAmount();
			armor = living.getArmor();
		} else if (e instanceof VehicleEntity vehicle) {
			// a boat or minecart breaks when its damage passes 40
			max = 40f;
			health = Math.max(0f, max - vehicle.getDamageWobbleStrength());
		}
		float scale = cfg.vitalsScaleMode == 1 ? (float) Math.max(0.2, Math.min(1.15, 6.0 / mark.depth()))
			// a bar of 40 is as wide as one block, near or far
			: cfg.vitalsScaleMode == 2 ? Math.max(0.06f, Math.min(3f, block / 40f)) : 1f;
		int w = cfg.vitalsWidth;
		int h = cfg.vitalsHeight;

		c.getMatrices().pushMatrix();
		c.getMatrices().translate((float) mark.x(), (float) mark.y());
		c.getMatrices().scale(scale, scale);
		int top = -h;
		if (max > 0f) {
			float part = PaneVitalsMath.fraction(health, max);
			int color = color(cfg, part);
			if (cfg.vitalsStyle == 0) {
				int left = -w / 2;
				if (cfg.vitalsBackground) {
					c.fill(left - 1, -h - 1, left + w + 1, 1, 0xC0101014);
				}
				c.fill(left, -h, left + Math.round(w * part), 0, color);
				if (extra > 0f) {
					// absorption as a gold line along the top
					c.fill(left, -h, left + Math.round(w * PaneVitalsMath.fraction(extra, max)), -h + 1, 0xFFF2C94C);
				}
				if (cfg.vitalsValue != 0) {
					String value = cfg.vitalsValue == 2 ? Math.round(part * 100f) + "%"
						: points(health + extra) + "/" + points(max);
					c.getMatrices().pushMatrix();
					c.getMatrices().translate(0f, -h / 2f - 2f);
					c.getMatrices().scale(0.6f, 0.6f);
					c.drawCenteredTextWithShadow(tr, value, 0, 0, 0xFFFFFFFF);
					c.getMatrices().popMatrix();
				}
			} else if (cfg.vitalsStyle == 3) {
				top = hearts(c, tr, health, max, extra, cfg.vitalsBackground);
			} else {
				String value = cfg.vitalsStyle == 1 ? points(health + extra) + "/" + points(max)
					: points((health + extra) / 2f) + " \u2764";
				top = -9;
				centered(c, tr, value, top, color, cfg.vitalsBackground);
			}
		} else {
			top = 0;
		}
		if (cfg.vitalsArmor && armor > 0) {
			top -= 11;
			armor(c, tr, cfg, armor, top);
		}
		// something without health has only its name to show
		if (cfg.vitalsName || max <= 0f) {
			top -= 10;
			centered(c, tr, e.getDisplayName().getString(), top, 0xFFFFFFFF, cfg.vitalsBackground);
		}
		c.getMatrices().popMatrix();
	}

	private static void icon(DrawContext c, String name, int x, int y) {
		PaneCompat.rawSprites = true;
		c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, Identifier.ofVanilla("hud/" + name), x, y, 9, 9);
		PaneCompat.rawSprites = false;
	}

	/** Hearts as on your own HUD, ten to a row, growing upwards; returns the top of the highest row. */
	private static int hearts(DrawContext c, TextRenderer tr, float health, float max, float extra, boolean back) {
		int red = (int) Math.ceil(max / 2f);
		int gold = (int) Math.ceil(extra / 2f);
		int total = red + gold;
		if (total > 40) {
			// a boss would fill the screen: one heart and the number
			int half = (tr.getWidth(points(health + extra)) + 11) / 2;
			icon(c, "heart/full", -half, -9);
			c.drawTextWithShadow(tr, points(health + extra), -half + 11, -8, 0xFFFFFFFF);
			return -9;
		}
		int rows = (total + 9) / 10;
		int gap = rows > 2 ? Math.max(3, 12 - rows) : 10;
		int left = -(Math.min(10, total) * 8 + 1) / 2;
		int hp = (int) Math.ceil(health);
		int ab = (int) Math.ceil(extra);
		// the upper rows first, so the lower ones lie in front like in the game
		for (int i = total - 1; i >= 0; i--) {
			int x = left + i % 10 * 8;
			int y = -9 - i / 10 * gap;
			icon(c, "heart/container", x, y);
			int have = i < red ? hp - i * 2 : ab - (i - red) * 2;
			String kind = i < red ? "heart/" : "heart/absorbing_";
			if (have >= 2) {
				icon(c, kind + "full", x, y);
			} else if (have == 1) {
				icon(c, kind + "half", x, y);
			}
		}
		return -9 - (rows - 1) * gap;
	}

	private static void armor(DrawContext c, TextRenderer tr, PaneConfig cfg, int armor, int y) {
		if (cfg.vitalsArmorStyle == 1) {
			int icons = Math.max(1, Math.min(15, (armor + 1) / 2));
			int left = -(icons * 8 + 1) / 2;
			for (int i = 0; i < icons; i++) {
				icon(c, armor - i * 2 >= 2 ? "armor_full" : "armor_half", left + i * 8, y);
			}
		} else if (cfg.vitalsArmorStyle == 2) {
			centered(c, tr, "Armor " + armor, y, 0xFFB8C4D6, cfg.vitalsBackground);
		} else {
			String value = Integer.toString(armor);
			int width = tr.getWidth(value) + 18;
			int x = -width / 2;
			PaneUi.rrect(c, x, y - 1.5f, width, 11.5f, 5.5f, 0xE0151821);
			PaneUi.rrectBorder(c, x, y - 1.5f, width, 11.5f, 5.5f, 0.7f, 0xB08FB8FF);
			// a shield: a square top that runs into a point
			int sx = x + 5;
			c.fill(sx, y + 1, sx + 7, y + 5, 0xFF8FB8FF);
			c.fill(sx + 1, y + 5, sx + 6, y + 6, 0xFF8FB8FF);
			c.fill(sx + 2, y + 6, sx + 5, y + 7, 0xFF8FB8FF);
			c.fill(sx + 3, y + 7, sx + 4, y + 8, 0xFF8FB8FF);
			c.fill(sx + 3, y + 2, sx + 4, y + 6, 0xFFE8F1FF);
			c.drawTextWithShadow(tr, value, x + 14, y + 1, 0xFFE8F1FF);
		}
	}

	private static void centered(DrawContext c, TextRenderer tr, String text, int y, int color, boolean back) {
		if (back) {
			int half = tr.getWidth(text) / 2 + 2;
			c.fill(-half, y - 1, half, y + 9, 0x80101014);
		}
		c.drawCenteredTextWithShadow(tr, text, 0, y, color);
	}

	private static String points(float value) {
		return Integer.toString((int) Math.ceil(value));
	}

	private static int color(PaneConfig cfg, float part) {
		if (cfg.vitalsByHealth) {
			return PaneVitalsMath.healthColor(part);
		}
		int i = Math.floorMod(cfg.vitalsColor, PaneHud.COLORS.length);
		return 0xFF000000 | (i == 1 ? PaneUi.accent() : PaneHud.COLORS[i]);
	}

	static String typeId(EntityType<?> type) {
		return Registries.ENTITY_TYPE.getId(type).toString();
	}

	/** The kinds of entity around you, as id and name, for the switches in the panel. */
	static Map<String, String> nearby() {
		Map<String, String> out = new LinkedHashMap<>();
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world != null) {
			for (Entity e : client.world.getEntities()) {
				if (e != client.player && kind(PaneConfig.get(), e)) {
					out.put(typeId(e.getType()), e.getType().getName().getString());
				}
			}
		}
		return out;
	}
}
