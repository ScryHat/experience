package com.scryhat.experience;

import net.minecraft.util.RandomSource;

/** Which {@link Settings} apply, and experience by them. */
public final class Experience {
	public static final String MOD_ID = "scryhatexperience";
	/** The game has 24 bits of precision for progress to the next level. With more levels at once, it could count forever. */
	private static final int MOST_LEVELS_AT_ONCE = 1 << 20;

	private static volatile Settings settings = Settings.VANILLA;

	private Experience() {
	}

	/** The settings of the world. The base game's while there is none. */
	public static Settings settings() {
		return settings;
	}

	static void use(Settings changed) {
		settings = changed;
	}

	/**
	 * For the mixins: the points that a player gets, of those that the base game gives.
	 * Fractions become a chance for one more point. Otherwise half of a 1 point orb would always be nothing, or always all of it.
	 */
	public static int gained(int points, RandomSource random) {
		double percent = settings.gainPercent();
		if (percent == 100 || points <= 0) {
			return points;
		}
		double exact = Math.min(points * percent / 100, Integer.MAX_VALUE);
		int whole = (int) exact;
		return random.nextDouble() < exact - whole ? whole + 1 : whole;
	}

	/** For the mixin: what the next level costs. */
	public static int cost(int level, int vanilla) {
		Settings current = settings;
		return current.hasVanillaCosts() ? vanilla : current.cost(level);
	}

	/**
	 * For the mixin: the points to give at once. The base game only works with huge amounts because its levels keep getting
	 * more expensive, and ours don't have to.
	 */
	public static int limit(int points, int cost) {
		return settings.hasVanillaCosts() ? points : (int) Math.min(points, (long) cost * MOST_LEVELS_AT_ONCE);
	}
}
