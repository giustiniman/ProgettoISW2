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
                        String studentName, String release, int minimumLoc, int minimumWmc,
                        int maximumWmc, int minimumSmells, int minimumPublicMethods,
                        int minimumDocumentedMethods, double minimumDocumentedMethodRatio,
                        boolean requireClassJavadoc, int minimumParameterizedMethods,
                        int minimumTotalParameters, int minimumMaxMethodParameters,
                        int minimumSubstantialMethods, int substantialMethodLoc,
                        List<String> includedModules, List<String> excludedModules,
                        List<String> excludedClasses, int javaRelease) {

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
                required(properties, "milestone4.release"),
                Integer.parseInt(required(properties, "milestone4.minimum.loc")),
                Integer.parseInt(required(properties, "milestone4.minimum.wmc")),
                Integer.parseInt(required(properties, "milestone4.maximum.wmc")),
                Integer.parseInt(required(properties, "milestone4.minimum.smells")),
                Integer.parseInt(required(properties, "milestone4.minimum.public.methods")),
                Integer.parseInt(required(properties, "milestone4.minimum.documented.methods")),
                Double.parseDouble(required(properties, "milestone4.minimum.documented.method.ratio")),
                Boolean.parseBoolean(required(properties, "milestone4.require.class.javadoc")),
                Integer.parseInt(required(properties, "milestone4.minimum.parameterized.methods")),
                Integer.parseInt(required(properties, "milestone4.minimum.total.parameters")),
                Integer.parseInt(required(properties, "milestone4.minimum.max.method.parameters")),
                Integer.parseInt(required(properties, "milestone4.minimum.substantial.methods")),
                Integer.parseInt(required(properties, "milestone4.substantial.method.loc")),
                Arrays.stream(properties.getProperty("milestone4.included.modules", "").split(","))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .toList(),
                Arrays.stream(properties.getProperty("milestone4.excluded.modules", "").split(","))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .toList(),
                Arrays.stream(properties.getProperty("milestone4.excluded.classes", "").split(","))
                        .map(String::trim)
                        .filter(value -> !value.isEmpty())
                        .toList(),
                Integer.parseInt(required(properties, "milestone4.java.release"))
        );
        if (config.minimumLoc() < 1 || config.minimumWmc() < 1 || config.maximumWmc() < config.minimumWmc()
                || config.minimumSmells() < 1 || config.minimumPublicMethods() < 1
                || config.minimumDocumentedMethods() < 1 || config.minimumDocumentedMethodRatio() < 0
                || config.minimumDocumentedMethodRatio() > 1 || config.minimumParameterizedMethods() < 1
                || config.minimumTotalParameters() < 1 || config.minimumMaxMethodParameters() < 1
                || config.minimumSubstantialMethods() < 1 || config.substantialMethodLoc() < 1) {
            throw new IllegalArgumentException("Le soglie LOC, WMC e NSmells devono essere positive");
        }
        if (config.javaRelease() < 17) {
            throw new IllegalArgumentException("milestone4.java.release deve essere almeno 17");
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
