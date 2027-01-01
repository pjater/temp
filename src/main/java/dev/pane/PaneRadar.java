package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.tick.TickManager;

import java.util.UUID;

/** Head Radar: faces, names and compass letters on the locator bar. */
public final class PaneRadar {
	private PaneRadar() {
	}

	private static final String[] LETTERS = {"S", "W", "N", "E"};

	/** Called after the game drew its dots; barY is the top of the bar. */
	public static void render(DrawContext c, RenderTickCounter counter, int barY) {
		PaneConfig cfg = PaneConfig.get();
		MinecraftClient client = MinecraftClient.getInstance();
		Entity viewer = client.getCameraEntity();
		if (!cfg.enabled || !cfg.radar || viewer == null || client.getNetworkHandler() == null) {
			return;
		}
		World world = viewer.getEntityWorld();
		TickManager ticks = world.getTickManager();
		Camera camera = client.gameRenderer.getCamera();
		int middle = (int) Math.ceil((c.getScaledWindowWidth() - 9) / 2.0) + 4;
		int center = barY + 2;

		if (cfg.radarCompass) {
			for (int i = 0; i < LETTERS.length; i++) {
				double relative = PaneRadarMath.wrap(i * 90.0 - camera.getCameraYaw());
				if (PaneRadarMath.onBar(relative)) {
					String letter = LETTERS[i];
					int x = middle + PaneRadarMath.offset(relative) - client.textRenderer.getWidth(letter) / 2;
					c.drawText(client.textRenderer, letter, x, center - 4, color(cfg.radarCompassColor),
						cfg.radarCompassShadow);
				}
			}
		}

		client.getNetworkHandler().getWaypointHandler().forEachWaypoint(viewer, waypoint -> {
			UUID id = waypoint.getSource().left().orElse(null);
			if (id == null || id.equals(viewer.getUuid())) {
				return;
			}
			// only players have a face; other waypoints keep their dot
			PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(id);
			if (entry == null || cfg.radarHidden.contains(id.toString())) {
				return;
			}
			double relative = waypoint.getRelativeYaw(world, camera,
				entity -> counter.getTickProgress(!ticks.shouldSkipTick(entity)));
			if (!PaneRadarMath.onBar(relative)) {
				return;
			}
			int x = middle + PaneRadarMath.offset(relative);
			int size = cfg.radarSize;
			int left = x - size / 2;
			int top = center - size / 2;
			if (cfg.radarHeads) {
				if (cfg.radarBorder != 0) {
					int edge = cfg.radarThickness;
					c.fill(left - edge, top - edge, left + size + edge, top + size + edge, border(entry));
				}
				PlayerSkinDrawer.draw(c, entry.getSkinTextures().body().texturePath(), left, top, size,
					cfg.radarHat, false, -1);
			}
			if (showName(client, cfg, relative)) {
				name(c, client.textRenderer, entry.getProfile().name(), x, top - 10);
			}
		});
	}

	/** 0 never, 1 always, 2 while you look that way, 3 while the player list is open. */
	private static boolean showName(MinecraftClient client, PaneConfig cfg, double relative) {
		return switch (cfg.radarNames) {
			case 1 -> true;
			case 2 -> Math.abs(relative) <= 15.0;
			case 3 -> client.options.playerListKey.isPressed();
			default -> false;
		};
	}

	private static void name(DrawContext c, TextRenderer tr, String name, int x, int y) {
		c.drawCenteredTextWithShadow(tr, name, x, y, 0xFFFFFFFF);
	}

	private static int border(PlayerListEntry entry) {
		PaneConfig cfg = PaneConfig.get();
		if (cfg.radarBorder == 1 && entry.getScoreboardTeam() != null) {
			Integer team = entry.getScoreboardTeam().getColor().getColorValue();
			if (team != null) {
				return 0xFF000000 | team;
			}
		}
		// without a team colour the chosen colour is used
		return color(cfg.radarColor);
	}

	private static int color(int index) {
		int i = Math.floorMod(index, PaneHud.COLORS.length);
		return 0xFF000000 | (i == 1 ? PaneUi.accent() : PaneHud.COLORS[i]);
	}
}
