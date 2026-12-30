package com.scryhat.experience;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

/**
 * {@code /experience scaling}, which changes the {@link Settings} of the world while playing. It is added to the base game's
 * {@code /experience}, so it also works as {@code /xp scaling}, and is for operators as well.
 */
public final class ScalingCommand {
	private static final int[] EXAMPLE_LEVELS = {10, 30, 50, 100};
	/** What the best enchantments cost at an enchanting table. */
	static final int TOP_ENCHANTMENT = 3;

	private ScalingCommand() {
	}

	@FunctionalInterface
	private interface Action {
		void run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, IOException;
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> modes = Commands.literal("mode");
		for (Mode mode : Mode.values()) {
			modes.then(does(Commands.literal(mode.id()), context ->
					change(context, "Levels: " + mode.id() + " (" + mode.description() + ")", new JsonPrimitive(mode.id()), "mode")));
		}
		// Brigadier adds this to the command of the same name that is there already.
		dispatcher.register(Commands.literal("experience").requires(Versioned.operators())
				.then(does(Commands.literal("scaling"), ScalingCommand::show)
						.then(Commands.literal("gain").then(does(Commands.argument("percent", Versioned.number()), context -> {
							double percent = Versioned.number(context, "percent");
							change(context, "Players gain " + Settings.show(percent) + "% experience", Settings.toJson(percent),
									Settings.GAIN.id());
						})))
						.then(modes)
						.then(Commands.literal("set").then(Commands.argument("value", Versioned.word())
								.suggests(Versioned.suggestions(() -> numbers().keySet()))
								.then(does(Commands.argument("number", Versioned.number()), ScalingCommand::set))))
						.then(does(Commands.literal("check"), context -> check(context, TOP_ENCHANTMENT))
								.then(does(Commands.argument("levels", Versioned.wholeNumber(1, EXAMPLE_LEVELS[EXAMPLE_LEVELS.length - 1])),
										context -> check(context, Versioned.wholeNumber(context, "levels")))))
						.then(Commands.literal("mob").then(does(Commands.argument("mob", IdentifierArgument.id())
								.suggests(Versioned.suggestions(MobExperience::ids)), ScalingCommand::mob)))
						.then(does(Commands.literal("reset"), context -> {
							SettingsStore.get().change(Settings.VANILLA);
							say(context, "Experience is the base game's again, and all modes have their starting values");
						}))));
	}

	private static <T extends ArgumentBuilder<CommandSourceStack, T>> T does(T node, Action action) {
		return node.executes(context -> {
			try {
				action.run(context);
				return 1;
			} catch (IOException e) {
				throw error("Can't write the settings: " + e);
			}
		});
	}

	/** The numbers that {@code set} can change, such as {@code soft_cap.start_level}, and where they are. */
	private static Map<String, String[]> numbers() {
		Map<String, String[]> numbers = new LinkedHashMap<>();
		for (Mode mode : Mode.values()) {
			mode.numbers().forEach(value -> numbers.put(mode.id() + "." + value.id(), new String[] {"modes", mode.id(), value.id()}));
		}
		return numbers;
	}

	private static void set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, IOException {
		String name = Versioned.word(context, "value");
		String[] path = numbers().get(name);
		if (path == null) {
			throw error("There is no value " + name + ". There are: " + String.join(", ", numbers().keySet()));
		}
		double number = Versioned.number(context, "number");
		String mode = Experience.settings().mode().id();
		change(context, name + ": " + Settings.show(number) + (path[1].equals(mode) ? "" : " (not in use: the mode is " + mode + ")"),
				Settings.toJson(number), path);
	}

	/** Changes one thing, or says why it can't be that. */
	private static void change(CommandContext<CommandSourceStack> context, String message, JsonElement value, String... path)
			throws CommandSyntaxException, IOException {
		StringBuilder problem = new StringBuilder();
		Settings.read(Settings.nested(value, path), found -> problem.append(problem.isEmpty() ? "" : ", ").append(found));
		if (!problem.isEmpty()) {
			throw error("Not changed: " + problem);
		}
		SettingsStore.get().change(Experience.settings().with(value, path));
		say(context, message);
	}

	private static void show(CommandContext<CommandSourceStack> context) {
		Settings settings = Experience.settings();
		Mode mode = settings.mode();
		tell(context, "Players gain " + Settings.show(settings.gainPercent()) + "% experience");
		tell(context, "Levels: " + mode.id() + " (" + mode.description() + ")" + mode.numbers().stream()
				.map(value -> ", " + value.id() + " " + Settings.show(settings.number(mode, value.id()))).collect(Collectors.joining()));
		if (SettingsStore.get().isBroken()) {
			tell(context, "The world's " + Experience.MOD_ID + ".json can't be read. See the log. "
					+ "Changing anything here replaces it, and keeps a copy.");
		}
	}

	private static void check(CommandContext<CommandSourceStack> context, int spent) {
		comparison(Experience.settings(), spent).forEach(line -> tell(context, line));
	}

	/** What it takes to earn spent levels back, which is what decides whether saving up is worth it. */
	static List<String> comparison(Settings settings, int spent) {
		List<String> lines = new ArrayList<>();
		lines.add("Points to earn back " + spent + " spent level" + (spent == 1 ? "" : "s") + " (vanilla):");
		boolean anyAtMost = false;
		for (int level : EXAMPLE_LEVELS) {
			if (level < spent) {
				// Nobody can spend more levels than they have.
				continue;
			}
			long cost = 0;
			long vanilla = 0;
			for (int below = level - spent; below < level; below++) {
				cost += settings.cost(below);
				vanilla += Settings.VANILLA.cost(below);
			}
			// Otherwise it looks like a mistake that higher levels cost the same.
			boolean atMost = settings.cost(level - 1) == Settings.HIGHEST_COST;
			anyAtMost |= atMost;
			lines.add("From level " + level + ": " + Settings.show(cost) + (atMost ? " max" : "") + " (" + Settings.show(vanilla) + ")");
		}
		if (spent == TOP_ENCHANTMENT) {
			lines.add(spent + " levels is the usual price of a top enchantment");
		}
		if (anyAtMost) {
			lines.add("max: a level never costs more than " + Settings.show(Settings.HIGHEST_COST) + " points");
		}
		if (settings.gainPercent() != 100) {
			lines.add("Players also gain " + Settings.show(settings.gainPercent()) + "% of the base game's points");
		}
		return lines;
	}

	private static void mob(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Identifier id = IdentifierArgument.getId(context, "mob");
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).filter(MobExperience::isMob).orElse(null);
		if (type == null) {
			throw error(id + " isn't a mob");
		}
		CommandSourceStack source = context.getSource();
		MobExperience.describe(source.getLevel(), type, source.getPlayer()).forEach(line -> tell(context, line));
	}

	private static void tell(CommandContext<CommandSourceStack> context, String message) {
		context.getSource().sendSuccess(() -> Component.literal(message), false);
	}

	/** Like {@link #tell}, but other operators see it too, because something changed. */
	private static void say(CommandContext<CommandSourceStack> context, String message) {
		context.getSource().sendSuccess(() -> Component.literal(message), true);
	}

	private static CommandSyntaxException error(String message) {
		return new SimpleCommandExceptionType(Component.literal(message)).create();
	}
}
