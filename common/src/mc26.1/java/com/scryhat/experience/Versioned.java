package com.scryhat.experience;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Collection;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** What differs between Minecraft versions. 26.4 replaced Brigadier's argument types with its own. */
final class Versioned {
	private Versioned() {
	}

	static ArgumentType<Double> number() {
		return DoubleArgumentType.doubleArg();
	}

	static double number(CommandContext<CommandSourceStack> context, String name) {
		return DoubleArgumentType.getDouble(context, name);
	}

	static ArgumentType<Integer> wholeNumber(int min, int max) {
		return IntegerArgumentType.integer(min, max);
	}

	static int wholeNumber(CommandContext<CommandSourceStack> context, String name) {
		return IntegerArgumentType.getInteger(context, name);
	}

	static ArgumentType<String> word() {
		return StringArgumentType.word();
	}

	static String word(CommandContext<CommandSourceStack> context, String name) {
		return StringArgumentType.getString(context, name);
	}

	/** Suggests those of the texts that have what is typed so far in them. The client asks the server. */
	static SuggestionProvider<CommandSourceStack> suggestions(Supplier<Collection<String>> texts) {
		return (context, builder) -> {
			texts.get().stream().filter(text -> text.contains(builder.getRemaining())).forEach(builder::suggest);
			return builder.buildFuture();
		};
	}

	/** The check itself and not a lambda around it: Fabric API refuses those on 26.4, as clients are told of the check. */
	static Predicate<CommandSourceStack> operators() {
		return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
	}
}
