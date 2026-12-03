package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.metrics.CkMetricsCalculator;
import it.uniroma2.isw2.openjpa.model.StaticMetrics;
import it.uniroma2.isw2.openjpa.smell.SmellCounter;
import it.uniroma2.isw2.openjpa.smell.SmellViolation;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@SuppressWarnings("java:S112")
final class VariantAnalyzer {

    private static final String NOT_RUN = "NOT_RUN";

    List<VariantResult> analyze(Path snapshotWorktree, Path workDirectory,
                                Map<String, Map<Integer, String>> variants) throws Exception {
        List<VariantResult> results = new ArrayList<>();
        Path analysisRoot = Files.createTempDirectory(workDirectory, "milestone4-variants-");
        try {
            for (Map.Entry<String, Map<Integer, String>> selected : variants.entrySet()) {
                Path sourceFile = snapshotWorktree.resolve(selected.getKey());
                String original = Files.readString(sourceFile);
                try {
                    for (Map.Entry<Integer, String> variant : selected.getValue().entrySet()) {
                        Files.writeString(sourceFile, variant.getValue());
                        results.add(analyzeOne(snapshotWorktree, analysisRoot, selected.getKey(),
                                variant.getKey(), sourceFile));
                    }
                } finally {
                    Files.writeString(sourceFile, original);
                }
            }
            return List.copyOf(results);
        } finally {
            deleteRecursively(analysisRoot);
        }
    }

    private static VariantResult analyzeOne(Path snapshotWorktree, Path analysisRoot,
                                            String classPath, int variant, Path sourceFile)
            throws Exception {
        StaticMetrics metrics = new CkMetricsCalculator()
                .compute(snapshotWorktree, List.of(classPath)).get(classPath);
        List<SmellViolation> smells = new SmellCounter()
                .findViolations(snapshotWorktree, List.of(classPath));
        Path classesDirectory = analysisRoot.resolve(simpleName(classPath) + "-C_" + variant);
        Compilation compilation = compile(sourceFile, classesDirectory);
        VariantBehaviorVerifier.TestOutcome tests = compilation.success()
                ? new VariantBehaviorVerifier().run(compilation.classesDirectory(),
                simpleName(classPath), variant)
                : new VariantBehaviorVerifier.TestOutcome(NOT_RUN, NOT_RUN, NOT_RUN,
                0, compilation.message());
        Set<String> rules = new LinkedHashSet<>();
        smells.forEach(smell -> rules.add(smell.rule()));
        return new VariantResult(classPath, variant, compilation.success(),
                tests, metrics, smells.size(), List.copyOf(rules));
    }

    private static Compilation compile(Path source, Path classesDirectory) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return new Compilation(false, classesDirectory,
                    "JDK compiler non disponibile: eseguire con un JDK, non con un JRE");
        }
        Files.createDirectories(classesDirectory);
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(
                diagnostics, java.util.Locale.ROOT, java.nio.charset.StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = files.getJavaFileObjects(source.toFile());
            List<String> options = List.of("--release", "8", "-proc:none", "-classpath",
                    compilationClasspath(), "-d", classesDirectory.toString());
            boolean success = Boolean.TRUE.equals(compiler.getTask(
                    null, files, diagnostics, options, null, units).call());
            String message = diagnostics.getDiagnostics().stream()
                    .map(diagnostic -> diagnostic.getKind() + " line "
                            + diagnostic.getLineNumber() + ": "
                            + diagnostic.getMessage(java.util.Locale.ROOT))
                    .reduce((left, right) -> left + " | " + right).orElse("");
            return new Compilation(success, classesDirectory, message);
        }
    }

    private static String compilationClasspath() {
        List<String> classNames = List.of(
                "org.apache.openjpa.kernel.Broker",
                "javax.transaction.Synchronization",
                "javax.persistence.CacheRetrieveMode",
                "org.apache.openjpa.lib.conf.ObjectValue",
                "org.apache.openjpa.kernel.DataCacheRetrieveMode",
                "org.apache.commons.lang.ObjectUtils");
        Set<String> paths = new LinkedHashSet<>();
        for (String className : classNames) {
            try {
                Class<?> type = Class.forName(className);
                URI location = type.getProtectionDomain().getCodeSource().getLocation().toURI();
                paths.add(Path.of(location).toString());
            } catch (Exception exception) {
                throw new IllegalStateException("Dipendenza di compilazione non disponibile: "
                        + className, exception);
            }
        }
        return String.join(java.io.File.pathSeparator, paths);
    }

    private static String simpleName(String classPath) {
        String file = Path.of(classPath).getFileName().toString();
        return file.substring(0, file.length() - ".java".length());
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    record VariantResult(String classPath, int variant, boolean compiles,
                         VariantBehaviorVerifier.TestOutcome tests,
                         StaticMetrics metrics, int nSmells, List<String> smellRules) {
    }

    private record Compilation(boolean success, Path classesDirectory, String message) {
    }
}
