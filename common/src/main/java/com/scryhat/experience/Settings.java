package com.scryhat.experience;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** How much experience players gain, the {@link Mode}, and the numbers of all modes. It never changes: {@link #with} makes another one. */
public final class Settings {
	static final Value GAIN = new Value("gain_percent", 100, 0, 10_000);
	/**
	 * The most that a level can cost. The game keeps progress to the next level as a fraction, which is too coarse to
	 * notice single points if levels cost much more than this.
	 */
	static final int HIGHEST_COST = 10_000_000;

	private static final String MODE = "mode";
	private static final String MODES = "modes";
	private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** The base game's experience, and the starting values of the modes that aren't in use. */
	public static final Settings VANILLA = new Settings();

	private Mode mode = Mode.VANILLA;
	private double gain = GAIN.normal();
	private final Map<Mode, Map<String, Double>> numbers = new EnumMap<>(Mode.class);

	private Settings() {
		for (Mode mode : Mode.values()) {
			Map<String, Double> values = new LinkedHashMap<>();
			mode.numbers().forEach(value -> values.put(value.id(), value.normal()));
			numbers.put(mode, values);
		}
	}

	public Mode mode() {
		return mode;
	}

	/** How much of the base game's experience players gain. 100 is all of it. */
	public double gainPercent() {
		return gain;
	}

	double number(Mode mode, String id) {
		return numbers.get(mode).get(id);
	}

	/** Whether levels cost exactly what they do in the base game, so that its own code can decide. */
	public boolean hasVanillaCosts() {
		return mode == Mode.VANILLA && number(Mode.VANILLA, "cost_percent") == 100;
	}

	/** The points it takes to get from this level to the next. */
	public int cost(int level) {
		double cost = mode.cost(Math.max(level, 0), id -> number(mode, id));
		return (int) Math.clamp(Math.round(cost), 1L, HIGHEST_COST);
	}

	/** These settings with one thing changed. */
	Settings with(JsonElement value, String... path) {
		JsonObject json = toJson();
		merge(json, nested(value, path));
		return read(json, problem -> { });
	}

	/** Like the settings file, but with only one thing in it. */
	static JsonObject nested(JsonElement value, String... path) {
		JsonElement json = value;
		for (int i = path.length - 1; i >= 0; i--) {
			JsonObject parent = new JsonObject();
			parent.add(path[i], json);
			json = parent;
		}
		return json.getAsJsonObject();
	}

	private static void merge(JsonObject into, JsonObject changes) {
		changes.entrySet().forEach(entry -> {
			if (entry.getValue().isJsonObject() && into.has(entry.getKey())) {
				merge(into.getAsJsonObject(entry.getKey()), entry.getValue().getAsJsonObject());
			} else {
				into.add(entry.getKey(), entry.getValue());
			}
		});
	}

	/**
	 * Reads settings. What is missing gets its starting value, and so does what makes no sense.
	 *
	 * @param problems told about what makes no sense
	 * @throws JsonParseException if it isn't JSON at all
	 */
	static Settings parse(String text, Consumer<String> problems) {
		// Lenient, so comments are fine.
		JsonElement json = JsonParser.parseString(text);
		if (!json.isJsonObject()) {
			throw new JsonParseException("Expected { ... }");
		}
		return read(json.getAsJsonObject(), problems);
	}

	static Settings read(JsonObject json, Consumer<String> problems) {
		Settings settings = new Settings();
		json.entrySet().forEach(entry -> {
			String key = entry.getKey();
			JsonElement value = entry.getValue();
			if (key.equals(MODE)) {
				Mode mode = value.isJsonPrimitive() ? Mode.byId(value.getAsString()) : null;
				if (mode == null) {
					problems.accept("there is no mode " + value);
				} else {
					settings.mode = mode;
				}
			} else if (key.equals(GAIN.id())) {
				settings.gain = number(key, value, GAIN, problems);
			} else if (key.equals(MODES)) {
				object(key, value, problems).entrySet().forEach(e -> settings.readMode(e.getKey(), e.getValue(), problems));
			} else {
				problems.accept("there is no setting \"" + key + "\"");
			}
		});
		return settings;
	}

	private void readMode(String id, JsonElement json, Consumer<String> problems) {
		Mode mode = Mode.byId(id);
		if (mode == null) {
			problems.accept("there is no mode \"" + id + "\"");
			return;
		}
		object(id, json, problems).entrySet().forEach(entry -> {
			List<Value> known = mode.numbers().stream().filter(value -> value.id().equals(entry.getKey())).toList();
			if (known.isEmpty()) {
				problems.accept(id + " has no \"" + entry.getKey() + "\"");
			} else {
				numbers.get(mode).put(entry.getKey(), number(id + " " + entry.getKey(), entry.getValue(), known.getFirst(), problems));
			}
		});
	}

	private static double number(String what, JsonElement json, Value limits, Consumer<String> problems) {
		if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber() || !Double.isFinite(json.getAsDouble())) {
			problems.accept(what + " has to be a number, not " + json);
			return limits.normal();
		}
		double value = json.getAsDouble();
		if (value < limits.min() || value > limits.max()) {
			problems.accept(what + " has to be from " + show(limits.min()) + " to " + show(limits.max()));
		}
		return Math.clamp(value, limits.min(), limits.max());
	}

	private static JsonObject object(String what, JsonElement json, Consumer<String> problems) {
		if (json.isJsonObject()) {
			return json.getAsJsonObject();
		}
		problems.accept(what + " has to be { ... }, not " + json);
		return new JsonObject();
	}

	/** Everything, starting values included, so that the file shows what there is to change. */
	JsonObject toJson() {
		JsonObject json = new JsonObject();
		json.add(GAIN.id(), toJson(gain));
		json.addProperty(MODE, mode.id());
		JsonObject modes = new JsonObject();
		numbers.forEach((mode, values) -> {
			JsonObject object = new JsonObject();
			values.forEach((id, value) -> object.add(id, toJson(value)));
			modes.add(mode.id(), object);
		});
		json.add(MODES, modes);
		return json;
	}

	/** 4 instead of 4.0. */
	static JsonPrimitive toJson(double value) {
		return value == Math.rint(value) && Math.abs(value) < 1e9 ? new JsonPrimitive((long) value) : new JsonPrimitive(value);
	}

	/** For people: 10,000 instead of 10000, the same in every language. The settings file and commands need it without commas. */
	static String show(double value) {
		return new DecimalFormat("#,##0.##########", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
	}

	/** For people. */
	String toText() {
		return PRETTY.toJson(toJson()).replace("  ", "\t") + "\n";
	}
}
