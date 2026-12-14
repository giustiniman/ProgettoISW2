package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.git.GitClient;
import it.uniroma2.isw2.openjpa.metrics.CkMetricsCalculator;
import it.uniroma2.isw2.openjpa.model.StaticMetrics;
import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.Candidate;
import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.Selection;
import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.SelectionCriteria;
import it.uniroma2.isw2.openjpa.smell.SmellCounter;
import it.uniroma2.isw2.openjpa.smell.SmellViolation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class RefactoringAnalysisService {

    AnalysisResult analyze(Milestone4Config config) throws Exception {
        GitClient git = new GitClient(config.repository(), config.repositoryUrl());
        Snapshot snapshot = resolveSnapshot(git, config.tagPatterns(), config.release());
        Path worktree = config.workDirectory().resolve("milestone4-" + System.nanoTime());
        git.addWorktree(worktree, snapshot.commit());
        try {
            buildSnapshot(worktree);
            List<String> productionClasses = git.listProductionClasses(snapshot.commit()).stream()
                    .filter(path -> isIncludedModule(path, config.includedModules()))
                    .filter(path -> !isExcludedModule(path, config.excludedModules()))
                    .filter(path -> !config.excludedClasses().contains(path))
                    .toList();
            Map<String, StaticMetrics> allMetrics = new CkMetricsCalculator()
                    .computeAvailable(worktree, productionClasses);
            List<SmellViolation> allSmells = new SmellCounter()
                    .findViolations(worktree, productionClasses);
            Map<String, Integer> smellCounts = new LinkedHashMap<>();
            for (SmellViolation smell : allSmells) {
                smellCounts.merge(smell.classPath(), 1, Integer::sum);
            }
            List<Candidate> candidates = allMetrics.entrySet().stream()
                    .map(entry -> {
                        String source = readSourceUnchecked(worktree, entry.getKey());
                        if (!SourceRelevanceAnalyzer.isPublicConcreteTopLevelClass(source,
                                entry.getKey())) {
                            return null;
                        }
                        StaticMetrics metrics = entry.getValue();
                        SourceRelevanceAnalyzer.MethodProfile profile =
                                SourceRelevanceAnalyzer.analyze(
                                        source,
                                        entry.getKey(),
                                        config.substantialMethodLoc());
                        return new Candidate(config.release(), entry.getKey(), metrics.loc(),
                                metrics.wmc(), smellCounts.getOrDefault(entry.getKey(), 0),
                                profile.publicMethods(), profile.substantialMethods(),
                                profile.documentedMethods(), profile.documentedMethodRatio(),
                                profile.parameterizedMethods(), profile.totalParameters(),
                                profile.maxMethodParameters(), profile.classJavadoc());
                    }).filter(java.util.Objects::nonNull).toList();
            SelectionCriteria criteria = new SelectionCriteria(config.minimumLoc(),
                    config.minimumWmc(), config.maximumWmc(), config.minimumSmells(),
                    config.minimumPublicMethods(), config.minimumDocumentedMethods(),
                    config.minimumDocumentedMethodRatio(), config.requireClassJavadoc(),
                    config.minimumParameterizedMethods(), config.minimumTotalParameters(),
                    config.minimumMaxMethodParameters(), config.minimumSubstantialMethods());
            Selection selection = new ClassSelector().select(config.release(), candidates,
                    config.studentName(), criteria, candidates.size());
            List<String> paths = selection.selected().stream().map(Candidate::classPath).toList();
            for (String path : paths) {
                if (!Files.isRegularFile(worktree.resolve(path))) {
                    throw new IOException("Classe selezionata assente dallo snapshot: " + path);
                }
            }
            Map<String, StaticMetrics> metrics = new LinkedHashMap<>();
            for (String path : paths) {
                metrics.put(path, allMetrics.get(path));
            }
            List<SmellViolation> smells = allSmells.stream()
                    .filter(smell -> paths.contains(smell.classPath())).toList();
            Map<String, String> sources = new LinkedHashMap<>();
            for (String path : paths) {
                sources.put(path, Files.readString(worktree.resolve(path)));
            }
            Map<String, Map<Integer, String>> variants =
                    new RefactoringVariantFactory().create(sources);
            List<VariantAnalyzer.VariantResult> variantResults =
                    new VariantAnalyzer().analyze(worktree, config.workDirectory(), variants,
                            config.javaRelease());
            Map<String, Double> correlations =
                    new FeatureCorrelationAnalyzer().analyze(config.inputCsv());
            return new AnalysisResult(selection, snapshot, Map.copyOf(metrics), smells,
                    Map.copyOf(sources), variants, variantResults, correlations);
        } finally {
            git.removeWorktree(worktree);
        }
    }

    private static String readSource(Path worktree, String classPath) throws IOException {
        return Files.readString(worktree.resolve(classPath));
    }

    private static String readSourceUnchecked(Path worktree, String classPath) {
        try {
            return readSource(worktree, classPath);
        } catch (IOException exception) {
            throw new IllegalStateException("Impossibile leggere la classe " + classPath, exception);
        }
    }

    private static Snapshot resolveSnapshot(GitClient git, List<String> tagPatterns, String release)
            throws IOException {
        for (String pattern : tagPatterns) {
            String tag = pattern.replace("${version}", release);
            String commit = git.resolveTag(tag);
            if (commit != null) {
                return new Snapshot(tag, commit);
            }
        }
        throw new IOException("La release finale non ha un tag Git ufficiale: " + release);
    }

    private static boolean isExcludedModule(String classPath, List<String> excludedModules) {
        return excludedModules.stream().anyMatch(module ->
                classPath.equals(module) || classPath.startsWith(module + "/"));
    }

    private static boolean isIncludedModule(String classPath, List<String> includedModules) {
        return includedModules.isEmpty() || includedModules.stream().anyMatch(module ->
                classPath.equals(module) || classPath.startsWith(module + "/"));
    }

    private static void buildSnapshot(Path worktree) throws IOException {
        String maven = Files.isRegularFile(worktree.resolve("mvnw"))
                ? worktree.resolve("mvnw").toString()
                : findMavenCommand();
        List<String> command = List.of(maven, "-q", "-DskipTests", "-Drat.skip=true",
                "-pl", "openjpa-jdbc,openjpa-persistence", "-am", "package");
        try {
            Process process = new ProcessBuilder(command)
                    .directory(worktree.toFile())
                    .redirectErrorStream(true)
                    .start();
            String output = new String(process.getInputStream().readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
            int exit = process.waitFor();
            if (exit != 0) {
                String tail = output.length() > 4000 ? output.substring(output.length() - 4000) : output;
                throw new IOException("Build Maven di OpenJPA 4.2.0 fallito (exit " + exit + "): " + tail);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Build Maven interrotto", exception);
        }
    }

    private static String findMavenCommand() throws IOException {
        List<String> candidates = List.of(
                System.getProperty("maven.command", ""),
                "/home/matteo/.m2/wrapper/dists/apache-maven-3.9.9/3477a4f1/bin/mvn",
                "/usr/bin/mvn", "mvn");
        for (String candidate : candidates) {
            if (!candidate.isBlank() && (candidate.equals("mvn") || Files.isExecutable(Path.of(candidate)))) {
                return candidate;
            }
        }
        throw new IOException("Maven non trovato. Impostare -Dmaven.command=/percorso/bin/mvn");
    }

    record Snapshot(String tag, String commit) {
    }

    record AnalysisResult(Selection selection, Snapshot snapshot,
                          Map<String, StaticMetrics> metrics,
                          List<SmellViolation> smells,
                          Map<String, String> sources,
                          Map<String, Map<Integer, String>> variants,
                          List<VariantAnalyzer.VariantResult> variantResults,
                          Map<String, Double> featureCorrelations) {
    }
}
