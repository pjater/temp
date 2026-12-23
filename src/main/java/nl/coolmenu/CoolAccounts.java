package nl.coolmenu;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.client.session.Session;
import net.minecraft.client.session.report.AbuseReportContext;
import net.minecraft.client.session.report.ReporterEnvironment;
import nl.coolmenu.mixin.MinecraftClientAccessor;
import nl.coolmenu.mixin.RealmsClientAccessor;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * Saved Microsoft accounts and in-game switching. Sign-in uses the official device-code flow, so no
 * password ever passes through the mod. Only the refresh token is stored (config/coolmenu-accounts.json);
 * anyone who has that file can sign in as you, so never share it.
 */
public final class CoolAccounts {
	public static final class Account {
		public String name;
		public String uuid;
		public String refreshToken;
	}

	public static final class Data {
		public List<Account> accounts = new ArrayList<>();
	}

	private static final String DEVICE_URL = "https://login.live.com/oauth20_connect.srf";
	private static final String TOKEN_URL = "https://login.live.com/oauth20_token.srf";
	/** The public client id of the official Minecraft launcher, so no own app registration is needed. */
	private static final String CLIENT_ID = "00000000402b5328";
	private static final String SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
	private static Data data;

	// the account the game was started with, so you can always switch back
	private static Session launchSession;
	private static Snapshot launch;

	private record Snapshot(Session session, UserApiService api,
			java.util.concurrent.CompletableFuture<UserApiService.UserProperties> properties,
			java.util.concurrent.CompletableFuture<ProfileResult> profile,
			SocialInteractionsManager social, ProfileKeys keys, AbuseReportContext report) {
	}

	private CoolAccounts() {
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("coolmenu-accounts.json");
	}

	public static synchronized Data data() {
		if (data == null) {
			try {
				if (Files.exists(path())) {
					data = GSON.fromJson(Files.readString(path()), Data.class);
				}
			} catch (Exception ignored) {
			}
			if (data == null) {
				data = new Data();
			}
		}
		return data;
	}

	public static synchronized void save() {
		try {
			Files.writeString(path(), GSON.toJson(data()));
		} catch (IOException ignored) {
		}
	}

	public static synchronized void remove(Account a) {
		data().accounts.remove(a);
		save();
	}

	public static String launchName() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return (launchSession != null ? launchSession : mc.getSession()).getUsername();
	}

	public static String launchUuid() {
		MinecraftClient mc = MinecraftClient.getInstance();
		UUID id = (launchSession != null ? launchSession : mc.getSession()).getUuidOrNull();
		return id == null ? "" : id.toString();
	}

	// ------------------------------------------------------------------ switching
	/** Must run on the render thread, outside a world. */
	public static void useLaunchAccount() {
		if (launch != null) {
			apply(launch);
		}
	}

	private static void apply(Snapshot s) {
		MinecraftClientAccessor mc = (MinecraftClientAccessor) MinecraftClient.getInstance();
		mc.coolmenu$setSession(s.session());
		mc.coolmenu$setUserApiService(s.api());
		mc.coolmenu$setUserProperties(s.properties());
		mc.coolmenu$setGameProfileFuture(s.profile());
		mc.coolmenu$setSocial(s.social());
		mc.coolmenu$setProfileKeys(s.keys());
		mc.coolmenu$setAbuseReportContext(s.report());
		RealmsClientAccessor.coolmenu$setInstance(null);
	}

	/** Signs in with a saved account on a background thread and switches to it. */
	public static void switchTo(Account account, BiConsumer<String, Boolean> status) {
		background(status, () -> {
			JsonObject token = form(TOKEN_URL, Map.of("client_id", CLIENT_ID,
				"grant_type", "refresh_token", "refresh_token", account.refreshToken, "scope", SCOPE));
			if (!token.has("access_token")) {
				throw new IOException("Sign-in expired, remove this account and add it again");
			}
			finish(token, status);
		});
	}

	/** Device-code sign-in for a new account. code receives (user code, website). */
	public static void addAccount(BiConsumer<String, String> code, BooleanSupplier cancelled,
			BiConsumer<String, Boolean> status) {
		background(status, () -> {
			JsonObject device = form(DEVICE_URL, Map.of("client_id", CLIENT_ID, "scope", SCOPE,
				"response_type", "device_code"));
			if (!device.has("device_code")) {
				throw new IOException("Microsoft did not give a sign-in code");
			}
			code.accept(device.get("user_code").getAsString(), device.get("verification_uri").getAsString());
			long end = System.currentTimeMillis() + device.get("expires_in").getAsLong() * 1000L;
			int interval = device.get("interval").getAsInt();
			while (System.currentTimeMillis() < end) {
				Thread.sleep(interval * 1000L);
				if (cancelled.getAsBoolean()) {
					return;
				}
				JsonObject token = form(TOKEN_URL, Map.of("client_id", CLIENT_ID,
					"grant_type", "urn:ietf:params:oauth:grant-type:device_code",
					"device_code", device.get("device_code").getAsString()));
				if (token.has("access_token")) {
					finish(token, status);
					return;
				}
				String error = token.has("error") ? token.get("error").getAsString() : "unknown";
				if (error.equals("slow_down")) {
					interval += 5;
				} else if (!error.equals("authorization_pending")) {
					throw new IOException("Sign-in failed: " + error);
				}
			}
			throw new IOException("The code expired");
		});
	}

	/** Microsoft token -> Xbox Live -> XSTS -> Minecraft, then saves the account and switches. */
	private static void finish(JsonObject msToken, BiConsumer<String, Boolean> status) throws Exception {
		status.accept("Signing in to Xbox...", false);
		JsonObject p = new JsonObject();
		p.addProperty("AuthMethod", "RPS");
		p.addProperty("SiteName", "user.auth.xboxlive.com");
		p.addProperty("RpsTicket", "t=" + msToken.get("access_token").getAsString());
		JsonObject xbl = json("https://user.auth.xboxlive.com/user/authenticate",
			xboxBody(p, "http://auth.xboxlive.com"));

		JsonObject x = new JsonObject();
		x.addProperty("SandboxId", "RETAIL");
		JsonArray tokens = new JsonArray();
		tokens.add(xbl.get("Token").getAsString());
		x.add("UserTokens", tokens);
		JsonObject xsts = json("https://xsts.auth.xboxlive.com/xsts/authorize",
			xboxBody(x, "rp://api.minecraftservices.com/"));
		if (!xsts.has("Token")) {
			throw new IOException("Xbox refused this account (no Xbox profile, or a child account)");
		}
		String hash = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui")
			.get(0).getAsJsonObject().get("uhs").getAsString();

		status.accept("Signing in to Minecraft...", false);
		JsonObject login = new JsonObject();
		login.addProperty("identityToken", "XBL3.0 x=" + hash + ";" + xsts.get("Token").getAsString());
		JsonObject mcToken = json("https://api.minecraftservices.com/authentication/login_with_xbox", login);
		if (!mcToken.has("access_token")) {
			throw new IOException("Minecraft refused the login, try again later");
		}
		String access = mcToken.get("access_token").getAsString();
		JsonObject profile = send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile"))
			.header("Authorization", "Bearer " + access).GET());
		if (!profile.has("id")) {
			throw new IOException("This account does not own Minecraft Java");
		}
		String name = profile.get("name").getAsString();
		UUID uuid = UUID.fromString(profile.get("id").getAsString()
			.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));

		synchronized (CoolAccounts.class) {
			Account account = data().accounts.stream().filter(a -> uuid.toString().equals(a.uuid))
				.findFirst().orElse(null);
			if (account == null) {
				account = new Account();
				account.uuid = uuid.toString();
				data().accounts.add(account);
			}
			account.name = name;
			account.refreshToken = msToken.get("refresh_token").getAsString();
			save();
		}

		// slow network work stays on this thread, the actual swap happens on the render thread
		MinecraftClient mc = MinecraftClient.getInstance();
		YggdrasilAuthenticationService auth = new YggdrasilAuthenticationService(mc.getNetworkProxy());
		UserApiService api = auth.createUserApiService(access);
		// a failure here stops the switch, so the old account stays active as a whole
		UserApiService.UserProperties props = api.fetchProperties();
		ProfileResult result = auth.createMinecraftSessionService().fetchProfile(uuid, true);
		Session session = new Session(name, uuid, access, java.util.Optional.empty(), java.util.Optional.empty());

		mc.execute(() -> {
			if (mc.world != null) {
				status.accept("Leave the world before switching", true);
				return;
			}
			MinecraftClientAccessor acc = (MinecraftClientAccessor) mc;
			if (launch == null) {
				launchSession = mc.getSession();
				launch = new Snapshot(launchSession, acc.coolmenu$getUserApiService(), acc.coolmenu$getUserProperties(),
					acc.coolmenu$getGameProfileFuture(), acc.coolmenu$getSocial(), acc.coolmenu$getProfileKeys(),
					acc.coolmenu$getAbuseReportContext());
			}
			apply(new Snapshot(session, api,
				java.util.concurrent.CompletableFuture.completedFuture(props),
				java.util.concurrent.CompletableFuture.completedFuture(result),
				new SocialInteractionsManager(mc, api),
				ProfileKeys.create(api, session, mc.runDirectory.toPath()),
				AbuseReportContext.create(ReporterEnvironment.ofIntegratedServer(), api)));
			status.accept("Now playing as " + name, true);
		});
	}

	// ------------------------------------------------------------------ plumbing
	private interface Task {
		void run() throws Exception;
	}

	private static void background(BiConsumer<String, Boolean> status, Task task) {
		Thread t = new Thread(() -> {
			try {
				task.run();
			} catch (Exception e) {
				// never put response bodies or tokens in the log or on screen
				status.accept(e instanceof IOException && e.getMessage() != null ? e.getMessage() : "Sign-in failed", true);
			}
		}, "CoolMenu sign-in");
		t.setDaemon(true);
		t.start();
	}

	private static JsonObject xboxBody(JsonObject properties, String relyingParty) {
		JsonObject body = new JsonObject();
		body.add("Properties", properties);
		body.addProperty("RelyingParty", relyingParty);
		body.addProperty("TokenType", "JWT");
		return body;
	}

	private static JsonObject form(String url, Map<String, String> values) throws Exception {
		String body = values.entrySet().stream()
			.map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
		return send(HttpRequest.newBuilder(URI.create(url))
			.header("Content-Type", "application/x-www-form-urlencoded")
			.POST(HttpRequest.BodyPublishers.ofString(body)));
	}

	private static JsonObject json(String url, JsonObject body) throws Exception {
		return send(HttpRequest.newBuilder(URI.create(url))
			.header("Content-Type", "application/json").header("Accept", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(body.toString())));
	}

	private static JsonObject send(HttpRequest.Builder request) throws Exception {
		HttpResponse<String> response = HTTP.send(request.timeout(Duration.ofSeconds(20)).build(),
			HttpResponse.BodyHandlers.ofString());
		String body = response.body();
		return body == null || body.isBlank() ? new JsonObject() : JsonParser.parseString(body).getAsJsonObject();
	}
}
