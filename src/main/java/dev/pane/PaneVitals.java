package dev.pane;

import dev.pane.mixin.GameRendererFovAccessor;
import net.minecraft.client.MinecraftClient;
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
					|| at[1] > c.getScaledWindowHeight() + 20 || !client.player.canSee(e)
					|| cfg.vitalsShow == 2 && !lookedAt(client, e, progress)) {
				continue;
			}
			marks.add(new Mark(e, at[0], at[1], at[2]));
		}
		marks.sort(Comparator.comparingDouble(Mark::depth));
		// the farthest first, so near bars lie on top
		for (int i = Math.min(LIMIT, marks.size()) - 1; i >= 0; i--) {
			draw(c, client.textRenderer, cfg, marks.get(i));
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

	private static void draw(DrawContext c, TextRenderer tr, PaneConfig cfg, Mark mark) {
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
		float scale = cfg.vitalsScale ? (float) Math.max(0.5, Math.min(1.2, 8.0 / mark.depth())) : 1f;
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
			top -= 10;
			centered(c, tr, "Armor " + armor, top, 0xFFB8C4D6, cfg.vitalsBackground);
		}
		// something without health has only its name to show
		if (cfg.vitalsName || max <= 0f) {
			top -= 10;
			centered(c, tr, e.getDisplayName().getString(), top, 0xFFFFFFFF, cfg.vitalsBackground);
		}
		c.getMatrices().popMatrix();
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
