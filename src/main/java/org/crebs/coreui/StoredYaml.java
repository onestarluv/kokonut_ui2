package org.crebs.coreui;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Reads a yml file that this plugin also rewrites. {@link YamlConfiguration#loadConfiguration} answers a syntax error
 * with an empty configuration, and the next save would then erase the data. Here the unreadable file is copied to
 * {@code <name>.broken-<time>.yml} first; without that copy it must not be overwritten ({@code writable} is false).
 */
public record StoredYaml(YamlConfiguration yaml, boolean writable) {

    public static StoredYaml read(Path file, Logger log) {
        YamlConfiguration yaml = new YamlConfiguration();
        if (!Files.exists(file)) return new StoredYaml(yaml, true);
        try {
            yaml.load(file.toFile());
            return new StoredYaml(yaml, true);
        } catch (IOException | InvalidConfigurationException | RuntimeException broken) {
            log.log(Level.SEVERE, file.getFileName() + " cannot be read; starting without its data", broken);
            return new StoredYaml(new YamlConfiguration(), backup(file, log));
        }
    }

    /** Copies {@code file} as it is now; false (logged) when that failed and the file must not be overwritten. */
    public static boolean backup(Path file, Logger log) {
        String name = file.getFileName().toString().replaceFirst("\\.yml$", "");
        Path copy = file.resolveSibling(name + ".broken-" + System.currentTimeMillis() + ".yml");
        try {
            Files.copy(file, copy);
            log.severe("Kept the original of " + file.getFileName() + " as " + copy.getFileName() + "; repair it by hand");
            return true;
        } catch (IOException failure) {
            log.log(Level.SEVERE, "Could not back up " + file.getFileName() + "; it is not saved until the server restarts", failure);
            return false;
        }
    }
}
