package nl.coolmenu;

import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** The face (with hat layer) of a skin, drawn with rounded corners, and the skins of saved accounts. */
final class CoolFace {
	private static final Map<String, Supplier<SkinTextures>> SKINS = new HashMap<>();
	private static final Set<String> ASKED = new HashSet<>();

	private CoolFace() {
	}

	/** Skin of an account by uuid; null until it has been looked up. */
	static Supplier<SkinTextures> skin(String uuid) {
		Supplier<SkinTextures> known = SKINS.get(uuid);
		if (known != null || uuid == null || uuid.isEmpty() || !ASKED.add(uuid)) {
			return known;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		Thread t = new Thread(() -> {
			try {
				ProfileResult result = new YggdrasilAuthenticationService(mc.getNetworkProxy())
					.createMinecraftSessionService().fetchProfile(UUID.fromString(uuid), true);
				if (result != null) {
					mc.execute(() -> SKINS.put(uuid, mc.getSkinProvider().supplySkinTextures(result.profile(), false)));
				}
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not load a skin: " + e.getClass().getSimpleName());
			}
		}, "CoolMenu skin");
		t.setDaemon(true);
		t.start();
		return null;
	}

	/** Position and size in CoolUi layout units. */
	static void draw(DrawContext c, Identifier skin, float x, float y, float size, float radius) {
		float px = CoolUi.px;
		int s = Math.max(8, Math.round(size * px));
		float r = Math.min(radius * px, s / 2f);
		int x0 = Math.round(x * px);
		int y0 = Math.round(y * px);
		c.getMatrices().pushMatrix();
		c.getMatrices().scale(1f / px, 1f / px);
		// with a virtual texture of 8s x 8s, the 8x8 face is exactly s x s: face at (s, s), hat at (5s, s)
		for (int u : new int[] {s, 5 * s}) {
			int top = (int) Math.ceil(r);
			for (int i = 0; i < s; i++) {
				float d = Math.min(i + 0.5f, s - i - 0.5f);
				if (d >= r) {
					continue;
				}
				float inset = r - (float) Math.sqrt(Math.max(0f, r * r - (r - d) * (r - d)));
				int full = (int) Math.ceil(inset);
				part(c, skin, x0, y0, u, s, full, i, s - 2 * full, 1, 1f);
				if (full > inset) {
					part(c, skin, x0, y0, u, s, full - 1, i, 1, 1, full - inset);
					part(c, skin, x0, y0, u, s, s - full, i, 1, 1, full - inset);
				}
			}
			if (s - 2 * top > 0) {
				part(c, skin, x0, y0, u, s, 0, top, s, s - 2 * top, 1f);
			}
		}
		c.getMatrices().popMatrix();
	}

	private static void part(DrawContext c, Identifier skin, int x0, int y0, int u, int s, int dx, int dy, int w, int h,
			float coverage) {
		if (w <= 0 || h <= 0) {
			return;
		}
		int color = CoolUi.a((Math.round(255 * coverage) << 24) | 0xFFFFFF);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, skin, x0 + dx, y0 + dy, (float) (u + dx), (float) (s + dy), w, h,
			8 * s, 8 * s, color);
	}
}
