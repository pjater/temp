package nl.coolmenu;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URI;

/** Album art of the media playing on the PC: loaded in the background, drawn as a square. */
public final class CoolCover {
	private static final Identifier ID = Identifier.of("coolmenu", "media/cover");
	private static final int SIZE = 104;
	private static String wanted = "";
	private static boolean ready;

	public static boolean draw(DrawContext c, String source, float x, float y, float size) {
		if (!source.equals(wanted)) {
			wanted = source;
			ready = false;
			if (!source.isEmpty()) {
				load(source);
			}
		}
		if (!ready) {
			return false;
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(size / SIZE, size / SIZE);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, ID, 0, 0, 0f, 0f, SIZE, SIZE, SIZE, SIZE);
		c.getMatrices().popMatrix();
		return true;
	}

	private static void load(String source) {
		Thread t = new Thread(() -> {
			try {
				BufferedImage in = source.startsWith("http") || source.startsWith("file:")
					? ImageIO.read(URI.create(source).toURL()) : ImageIO.read(new File(source));
				if (in == null) {
					return;
				}
				int side = Math.min(in.getWidth(), in.getHeight());
				BufferedImage square = in.getSubimage((in.getWidth() - side) / 2, (in.getHeight() - side) / 2, side, side);
				BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
				java.awt.Graphics2D g = out.createGraphics();
				g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
				g.drawImage(square, 0, 0, SIZE, SIZE, null);
				g.dispose();
				MinecraftClient mc = MinecraftClient.getInstance();
				mc.execute(() -> {
					if (!source.equals(wanted)) {
						return;
					}
					NativeImage img = new NativeImage(SIZE, SIZE, true);
					for (int y = 0; y < SIZE; y++) {
						for (int x = 0; x < SIZE; x++) {
							img.setColorArgb(x, y, out.getRGB(x, y));
						}
					}
					mc.getTextureManager().registerTexture(ID, new NativeImageBackedTexture(ID::toString, img));
					ready = true;
				});
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not load cover: " + e);
			}
		}, "CoolMenu cover");
		t.setDaemon(true);
		t.start();
	}
}
