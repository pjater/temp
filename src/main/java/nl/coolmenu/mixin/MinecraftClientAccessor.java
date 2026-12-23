package nl.coolmenu.mixin;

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
	void coolmenu$setSession(Session value);

	@Accessor("userApiService")
	UserApiService coolmenu$getUserApiService();

	@Mutable
	@Accessor("userApiService")
	void coolmenu$setUserApiService(UserApiService value);

	@Accessor("userPropertiesFuture")
	CompletableFuture<UserApiService.UserProperties> coolmenu$getUserProperties();

	@Mutable
	@Accessor("userPropertiesFuture")
	void coolmenu$setUserProperties(CompletableFuture<UserApiService.UserProperties> value);

	@Accessor("gameProfileFuture")
	CompletableFuture<ProfileResult> coolmenu$getGameProfileFuture();

	@Mutable
	@Accessor("gameProfileFuture")
	void coolmenu$setGameProfileFuture(CompletableFuture<ProfileResult> value);

	@Accessor("socialInteractionsManager")
	SocialInteractionsManager coolmenu$getSocial();

	@Mutable
	@Accessor("socialInteractionsManager")
	void coolmenu$setSocial(SocialInteractionsManager value);

	@Accessor("profileKeys")
	ProfileKeys coolmenu$getProfileKeys();

	@Mutable
	@Accessor("profileKeys")
	void coolmenu$setProfileKeys(ProfileKeys value);

	@Accessor("abuseReportContext")
	AbuseReportContext coolmenu$getAbuseReportContext();

	@Mutable
	@Accessor("abuseReportContext")
	void coolmenu$setAbuseReportContext(AbuseReportContext value);
}
