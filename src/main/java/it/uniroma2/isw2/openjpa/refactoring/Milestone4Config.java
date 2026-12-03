package it.uniroma2.isw2.openjpa.refactoring;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

record Milestone4Config(Path inputCsv, Path repository, String repositoryUrl,
                        List<String> tagPatterns, Path workDirectory, Path outputDirectory,
                        String studentName, int minimumLoc, int minimumWmc, int minimumSmells) {

    static Milestone4Config load() throws IOException {
        Path configPath = Path.of(System.getProperty("config.file", "config.properties"))
                .toAbsolutePath().normalize();
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(configPath)) {
            properties.load(input);
        }

        Path base = configPath.getParent();
        Milestone4Config config = new Milestone4Config(
                resolve(base, required(properties, "ml.input.csv")),
                resolve(base, required(properties, "repository.path")),
                required(properties, "repository.url"),
                Arrays.stream(required(properties, "git.tag.patterns").split(","))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .toList(),
                resolve(base, required(properties, "work.directory")),
                resolve(base, required(properties, "milestone4.output.directory")),
                required(properties, "milestone4.student.name"),
                Integer.parseInt(required(properties, "milestone4.minimum.loc")),
                Integer.parseInt(required(properties, "milestone4.minimum.wmc")),
                Integer.parseInt(required(properties, "milestone4.minimum.smells"))
        );
        if (config.minimumLoc() < 1 || config.minimumWmc() < 1 || config.minimumSmells() < 1) {
            throw new IllegalArgumentException("Le soglie LOC, WMC e NSmells devono essere positive");
        }
        return config;
    }

    private static Path resolve(Path base, String value) {
        Path path = Path.of(value);
        return (path.isAbsolute() ? path : base.resolve(path)).normalize();
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Proprieta' obbligatoria mancante: " + key);
        }
        return value.trim();
    }
}
