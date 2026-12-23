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

/** Album art of the media playing on the PC: loaded in the background, drawn with rounded corners. */
public final class CoolCover {
	private static final Identifier ID = Identifier.of("coolmenu", "media/cover");
	/** Resolution the source picture is kept at. */
	private static final int SIZE = 256;
	private static String wanted = "";
	private static BufferedImage picture;
	/** Pixel size and radius of the texture that is uploaded now (0 = none). */
	private static int made;
	private static int madeRadius;

	/** base = normal on-screen size; the picture is made for exactly that many pixels, so the corners stay smooth. */
	public static boolean draw(DrawContext c, String source, float x, float y, float size, float base, float radius) {
		if (!source.equals(wanted)) {
			wanted = source;
			picture = null;
			made = 0;
			if (!source.isEmpty()) {
				load(source);
			}
		}
		if (picture == null) {
			return false;
		}
		int pixels = Math.max(8, Math.round(base * CoolUi.px));
		int corner = Math.round(radius * CoolUi.px);
		if (pixels != made || corner != madeRadius) {
			upload(pixels, corner);
		}
		c.getMatrices().pushMatrix();
		c.getMatrices().translate(x, y);
		c.getMatrices().scale(size / made, size / made);
		c.drawTexture(RenderPipelines.GUI_TEXTURED, ID, 0, 0, 0f, 0f, made, made, made, made, CoolUi.a(0xFFFFFFFF));
		c.getMatrices().popMatrix();
		return true;
	}

	private static void upload(int pixels, int corner) {
		BufferedImage out = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = out.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		g.fill(new java.awt.geom.RoundRectangle2D.Float(0, 0, pixels, pixels, 2f * corner, 2f * corner));
		g.setComposite(java.awt.AlphaComposite.SrcIn);
		g.drawImage(picture.getScaledInstance(pixels, pixels, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null);
		g.dispose();
		NativeImage img = new NativeImage(pixels, pixels, true);
		for (int y = 0; y < pixels; y++) {
			for (int x = 0; x < pixels; x++) {
				img.setColorArgb(x, y, out.getRGB(x, y));
			}
		}
		MinecraftClient.getInstance().getTextureManager()
			.registerTexture(ID, new NativeImageBackedTexture(ID::toString, img));
		made = pixels;
		madeRadius = corner;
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
				MinecraftClient.getInstance().execute(() -> {
					if (source.equals(wanted)) {
						picture = out;
						made = 0;
					}
				});
			} catch (Exception e) {
				System.err.println("[CoolMenu] Could not load cover: " + e);
			}
		}, "CoolMenu cover");
		t.setDaemon(true);
		t.start();
	}
}
