package com.scryhat.experience;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.ExperienceCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/**
 * The settings are for the whole world, and tests run at the same time. So each test that changes them changes them back
 * before its tick is over: see {@link #with}.
 */
public class ExperienceGameTests {
	@GameTest
	public void startsAsTheBaseGame(GameTestHelper helper) {
		helper.assertTrue(Experience.settings().hasVanillaCosts(), "levels don't cost what they do in the base game");
		ServerPlayer player = player(helper);
		pickUp(helper, player, 7);
		assertEquals(helper, 1, player.experienceLevel, "level after 7 points");
		helper.succeed();
	}

	/** Our version of the base game's formula has to stay the same as the game's. */
	@GameTest
	public void vanillaFormulaIsTheSame(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		for (int level = 0; level <= 1000; level++) {
			player.experienceLevel = level;
			assertEquals(helper, player.getXpNeededForNextLevel(), Settings.VANILLA.cost(level), "cost of level " + level);
		}
		helper.succeed();
	}

	@GameTest
	public void costsOfTheModes(GameTestHelper helper) {
		assertCosts(helper, mode("vanilla").with(number(200), "modes", "vanilla", "cost_percent"), 14, 224, 584, 1484);
		assertCosts(helper, mode("linear"), 7, 97, 157, 307);
		assertCosts(helper, mode("linear").with(number(0), "modes", "linear", "added_per_level"), 7, 7, 7, 7);
		assertCosts(helper, mode("compounding"), 7, 93, 521, 38_703);
		assertCosts(helper, mode("soft_cap"), 7, 112, 753, 88_452);
		assertEquals(helper, Settings.HIGHEST_COST, mode("compounding").cost(Integer.MAX_VALUE), "the highest cost");
		helper.succeed();
	}

	private static void assertCosts(GameTestHelper helper, Settings settings, int at0, int at30, int at50, int at100) {
		with(settings, () -> {
			ServerPlayer player = player(helper);
			int[] levels = {0, 30, 50, 100};
			int[] costs = {at0, at30, at50, at100};
			for (int i = 0; i < levels.length; i++) {
				player.experienceLevel = levels[i];
				assertEquals(helper, costs[i], player.getXpNeededForNextLevel(), settings.mode() + ", level " + levels[i]);
			}
		});
	}

	@GameTest
	public void checkSaysWhatCostsTheMost(GameTestHelper helper) {
		List<String> lines = ScalingCommand.comparison(mode("compounding").with(number(50), "modes", "compounding", "growth_percent"), 3);
		helper.assertTrue(lines.equals(List.of("Points to earn back 3 spent levels (vanilla):",
				"From level 10: 568 (69)",
				"From level 30: 1,889,103 (306)",
				"From level 50: 30,000,000 max (822)",
				"From level 100: 30,000,000 max (2,172)",
				"3 levels is the usual price of a top enchantment",
				"max: a level never costs more than 10,000,000 points")), "wrong comparison: " + lines);
		helper.assertTrue(ScalingCommand.comparison(Settings.VANILLA, 3).stream().noneMatch(line -> line.contains("max")),
				"the base game's costs have a max");
		helper.succeed();
	}

	/** What the mod is for: with a soft cap, saving levels up takes far more points than spending them early. */
	@GameTest
	public void softCapStopsHoarding(GameTestHelper helper) {
		assertEquals(helper, 500, levelAfter(helper, Settings.VANILLA, 1_050_000), "level from a farm in the base game");
		assertEquals(helper, 30, levelAfter(helper, mode("soft_cap"), 1_395), "level 30 costs what it does in the base game");
		int level = levelAfter(helper, mode("soft_cap"), 1_050_000);
		helper.assertTrue(level > 90 && level < 110, "level from a farm with a soft cap: " + level);
		// Paying 3 levels and earning them back.
		with(mode("soft_cap"), () -> {
			ServerPlayer player = player(helper);
			player.giveExperienceLevels(50);
			player.giveExperienceLevels(-3);
			assertEquals(helper, 47, player.experienceLevel, "level after spending 3");
			int points = player.getXpNeededForNextLevel();
			player.giveExperiencePoints(points);
			assertEquals(helper, 48, player.experienceLevel, "level after earning one back");
		});
		helper.succeed();
	}

	private static int levelAfter(GameTestHelper helper, Settings settings, int points) {
		int[] level = new int[1];
		with(settings, () -> {
			ServerPlayer player = player(helper);
			player.giveExperiencePoints(points);
			level[0] = player.experienceLevel;
		});
		return level[0];
	}

	/** Without a limit, the base game's code never finishes this. */
	@GameTest
	public void hugeAmountsDoNotHang(GameTestHelper helper) {
		Settings cheapest = mode("linear").with(number(1), "modes", "linear", "first_level")
				.with(number(0), "modes", "linear", "added_per_level");
		helper.assertTrue(levelAfter(helper, cheapest, Integer.MAX_VALUE) >= 1_000_000, "too few levels");
		levelAfter(helper, mode("vanilla").with(number(1), "modes", "vanilla", "cost_percent"), Integer.MAX_VALUE);
		levelAfter(helper, mode("compounding"), Integer.MAX_VALUE);
		helper.succeed();
	}

	/** Single points still count when levels cost the most that they can. */
	@GameTest
	public void singlePointsCountAtTheHighestCost(GameTestHelper helper) {
		with(mode("compounding"), () -> {
			ServerPlayer player = player(helper);
			player.experienceLevel = 1000;
			player.experienceProgress = 0.9F;
			player.giveExperiencePoints(1);
			helper.assertTrue(player.experienceProgress > 0.9F, "a point did nothing");
		});
		helper.succeed();
	}

	@GameTest
	public void gain(GameTestHelper helper) {
		with(Settings.VANILLA.with(number(50), "gain_percent"), () -> {
			ServerPlayer player = player(helper);
			pickUp(helper, player, 100);
			assertEquals(helper, 50, player.totalExperience, "half of an orb");
			new AdvancementRewards.Builder().addExperience(100).build().grant(player);
			assertEquals(helper, 100, player.totalExperience, "half of an advancement's points");
			player.giveExperiencePoints(100);
			assertEquals(helper, 200, player.totalExperience, "commands give all of it");
		});
		with(Settings.VANILLA.with(number(0), "gain_percent"), () -> {
			ServerPlayer player = player(helper);
			pickUp(helper, player, 100);
			assertEquals(helper, 0, player.totalExperience, "no points");
		});
		with(Settings.VANILLA.with(number(250), "gain_percent"), () -> {
			ServerPlayer player = player(helper);
			pickUp(helper, player, 100);
			assertEquals(helper, 250, player.totalExperience, "more points");
		});
		helper.succeed();
	}

	/** Most orbs are only a few points, so half of 1 point can't always be 0 or 1. */
	@GameTest
	public void fractionsAverageOut(GameTestHelper helper) {
		with(Settings.VANILLA.with(number(25), "gain_percent"), () -> {
			RandomSource random = RandomSource.create(1);
			int points = 0;
			for (int i = 0; i < 100_000; i++) {
				points += Experience.gained(1, random);
			}
			helper.assertTrue(Math.abs(points - 25_000) < 1_000, "25% of 100000 single points: " + points);
		});
		helper.succeed();
	}

	@GameTest
	public void commands(GameTestHelper helper) {
		with(Settings.VANILLA, () -> {
			run(helper, "experience scaling gain 40");
			run(helper, "xp scaling mode soft_cap");
			run(helper, "experience scaling set soft_cap.growth_percent 12.5");
			Settings settings = Experience.settings();
			helper.assertTrue(settings.gainPercent() == 40 && settings.mode() == Mode.SOFT_CAP
					&& settings.number(Mode.SOFT_CAP, "growth_percent") == 12.5, "the commands did not work: " + settings.toJson());
			run(helper, "experience scaling set soft_cap.growth_percent -1");
			run(helper, "experience scaling gain -5");
			run(helper, "experience scaling set soft_cap.nothing 1");
			// Without the permissions of an operator.
			MinecraftServer server = helper.getLevel().getServer();
			CommandSourceStack anyone = server.createCommandSourceStack().withPermission(PermissionSet.NO_PERMISSIONS);
			server.getCommands().performPrefixedCommand(anyone, "experience scaling reset");
			helper.assertTrue(Experience.settings().toJson().equals(settings.toJson()), "changed by something that isn't allowed");
			run(helper, "experience scaling");
			run(helper, "experience scaling check");
			run(helper, "experience scaling reset");
			helper.assertTrue(Experience.settings().toJson().equals(Settings.VANILLA.toJson()), "reset did not work");
		});
		CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
		ExperienceCommand.register(dispatcher);
		ScalingCommand.register(dispatcher);
		helper.assertTrue(dispatcher.getRoot().getChild("experience").getChild("add") != null, "the base game's command is gone");
		helper.succeed();
	}

	@GameTest
	public void settingsFile(GameTestHelper helper) {
		Path file = helper.getLevel().getServer().getWorldPath(LevelResource.ROOT).resolve("scryhatexperience.json");
		with(Settings.VANILLA, () -> {
			try {
				run(helper, "experience scaling mode compounding");
				Experience.use(Settings.VANILLA);
				SettingsStore.reload();
				helper.assertTrue(Experience.settings().mode() == Mode.COMPOUNDING, "the mode wasn't saved");
				// A typo changes nothing, and the file is kept.
				Files.writeString(file, "{ oops");
				SettingsStore.reload();
				helper.assertTrue(Experience.settings().mode() == Mode.COMPOUNDING, "a typo changed the settings");
				run(helper, "experience scaling reset");
				Path broken = file.resolveSibling("scryhatexperience.json.broken");
				helper.assertTrue(Files.readString(broken).equals("{ oops"), "the broken file wasn't kept");
				Files.delete(broken);
				helper.assertTrue(JsonParser.parseString(Files.readString(file)).equals(Settings.VANILLA.toJson()), "not reset");
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		});
		helper.succeed();
	}

	@GameTest
	public void problemsInSettings(GameTestHelper helper) {
		List<String> problems = new ArrayList<>();
		Settings settings = Settings.parse("""
				{
					// Comments are fine.
					"gain_percent": "lots",
					"mode": "linear",
					"nothing": 1,
					"modes": { "linear": { "first_level": -5, "last_level": 1 }, "circular": {}, "compounding": 3 }
				}""", problems::add);
		assertEquals(helper, 6, problems.size(), "problems: " + problems);
		helper.assertTrue(settings.mode() == Mode.LINEAR && settings.gainPercent() == 100
				&& settings.number(Mode.LINEAR, "first_level") == 1, "wrong settings: " + settings.toJson());
		helper.succeed();
	}

	@GameTest
	public void checkWithAnotherNumberOfLevels(GameTestHelper helper) {
		List<String> one = ScalingCommand.comparison(Settings.VANILLA, 1);
		helper.assertTrue(one.equals(List.of("Points to earn back 1 spent level (vanilla):",
				"From level 10: 25 (25)", "From level 30: 107 (107)", "From level 50: 283 (283)", "From level 100: 733 (733)")),
				"wrong comparison for 1 level: " + one);
		// Nobody can spend 40 levels at level 10 or 30.
		List<String> forty = ScalingCommand.comparison(Settings.VANILLA, 40);
		helper.assertTrue(forty.size() == 3 && forty.get(1).equals("From level 50: 5,185 (5,185)"),
				"wrong comparison for 40 levels: " + forty);
		helper.succeed();
	}

	@GameTest
	public void numbersForPeople(GameTestHelper helper) {
		List<String> shown = List.of(Settings.show(0), Settings.show(999), Settings.show(12.5), Settings.show(1000), Settings.show(12_345.75));
		helper.assertTrue(shown.equals(List.of("0", "999", "12.5", "1,000", "12,345.75")), "wrong numbers: " + shown);
		// Not in the file, where commas would break it.
		String text = Settings.VANILLA.with(number(5000), "modes", "linear", "first_level").toText();
		helper.assertTrue(text.contains("\"first_level\": 5000"), "wrong file: " + text);
		helper.succeed();
	}

	@GameTest
	public void mobs(GameTestHelper helper) {
		assertMob(helper, "creeper", "Creeper: 5 points");
		assertMob(helper, "cow", "Cow: 1 to 3 points");
		assertMob(helper, "zombie", "Zombie: 5 points", "Zombie (baby): 12 points");
		assertMob(helper, "slime", "Slime (small): 1 point", "Slime (medium): 2 points", "Slime (big): 4 points");
		assertMob(helper, "wither", "Wither: 50 points");
		assertMob(helper, "ender_dragon", "Ender Dragon (first kill): 12,000 points", "Ender Dragon (after that): 500 points");
		assertMob(helper, "villager", "Villager: no experience");
		with(Settings.VANILLA.with(number(50), "gain_percent"), () ->
				assertMob(helper, "creeper", "Creeper: 5 points, 2.5 with the gain of 50%"));
		// None of them can be a problem.
		ServerPlayer player = player(helper);
		for (String id : MobExperience.ids()) {
			helper.assertTrue(!MobExperience.describe(helper.getLevel(), type(id), player).isEmpty(), "nothing about " + id);
		}
		helper.assertTrue(MobExperience.ids().contains("minecraft:zombie") && !MobExperience.ids().contains("minecraft:player")
				&& !MobExperience.ids().contains("minecraft:arrow"), "wrong mobs: " + MobExperience.ids());
		helper.succeed();
	}

	@GameTest
	public void killsForTheNextLevel(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.experienceLevel = 30;
		player.experienceProgress = 0.5F;
		// 56 of 112 points are left.
		assertKills(helper, player, "creeper", "Creeper: 5 points. Your next level takes about 12 kills");
		with(mode("soft_cap").with(number(200), "gain_percent"), () -> {
			player.experienceLevel = 50;
			// Half of 753 points, at 10 a kill.
			assertKills(helper, player, "creeper", "Creeper: 5 points, 10 with the gain of 200%. Your next level takes about 38 kills");
		});
		with(Settings.VANILLA.with(number(0), "gain_percent"), () ->
				assertKills(helper, player, "creeper", "Creeper: 5 points, 0 with the gain of 0%"));
		helper.succeed();
	}

	private static void assertMob(GameTestHelper helper, String id, String... expected) {
		assertKills(helper, null, id, expected);
	}

	private static void assertKills(GameTestHelper helper, @Nullable ServerPlayer player, String id, String... expected) {
		List<String> lines = MobExperience.describe(helper.getLevel(), type(id), player);
		helper.assertTrue(lines.equals(List.of(expected)), "wrong for " + id + ": " + lines);
	}

	private static EntityType<?> type(String id) {
		return BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(id)).orElseThrow();
	}

	private static Settings mode(String id) {
		return Settings.VANILLA.with(new JsonPrimitive(id), "mode");
	}

	private static JsonPrimitive number(double number) {
		return Settings.toJson(number);
	}

	private static ServerPlayer player(GameTestHelper helper) {
		return FakePlayer.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "tester"));
	}

	private static void pickUp(GameTestHelper helper, ServerPlayer player, int points) {
		player.takeXpDelay = 0;
		new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), points).playerTouch(player);
	}

	private static void with(Settings settings, Runnable test) {
		Settings before = Experience.settings();
		Experience.use(settings);
		try {
			test.run();
		} finally {
			Experience.use(before);
		}
	}

	private static void run(GameTestHelper helper, String command) {
		MinecraftServer server = helper.getLevel().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
	}

	private static void assertEquals(GameTestHelper helper, int expected, int actual, String what) {
		helper.assertTrue(expected == actual, what + ": expected " + expected + ", got " + actual);
	}
}
