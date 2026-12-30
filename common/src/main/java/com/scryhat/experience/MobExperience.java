package com.scryhat.experience;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.level.storage.TagValueInput;
import org.jspecify.annotations.Nullable;

/**
 * What killing a mob is worth. The game has no list of that: only a mob itself knows. So this makes some of each, which are
 * never added to the world, and asks them. That way it also works for mobs of other mods.
 */
final class MobExperience {
	/** Some mobs give a random amount, such as 1 to 3. This is enough to see all of it. */
	private static final int SAMPLES = 50;

	private MobExperience() {
	}

	/** The points of one kind of a mob, such as babies. */
	private record Kind(String name, int least, int most) {
		boolean isWorthTheSame(Kind other) {
			return least == other.least && most == other.most;
		}
	}

	/** The ids of everything that lives, for suggestions. */
	static List<String> ids() {
		return BuiltInRegistries.ENTITY_TYPE.stream().filter(MobExperience::isMob)
				.map(type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()).toList();
	}

	static boolean isMob(EntityType<?> type) {
		return DefaultAttributes.hasSupplier(type) && !is(type, "player") && !is(type, "armor_stand") && !is(type, "mannequin");
	}

	private static boolean is(EntityType<?> type, String vanillaId) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString().equals("minecraft:" + vanillaId);
	}

	/**
	 * What a kill gives, for people.
	 *
	 * @param player whose next level to compare it to, or null for nobody's
	 */
	static List<String> describe(ServerLevel level, EntityType<?> type, @Nullable ServerPlayer player) {
		String name = type.getDescription().getString();
		List<Kind> kinds = kinds(level, type);
		if (kinds.stream().allMatch(kind -> kind.most == 0)) {
			return List.of(name + ": no experience");
		}
		double gain = Experience.settings().gainPercent() / 100;
		List<String> lines = new ArrayList<>();
		for (Kind kind : kinds) {
			StringBuilder line = new StringBuilder(name).append(kind.name.isEmpty() ? "" : " (" + kind.name + ")").append(": ")
					.append(range(kind.least, kind.most)).append(kind.most == 1 ? " point" : " points");
			if (gain != 1) {
				line.append(", ").append(range(kind.least * gain, kind.most * gain)).append(" with the gain of ")
						.append(Settings.show(gain * 100)).append("%");
			}
			double average = (kind.least + kind.most) / 2.0 * gain;
			if (player != null && average > 0) {
				double needed = player.getXpNeededForNextLevel() * (1 - (double) player.experienceProgress);
				long kills = Math.max(1, (long) Math.ceil(needed / average));
				line.append(". Your next level takes about ").append(Settings.show(kills)).append(kills == 1 ? " kill" : " kills");
			}
			lines.add(line.toString());
		}
		return lines;
	}

	private static String range(double least, double most) {
		String from = Settings.show(Math.round(least * 100) / 100.0);
		String to = Settings.show(Math.round(most * 100) / 100.0);
		return from.equals(to) ? from : from + " to " + to;
	}

	private static List<Kind> kinds(ServerLevel level, EntityType<?> type) {
		if (is(type, "ender_dragon")) {
			// The only one that doesn't know: its death animation has these numbers in its code.
			return List.of(new Kind("first kill", 12_000, 12_000), new Kind("after that", 500, 500));
		}
		// Slimes and the like. Others don't care about the size.
		Kind small = sample("small", () -> withSize(create(level, type), 1), level);
		Kind medium = sample("medium", () -> withSize(create(level, type), 2), level);
		Kind big = sample("big", () -> withSize(create(level, type), 4), level);
		if (!medium.isWorthTheSame(big)) {
			return List.of(small, medium, big);
		}
		Kind adult = sample("", () -> create(level, type), level);
		Kind baby = sample("baby", () -> {
			LivingEntity mob = create(level, type);
			if (mob instanceof Mob young) {
				young.setBaby(true);
			}
			return mob;
		}, level);
		return adult.isWorthTheSame(baby) || baby.most == 0 ? List.of(adult) : List.of(adult, baby);
	}

	/** A new mob each time, because baby zombies are worth more each time they are asked. */
	private static Kind sample(String name, Supplier<@Nullable LivingEntity> mobs, ServerLevel level) {
		int least = Integer.MAX_VALUE;
		int most = 0;
		for (int i = 0; i < SAMPLES; i++) {
			LivingEntity mob = mobs.get();
			int points = mob == null || !mob.shouldDropExperience() ? 0 : Math.max(0, mob.getExperienceReward(level, null));
			least = Math.min(least, points);
			most = Math.max(most, points);
		}
		return new Kind(name, least, most);
	}

	private static @Nullable LivingEntity create(ServerLevel level, EntityType<?> type) {
		return type.create(level, EntitySpawnReason.COMMAND) instanceof LivingEntity mob ? mob : null;
	}

	/** By loading it, because the class of slimes has moved between Minecraft versions. */
	private static @Nullable LivingEntity withSize(@Nullable LivingEntity mob, int size) {
		if (mob != null) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("Size", size - 1);
			mob.load(TagValueInput.create(ProblemReporter.DISCARDING, mob.registryAccess(), tag));
		}
		return mob;
	}
}
