package com.customworldgen.rules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static com.customworldgen.CustomWorldGen.LOGGER;

/**
 * Reading and writing rule sets as JSON.
 *
 * <p>Deliberately uses the same {@link WorldRules#CODEC} that persists rules inside the world, so
 * an exported file and the copy stored in {@code level.dat} are the same shape — export, hand-edit,
 * re-import and share all round-trip without a second serialisation format to keep in sync.
 */
public final class RulesIO {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private RulesIO() {
    }

    /** {@code config/customworldgen/presets} — created on demand. */
    public static Path presetsDir() {
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("customworldgen").resolve("presets");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOGGER.warn("Could not create presets directory {}", dir, e);
        }
        return dir;
    }

    public static String toJson(WorldRules rules) {
        DataResult<JsonElement> result = WorldRules.CODEC.encodeStart(JsonOps.INSTANCE, rules);
        JsonElement json = result.resultOrPartial(err -> LOGGER.error("Failed to encode rules: {}", err))
                .orElseThrow(() -> new IllegalStateException("Rules could not be encoded"));
        return GSON.toJson(json);
    }

    /**
     * Parses a rule set. Returns an error rather than throwing so the editor can show the user a
     * message instead of dropping them out of the world creation flow.
     */
    public static DataResult<WorldRules> fromJson(String text) {
        JsonElement json;
        try {
            json = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            return DataResult.error(() -> "Not valid JSON: " + e.getMessage());
        }
        return WorldRules.CODEC.parse(JsonOps.INSTANCE, json).map(WorldRules::sanitised);
    }

    public static DataResult<WorldRules> load(Path file) {
        try {
            return fromJson(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return DataResult.error(() -> "Could not read " + file.getFileName() + ": " + e.getMessage());
        }
    }

    /** Writes to {@code presets/<name>.json}, returning the file written. */
    public static Path save(WorldRules rules, String name) throws IOException {
        Path file = presetsDir().resolve(sanitiseFileName(name) + ".json");
        Files.writeString(file, toJson(rules), StandardCharsets.UTF_8);
        LOGGER.info("Exported world generation rules to {}", file);
        return file;
    }

    /** Preset files, newest first. */
    public static List<Path> listPresets() {
        try (Stream<Path> stream = Files.list(presetsDir())) {
            List<Path> files = new ArrayList<>(stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                    .toList());
            files.sort(Comparator.comparingLong(RulesIO::lastModified).reversed());
            return files;
        } catch (IOException e) {
            LOGGER.warn("Could not list presets", e);
            return List.of();
        }
    }

    private static long lastModified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    /** Keeps user-supplied names from escaping the presets directory or breaking on any platform. */
    public static String sanitiseFileName(String name) {
        String cleaned = name.trim().replaceAll("[^A-Za-z0-9-_ ]", "_").trim();
        if (cleaned.isEmpty()) {
            cleaned = "custom";
        }
        return cleaned.length() > 64 ? cleaned.substring(0, 64) : cleaned;
    }
}
