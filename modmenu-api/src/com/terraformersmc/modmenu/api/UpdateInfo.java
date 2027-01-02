package com.terraformersmc.modmenu.api;

import net.minecraft.class_2561;

public interface UpdateInfo {
	boolean isUpdateAvailable();

	default class_2561 getUpdateMessage() {
		return null;
	}

	String getDownloadLink();

	UpdateChannel getUpdateChannel();
}
