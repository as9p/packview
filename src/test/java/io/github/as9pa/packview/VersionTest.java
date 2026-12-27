package io.github.as9pa.packview;

import static org.junit.Assert.assertEquals;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import org.junit.Test;

public class VersionTest {
    /** Gradle runs the tests from the project folder. */
    @Test
    public void modVersionMatchesTheBuild() throws IOException {
        Properties build = new Properties();
        try (Reader in = Files.newBufferedReader(Paths.get("gradle.properties"), StandardCharsets.UTF_8)) {
            build.load(in);
        }
        assertEquals(build.getProperty("version"), PackView.VERSION);
    }
}
