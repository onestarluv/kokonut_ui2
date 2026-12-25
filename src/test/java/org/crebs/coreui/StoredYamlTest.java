package org.crebs.coreui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/** A file with a syntax error is copied before anything may overwrite it. */
class StoredYamlTest {
    private static final Logger LOG = Logger.getAnonymousLogger();
    static { LOG.setUseParentHandlers(false); }

    @TempDir Path folder;

    private List<Path> copies() throws IOException {
        try (var files = Files.list(folder)) {
            return files.filter(f -> f.getFileName().toString().matches("bins\\.broken-\\d+\\.yml")).toList();
        }
    }

    @Test
    void missingFileIsEmptyAndWritable() throws IOException {
        StoredYaml stored = StoredYaml.read(folder.resolve("bins.yml"), LOG);
        assertTrue(stored.writable());
        assertTrue(stored.yaml().getKeys(false).isEmpty());
        assertTrue(copies().isEmpty());
    }

    @Test
    void readableFileIsNotCopied() throws IOException {
        Path file = Files.writeString(folder.resolve("bins.yml"), "entries:\n- name: 양파\n");
        StoredYaml stored = StoredYaml.read(file, LOG);
        assertTrue(stored.writable());
        assertEquals("양파", stored.yaml().getMapList("entries").getFirst().get("name"));
        assertTrue(copies().isEmpty());
    }

    @Test
    void brokenFileKeepsItsOriginalText() throws IOException {
        String text = "entries:\n- name: \"양파\n  amount: [64\n";
        Path file = Files.writeString(folder.resolve("bins.yml"), text);
        StoredYaml stored = StoredYaml.read(file, LOG);
        assertTrue(stored.writable());
        assertTrue(stored.yaml().getKeys(false).isEmpty());
        assertEquals(1, copies().size());
        assertEquals(text, Files.readString(copies().getFirst()));
    }

    @Test
    void withoutACopyTheFileMayNotBeOverwritten() {
        assertFalse(StoredYaml.backup(folder.resolve("gone.yml"), LOG));
    }
}
