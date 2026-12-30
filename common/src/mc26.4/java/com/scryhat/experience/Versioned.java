package com.scryhat.experience;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Collection;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;

/** What differs between Minecraft versions. 26.4 replaced Brigadier's argument types with its own. */
final class Versioned {
	private Versioned() {
	}

	static ArgumentType<Double> number() {
		return DoubleArgument.doubleArg();
	}

	static double number(CommandContext<CommandSourceStack> context, String name) {
		return DoubleArgument.getDouble(context, name);
	}

	static ArgumentType<Integer> wholeNumber(int min, int max) {
		return IntegerArgument.integer(min, max);
	}

	static int wholeNumber(CommandContext<CommandSourceStack> context, String name) {
		return IntegerArgument.getInteger(context, name);
	}

	static ArgumentType<String> word() {
		return StringArgument.word();
	}

	static String word(CommandContext<CommandSourceStack> context, String name) {
		return StringArgument.getString(context, name);
	}

	/** Suggests those of the texts that have what is typed so far in them. The client asks the server. */
	static SuggestionProvider<CommandSourceStack> suggestions(Supplier<Collection<String>> texts) {
		ServerOnlyCustomSuggestion suggestion = (server, context, builder) -> {
			texts.get().stream().filter(text -> text.contains(builder.getRemaining())).forEach(builder::suggest);
			return builder.buildFuture();
		};
		return suggestion.toBrigadier();
	}

	/** The check itself and not a lambda around it: Fabric API refuses those on 26.4, as clients are told of the check. */
	static Predicate<CommandSourceStack> operators() {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
	}
}
