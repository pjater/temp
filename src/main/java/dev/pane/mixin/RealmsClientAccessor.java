package dev.pane.mixin;

import net.minecraft.client.realms.RealmsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Realms caches a client with the old access token; clearing it makes it rebuild. */
@Mixin(RealmsClient.class)
public interface RealmsClientAccessor {
	@Accessor("instance")
	static void pane$setInstance(RealmsClient value) {
		throw new AssertionError();
	}
}
