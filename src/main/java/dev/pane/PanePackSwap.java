package dev.pane;

import dev.pane.mixin.PackOrganizerAccessor;
import dev.pane.mixin.PackScreenOrganizerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Replaces a resource pack with its newer version. A pack that is switched on is in use, so the game first
 * changes over to the new file (in the same place in the list) and only then deletes the old one.
 */
final class PanePackSwap {
	private static final String DONE = "Updated, the old version is gone";

	private PanePackSwap() {
	}

	/** Render thread only. */
	static CompletableFuture<String> swap(Path old, Path staged, Path target) {
		MinecraftClient mc = MinecraftClient.getInstance();
		ResourcePackManager manager = mc.getResourcePackManager();
		String oldId = "file/" + old.getFileName();
		String newId = "file/" + target.getFileName();
		List<String> ids = new ArrayList<>(manager.getEnabledIds());
		int at = ids.indexOf(oldId);
		boolean same = old.getFileName().equals(target.getFileName());
		if (at < 0) {
			move(staged, target);
			if (!same) {
				delete(old);
			}
			manager.scanPacks();
			return CompletableFuture.completedFuture(DONE);
		}
		if (same) {
			// one name for both: switch it off, let the game let go of the file, then put it back
			List<String> without = new ArrayList<>(ids);
			without.remove(at);
			manager.setEnabledProfiles(without);
			return mc.reloadResources().thenComposeAsync(v -> {
				try {
					move(staged, target);
				} finally {
					manager.scanPacks();
					manager.setEnabledProfiles(ids);
				}
				return mc.reloadResources();
			}, mc).thenApply(v -> DONE);
		}
		move(staged, target);
		manager.scanPacks();
		ids.set(at, newId);
		manager.setEnabledProfiles(ids);
		Collections.replaceAll(mc.options.resourcePacks, oldId, newId);
		Collections.replaceAll(mc.options.incompatibleResourcePacks, oldId, newId);
		mc.options.write();
		return mc.reloadResources().thenApplyAsync(v -> {
			delete(old);
			manager.scanPacks();
			return DONE;
		}, mc);
	}

	private static void move(Path from, Path to) {
		try {
			Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not replace " + to.getFileName(), e);
		}
	}

	static void delete(Path old) {
		try {
			Files.deleteIfExists(old);
		} catch (IOException e) {
			PaneRemover.deleteOnClose(old);
		}
	}

	/** Fabric marks its internal packs as hidden; asked by name, as Fabric API does not have to be there. */
	private static boolean hidden(ResourcePackProfile profile) {
		for (String name : new String[] {"fabric$isHidden", "fabric_isHidden"}) {
			try {
				return (boolean) profile.getClass().getMethod(name).invoke(profile);
			} catch (ReflectiveOperationException e) {
				// an older name, or no Fabric API
			}
		}
		return false;
	}

	/** The pack screen keeps its own two lists; without this, "Done" would switch the new version off. */
	static void refresh(PackScreen screen, Map<String, String> swapped) {
		PackOrganizerAccessor organizer =
			(PackOrganizerAccessor) ((PackScreenOrganizerAccessor) screen).pane$organizer();
		ResourcePackManager manager = organizer.pane$manager();
		List<String> ids = new ArrayList<>();
		for (ResourcePackProfile profile : organizer.pane$enabled()) {
			String id = profile.getId();
			String newer = id.startsWith("file/") ? swapped.get(id.substring(5)) : null;
			ids.add(newer == null ? id : "file/" + newer);
		}
		manager.scanPacks();
		List<ResourcePackProfile> on = new ArrayList<>();
		for (String id : ids) {
			ResourcePackProfile profile = manager.getProfile(id);
			if (profile != null) {
				on.add(profile);
			}
		}
		organizer.pane$enabled().clear();
		organizer.pane$enabled().addAll(on);
		organizer.pane$disabled().clear();
		organizer.pane$disabled().addAll(manager.getProfiles());
		organizer.pane$disabled().removeAll(on);
		// like the vanilla screen: packs that only follow another one (all of Fabric's modules) are not listed
		organizer.pane$enabled().removeIf(PanePackSwap::hidden);
		organizer.pane$disabled().removeIf(PanePackSwap::hidden);
	}
}
