package com.scryhat.experience;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps the {@link Settings} of each world, in {@code scryhatexperience.json} in the world's folder. */
public final class SettingsStore {
	private static final Logger LOGGER = LoggerFactory.getLogger("Experience");
	private static final String HELP = """
			// How experience works in this world. Edit it and run /reload, or use /experience scaling.
			// What everything means: https://github.com/ScryHat/experience#settings
			""";

	private static @Nullable SettingsStore current;

	private final Path file;
	/** The file can't be read. Before writing over it, it is kept under another name. */
	private boolean broken;

	private SettingsStore(Path file) {
		this.file = file;
	}

	/** For the entrypoints: when a server has started. */
	public static void start(MinecraftServer server) {
		current = new SettingsStore(server.getWorldPath(LevelResource.ROOT).resolve(Experience.MOD_ID + ".json"));
		current.load();
	}

	/** For the entrypoints: when a server has reloaded its data packs. */
	public static void reload() {
		if (current != null) {
			current.load();
		}
	}

	/** For the entrypoints: when a server has stopped. */
	public static void stop() {
		current = null;
		Experience.use(Settings.VANILLA);
	}

	static SettingsStore get() {
		if (current == null) {
			throw new IllegalStateException("The server hasn't started yet");
		}
		return current;
	}

	private void load() {
		broken = false;
		try {
			if (Files.exists(file)) {
				Experience.use(Settings.parse(Files.readString(file), problem -> LOGGER.warn("In {}: {}", file, problem)));
			} else {
				change(Settings.VANILLA);
			}
		} catch (IOException | JsonParseException e) {
			// While a server runs, a typo shouldn't undo everything.
			broken = true;
			LOGGER.error("Can't read or write {}, so experience stays as it is", file, e);
		}
	}

	/** Whether the world's file couldn't be read. */
	boolean isBroken() {
		return broken;
	}

	/** Changes the world's settings. */
	void change(Settings settings) throws IOException {
		if (broken && Files.exists(file)) {
			Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
		}
		// Not directly, so that a crash can't leave half a file.
		Path temporary = file.resolveSibling(file.getFileName() + ".new");
		Files.writeString(temporary, HELP + settings.toText());
		Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		broken = false;
		Experience.use(settings);
	}
}
