package dev.pane.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.client.session.Session;
import net.minecraft.client.session.report.AbuseReportContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Everything in the client that is tied to the logged-in account. */
@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
	@Mutable
	@Accessor("session")
	void pane$setSession(Session value);

	@Accessor("userApiService")
	UserApiService pane$getUserApiService();

	@Mutable
	@Accessor("userApiService")
	void pane$setUserApiService(UserApiService value);

	@Accessor("userPropertiesFuture")
	CompletableFuture<UserApiService.UserProperties> pane$getUserProperties();

	@Mutable
	@Accessor("userPropertiesFuture")
	void pane$setUserProperties(CompletableFuture<UserApiService.UserProperties> value);

	@Accessor("gameProfileFuture")
	CompletableFuture<ProfileResult> pane$getGameProfileFuture();

	@Mutable
	@Accessor("gameProfileFuture")
	void pane$setGameProfileFuture(CompletableFuture<ProfileResult> value);

	@Accessor("socialInteractionsManager")
	SocialInteractionsManager pane$getSocial();

	@Mutable
	@Accessor("socialInteractionsManager")
	void pane$setSocial(SocialInteractionsManager value);

	@Accessor("profileKeys")
	ProfileKeys pane$getProfileKeys();

	@Mutable
	@Accessor("profileKeys")
	void pane$setProfileKeys(ProfileKeys value);

	@Accessor("abuseReportContext")
	AbuseReportContext pane$getAbuseReportContext();

	@Mutable
	@Accessor("abuseReportContext")
	void pane$setAbuseReportContext(AbuseReportContext value);
}
