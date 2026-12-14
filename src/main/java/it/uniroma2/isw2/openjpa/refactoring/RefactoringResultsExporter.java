package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.model.StaticMetrics;
import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.Candidate;
import it.uniroma2.isw2.openjpa.refactoring.RefactoringAnalysisService.AnalysisResult;
import it.uniroma2.isw2.openjpa.smell.SmellViolation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class RefactoringResultsExporter {

    void write(Path outputDirectory, AnalysisResult result) throws IOException {
        Files.createDirectories(outputDirectory);
        Path classesDirectory = outputDirectory.resolve("classes");
        if (Files.exists(classesDirectory)) {
            try (var paths = Files.walk(classesDirectory)) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException exception) {
                        throw new ExportCleanupException(exception);
                    }
                });
            } catch (ExportCleanupException exception) {
                throw exception.cause;
            }
        }
        writeRanking(outputDirectory.resolve("class_ranking.csv"), result);
        writeBaseline(outputDirectory.resolve("baseline_metrics.csv"), result);
        writeSmells(outputDirectory.resolve("baseline_smells.csv"), result.smells());
        writeVariantResults(outputDirectory.resolve("refactoring_results.csv"), result);
        writeCorrelations(outputDirectory.resolve("feature_correlations.csv"), result);
        for (Candidate candidate : result.selection().selected()) {
            Path classDirectory = outputDirectory.resolve("classes").resolve(candidate.simpleName());
            Files.createDirectories(classDirectory.resolve("C_0"));
            Files.writeString(classDirectory.resolve("C_0").resolve(candidate.simpleName() + ".java"),
                    result.sources().get(candidate.classPath()), StandardCharsets.UTF_8);
            for (Map.Entry<Integer, String> variant :
                    result.variants().get(candidate.classPath()).entrySet()) {
                Path variantDirectory = classDirectory.resolve("C_" + variant.getKey());
                Files.createDirectories(variantDirectory);
                Files.writeString(variantDirectory.resolve(candidate.simpleName() + ".java"),
                        variant.getValue(), StandardCharsets.UTF_8);
            }
            writePrompts(classDirectory, candidate, result);
        }
    }

    private static final class ExportCleanupException extends RuntimeException {
        private final IOException cause;

        private ExportCleanupException(IOException cause) {
            this.cause = cause;
        }
    }

    private static void writeCorrelations(Path path, AnalysisResult result) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("Feature,PearsonCorrelationWithBuggy,Direction");
        for (Map.Entry<String, Double> entry : result.featureCorrelations().entrySet()) {
            String direction;
            if (entry.getValue() > 0.0) direction = "Positive";
            else if (entry.getValue() < 0.0) direction = "Negative";
            else direction = "None";
            lines.add(String.join(",", csv(entry.getKey()),
                    Double.toString(entry.getValue()), direction));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    private static void writeVariantResults(Path path, AnalysisResult result) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("Class,Version,Compiles,Test_BB,Test_CF,Test_MT,Assertions,LOC,WMC,CBO,RFC,LCOM,NSmells,RemainingRules,Failure");
        for (VariantAnalyzer.VariantResult row : result.variantResults()) {
            lines.add(String.join(",", csv(row.classPath()), csv("C_" + row.variant()),
                    yesNo(row.compiles()), csv(row.tests().blackBox()),
                    csv(row.tests().controlFlow()), csv(row.tests().mutationOriented()),
                    Integer.toString(row.tests().assertions()),
                    Integer.toString(row.metrics().loc()), Integer.toString(row.metrics().wmc()),
                    Integer.toString(row.metrics().cbo()), Integer.toString(row.metrics().rfc()),
                    Double.toString(row.metrics().lcom()), Integer.toString(row.nSmells()),
                    csv(String.join(";", row.smellRules())), csv(row.tests().failure())));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    private static void writeRanking(Path path, AnalysisResult result) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("Rank,Selected,Release,Class,LOC,WMC,NSmells,PublicMethods,SubstantialMethods");
        List<Candidate> ranking = result.selection().ranking();
        for (int index = 0; index < ranking.size(); index++) {
            Candidate candidate = ranking.get(index);
            lines.add(String.join(",",
                    Integer.toString(index + 1),
                    result.selection().selected().contains(candidate) ? "Yes" : "No",
                    csv(candidate.release()), csv(candidate.classPath()),
                    Integer.toString(candidate.loc()), Integer.toString(candidate.wmc()),
                    Integer.toString(candidate.nSmells()), Integer.toString(candidate.publicMethods()),
                    Integer.toString(candidate.substantialMethods())));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    private static void writeBaseline(Path path, AnalysisResult result) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("Release,Tag,Commit,Class,LOC,WMC,CBO,RFC,LCOM,NSmells");
        for (Candidate candidate : result.selection().selected()) {
            StaticMetrics metrics = result.metrics().get(candidate.classPath());
            long smellCount = result.smells().stream()
                    .filter(smell -> smell.classPath().equals(candidate.classPath())).count();
            lines.add(String.join(",", csv(candidate.release()), csv(result.snapshot().tag()),
                    csv(result.snapshot().commit()), csv(candidate.classPath()),
                    Integer.toString(metrics.loc()), Integer.toString(metrics.wmc()),
                    Integer.toString(metrics.cbo()), Integer.toString(metrics.rfc()),
                    Double.toString(metrics.lcom()), Long.toString(smellCount)));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    private static void writeSmells(Path path, List<SmellViolation> smells) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("Class,Rule,Line,Column,Description");
        for (SmellViolation smell : smells) {
            lines.add(String.join(",", csv(smell.classPath()), csv(smell.rule()),
                    Integer.toString(smell.line()), Integer.toString(smell.column()),
                    csv(smell.description())));
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    private static void writePrompts(Path classDirectory, Candidate candidate,
                                     AnalysisResult result) throws IOException {
        String diagnostic = result.smells().stream()
                .filter(smell -> smell.classPath().equals(candidate.classPath()))
                .map(smell -> "- " + smell.rule() + " at line " + smell.line()
                        + ": " + smell.description())
                .reduce((left, right) -> left + System.lineSeparator() + right)
                .orElse("- No PMD design/best-practice violations were found.");
        List<String> testSets = List.of(
                "No tests are provided.",
                "The black-box tests in tests/BB are provided and must pass.",
                "The black-box and control-flow tests in tests/BB and tests/CF are provided and must pass.",
                "The black-box, control-flow and mutation-oriented tests in tests/BB, tests/CF and tests/MT are provided and must pass."
        );
        for (int index = 0; index < testSets.size(); index++) {
            String prompt = """
                    You are an expert Java developer. Improve the maintainability of the attached C_0 class.

                    Create C_%d without changing C_0 functionality and remove these PMD design and best-practice violations:
                    %s

                    %s

                    Do not include changes different from this request. C_%d must replace C_0 and work with the other components exactly as C_0 currently does.
                    Return the complete Java source file. Take all the time needed to provide a complete and accurate result.
                    """.formatted(index + 1, diagnostic, testSets.get(index), index + 1);
            Files.writeString(classDirectory.resolve("prompt_C_" + (index + 1) + ".txt"),
                    prompt, StandardCharsets.UTF_8);
        }
    }

    private static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String yesNo(boolean value) {
        return value ? "Yes" : "No";
    }
}
