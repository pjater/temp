package dev.pane;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;

import java.util.function.Supplier;

/**
 * The "Background" setting on its own: the 3D world with your live skin in it. Used behind the vanilla title
 * screen when the custom main menu is off.
 */
public final class PaneBackdrop {
	private static final PanePlayer PLAYER = new PanePlayer();
	private static Supplier<SkinTextures> skin;
	private static long lastFrame = System.nanoTime();

	private PaneBackdrop() {
	}

	public static void draw(DrawContext c, int width, int height) {
		MinecraftClient mc = MinecraftClient.getInstance();
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
		lastFrame = now;
		float oldPx = PaneUi.px;
		float oldAlpha = PaneUi.alpha;
		PaneUi.px = (float) mc.getWindow().getScaleFactor();
		PaneUi.alpha = 1f;
		float mx = (float) (mc.mouse.getX() * width / Math.max(1, mc.getWindow().getWidth()));
		float my = (float) (mc.mouse.getY() * height / Math.max(1, mc.getWindow().getHeight()));
		PaneScene.draw(c, width, height, mx / width * 2f - 1f, my / height * 2f - 1f);
		if (PaneScene.ready) {
			try {
				if (skin == null) {
					skin = mc.getSkinProvider().supplySkinTextures(mc.getGameProfile(), false);
				}
				String username = mc.getSession().getUsername();
				SkinTextures textures = skin.get();
				Identifier picked = PaneWardrobe.worn(username);
				PLAYER.draw(c, picked != null ? picked : textures.body().texturePath(),
					picked != null ? PaneWardrobe.wornSlim(username) : textures.model() == PlayerSkinType.SLIM,
					PaneScene.playerX, PaneScene.playerY, PaneScene.block * 0.115f,
					(mx - width / 2f) / (width * 0.55f), (my - height / 2f) / height, dt);
			} catch (Throwable t) {
				skin = null;
			}
		}
		PaneScene.weather(c, width, height);
		PaneUi.px = oldPx;
		PaneUi.alpha = oldAlpha;
	}
}
