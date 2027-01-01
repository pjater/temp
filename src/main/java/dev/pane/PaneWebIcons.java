package dev.pane;

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;

import net.minecraft.client.MinecraftClient;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Project pictures from Modrinth (often WebP) and CurseForge, fetched in the background. */
final class PaneWebIcons {
	private static final Map<String, PaneImages.Tex> DONE = new HashMap<>();
	private static final Map<String, Boolean> ASKED = new HashMap<>();
	/** Gallery pictures for the browser; the ones not seen for longest are thrown away. */
	private static final Map<String, PaneImages.Tex> BANNERS = new java.util.LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, PaneImages.Tex> eldest) {
			if (size() <= 60) {
				return false;
			}
			eldest.getValue().close();
			ASKED.remove("banner " + eldest.getKey());
			return true;
		}
	};
	private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
		Thread t = new Thread(r, "pane-icons");
		t.setDaemon(true);
		return t;
	});
	private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(10)).build();

	private PaneWebIcons() {
	}

	/** Null while loading or when there is no usable picture. Render thread only. */
	static PaneImages.Tex get(String url) {
		if (url == null || !url.startsWith("https://")) {
			return null;
		}
		if (ASKED.putIfAbsent(url, true) == null) {
			POOL.execute(() -> load(url));
		}
		return DONE.get(url);
	}

	/** A 16:9 cut from the middle of the picture. Null while loading. Render thread only. */
	static PaneImages.Tex banner(String url) {
		if (url == null || !url.startsWith("https://")) {
			return null;
		}
		PaneImages.Tex found = BANNERS.get(url);
		if (found == null && ASKED.putIfAbsent("banner " + url, true) == null) {
			picture(url, 16f / 9f, tex -> BANNERS.put(url, tex));
		}
		return found;
	}

	private static void picture(String url, float shape, java.util.function.Consumer<PaneImages.Tex> done) {
		POOL.execute(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
					.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofSeconds(30)).build();
				HttpResponse<byte[]> r = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
				BufferedImage img = r.statusCode() != 200 || r.body().length > 8_000_000 ? null : decode(r.body());
				if (img == null) {
					return;
				}
				int w = Math.min(img.getWidth(), Math.max(1, Math.round(img.getHeight() * shape)));
				int h = Math.min(img.getHeight(), Math.max(1, Math.round(img.getWidth() / shape)));
				BufferedImage cut = PaneImages.scale(
					img.getSubimage((img.getWidth() - w) / 2, (img.getHeight() - h) / 2, w, h), 384, 216);
				MinecraftClient.getInstance().execute(() -> done.accept(PaneImages.texture(cut)));
			} catch (Exception ignored) {
				// the placeholder stays
			}
		});
	}

	/** A bigger picture in its own shape, for project pages. The caller closes the texture. */
	static void picture(String url, java.util.function.Consumer<PaneImages.Tex> done) {
		if (url == null || !url.startsWith("https://")) {
			return;
		}
		POOL.execute(() -> {
			try {
				HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
					.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofSeconds(30)).build();
				HttpResponse<byte[]> r = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
				BufferedImage img = r.statusCode() != 200 || r.body().length > 8_000_000 ? null : decode(r.body());
				if (img == null) {
					return;
				}
				int w = Math.min(800, img.getWidth());
				int h = Math.max(1, Math.round(img.getHeight() * (w / (float) img.getWidth())));
				BufferedImage sized = PaneImages.scale(img, w, Math.min(h, 1600));
				MinecraftClient.getInstance().execute(() -> done.accept(PaneImages.texture(sized)));
			} catch (Exception ignored) {
				// the page simply goes without this picture
			}
		});
	}

	private static void load(String url) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace(" ", "%20")))
				.header("User-Agent", "pjater/pane (Minecraft mod)").timeout(Duration.ofSeconds(20)).build();
			HttpResponse<byte[]> r = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (r.statusCode() != 200 || r.body().length > 4_000_000) {
				return;
			}
			BufferedImage img = decode(r.body());
			if (img == null) {
				return;
			}
			BufferedImage small = PaneImages.scale(img, 64, 64);
			MinecraftClient.getInstance().execute(() -> DONE.put(url, PaneImages.texture(small)));
		} catch (Exception ignored) {
			// a letter tile is shown instead
		}
	}

	private static BufferedImage decode(byte[] data) throws IOException {
		boolean webp = data.length > 12 && data[0] == 'R' && data[1] == 'I' && data[8] == 'W' && data[9] == 'E';
		if (!webp) {
			return ImageIO.read(new ByteArrayInputStream(data));
		}
		// made directly: the game's class loader does not always register ImageIO plugins
		ImageReader reader = new WebPImageReaderSpi().createReaderInstance();
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			reader.setInput(in);
			return reader.read(0);
		} finally {
			reader.dispose();
		}
	}
}
