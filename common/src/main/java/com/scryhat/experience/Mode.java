package com.scryhat.experience;

import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;
import org.jspecify.annotations.Nullable;

/** The ways to decide what a level costs. Each has numbers of its own, which {@link Settings} keep. */
public enum Mode {
	/** The base game's, optionally with every level cheaper or more expensive. */
	VANILLA("base game", new Value("cost_percent", 100, 1, 10_000)) {
		@Override
		double cost(int level, ToDoubleFunction<String> number) {
			return vanilla(level) * number.applyAsDouble("cost_percent") / 100;
		}
	},
	/** Each level costs the same amount more than the last. With 0 more, all levels cost the same. */
	LINEAR("each level costs a fixed amount more than the last",
			new Value("first_level", 7, 1, 100_000), new Value("added_per_level", 3, 0, 100_000)) {
		@Override
		double cost(int level, ToDoubleFunction<String> number) {
			return number.applyAsDouble("first_level") + number.applyAsDouble("added_per_level") * level;
		}
	},
	/** Each level costs a percentage more than the last. */
	COMPOUNDING("each level costs a percentage more than the last",
			new Value("first_level", 7, 1, 100_000), new Value("growth_percent", 9, 0, 1000)) {
		@Override
		double cost(int level, ToDoubleFunction<String> number) {
			return number.applyAsDouble("first_level") * grown(number, level);
		}
	},
	/** The base game's up to some level. After that, each level costs a percentage more than the last. */
	SOFT_CAP("base game up to a level, then each level costs a percentage more than the last",
			new Value("start_level", 30, 0, 10_000), new Value("growth_percent", 10, 0, 1000)) {
		@Override
		double cost(int level, ToDoubleFunction<String> number) {
			int start = (int) number.applyAsDouble("start_level");
			return level <= start ? vanilla(level) : vanilla(start) * grown(number, level - start);
		}
	};

	private final String id = name().toLowerCase(Locale.ROOT);
	private final String description;
	private final List<Value> numbers;

	Mode(String description, Value... numbers) {
		this.description = description;
		this.numbers = List.of(numbers);
	}

	/** The name in the settings and commands, such as {@code soft_cap}. */
	public String id() {
		return id;
	}

	String description() {
		return description;
	}

	List<Value> numbers() {
		return numbers;
	}

	/** The points it takes to get from this level to the next, not rounded or limited. */
	abstract double cost(int level, ToDoubleFunction<String> number);

	/** The base game's, from {@code Player.getXpNeededForNextLevel}. */
	static double vanilla(int level) {
		if (level >= 30) {
			return 112 + (level - 30) * 9.0;
		}
		return level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
	}

	private static double grown(ToDoubleFunction<String> number, int levels) {
		return Math.pow(1 + number.applyAsDouble("growth_percent") / 100, levels);
	}

	static @Nullable Mode byId(String id) {
		for (Mode mode : Mode.values()) {
			if (mode.id.equals(id)) {
				return mode;
			}
		}
		return null;
	}
}
