package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.git.GitClient;
import it.uniroma2.isw2.openjpa.metrics.CkMetricsCalculator;
import it.uniroma2.isw2.openjpa.model.StaticMetrics;
import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.Candidate;
import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.Selection;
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
        Selection selection = new ClassSelector().select(config.inputCsv(), config.studentName(),
                config.minimumLoc(), config.minimumWmc(), config.minimumSmells());
        GitClient git = new GitClient(config.repository(), config.repositoryUrl());
        Snapshot snapshot = resolveSnapshot(git, config.tagPatterns(), selection.release());
        Path worktree = config.workDirectory().resolve("milestone4-" + System.nanoTime());
        git.addWorktree(worktree, snapshot.commit());
        try {
            List<String> paths = selection.selected().stream().map(Candidate::classPath).toList();
            for (String path : paths) {
                if (!Files.isRegularFile(worktree.resolve(path))) {
                    throw new IOException("Classe selezionata assente dallo snapshot: " + path);
                }
            }
            Map<String, StaticMetrics> metrics = new CkMetricsCalculator().compute(worktree, paths);
            List<SmellViolation> smells = new SmellCounter().findViolations(worktree, paths);
            Map<String, String> sources = new LinkedHashMap<>();
            for (String path : paths) {
                sources.put(path, Files.readString(worktree.resolve(path)));
            }
            Map<String, Map<Integer, String>> variants =
                    new RefactoringVariantFactory().create(sources);
            List<VariantAnalyzer.VariantResult> variantResults =
                    new VariantAnalyzer().analyze(worktree, config.workDirectory(), variants);
            Map<String, Double> correlations =
                    new FeatureCorrelationAnalyzer().analyze(config.inputCsv());
            return new AnalysisResult(selection, snapshot, Map.copyOf(metrics), smells,
                    Map.copyOf(sources), variants, variantResults, correlations);
        } finally {
            git.removeWorktree(worktree);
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
