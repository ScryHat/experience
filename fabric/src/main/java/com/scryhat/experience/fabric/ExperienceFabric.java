package com.scryhat.experience.fabric;

import com.scryhat.experience.ScalingCommand;
import com.scryhat.experience.SettingsStore;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Fabric entrypoint. */
public final class ExperienceFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> ScalingCommand.register(dispatcher));
		ServerLifecycleEvents.SERVER_STARTED.register(SettingsStore::start);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> SettingsStore.reload());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SettingsStore.stop());
	}
}
