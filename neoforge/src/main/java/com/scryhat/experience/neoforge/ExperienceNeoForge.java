package com.scryhat.experience.neoforge;

import com.scryhat.experience.Experience;
import com.scryhat.experience.ScalingCommand;
import com.scryhat.experience.SettingsStore;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** NeoForge entrypoint. */
@Mod(Experience.MOD_ID)
public final class ExperienceNeoForge {
	public ExperienceNeoForge() {
		NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> ScalingCommand.register(event.getDispatcher()));
		NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> SettingsStore.start(event.getServer()));
		NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> SettingsStore.stop());
		NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
			// Without a player it is after a reload. Otherwise a player joined.
			if (event.getPlayer() == null) {
				SettingsStore.reload();
			}
		});
	}
}
