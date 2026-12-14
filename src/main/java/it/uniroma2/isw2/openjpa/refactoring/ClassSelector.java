package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.ml.DatasetLoader;
import weka.core.Attribute;
import weka.core.Instance;
import weka.core.Instances;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

final class ClassSelector {

    // Compatibility overload for the focused selector unit tests.
    Selection select(Path dataset, String studentName, int minimumLoc, int minimumWmc,
                     int minimumSmells) throws IOException {
        return select(dataset, studentName, minimumLoc, minimumWmc, Integer.MAX_VALUE,
                minimumSmells, 0, 0);
    }

    Selection select(Path dataset, String studentName, int minimumLoc, int minimumWmc,
                     int maximumWmc, int minimumSmells, int minimumPublicMethods,
                     int minimumSubstantialMethods)
            throws IOException {
        Instances instances = new DatasetLoader().loadInstances(dataset);
        Attribute releaseAttribute = required(instances, "Release");
        Attribute classAttribute = required(instances, "Class");
        Attribute locAttribute = required(instances, "LOC");
        Attribute wmcAttribute = required(instances, "WMC");
        Attribute smellsAttribute = required(instances, "NSmells");

        LinkedHashMap<String, List<Candidate>> byRelease = new LinkedHashMap<>();
        for (Instance instance : instances) {
            String release = instance.stringValue(releaseAttribute);
            byRelease.computeIfAbsent(release, ignored -> new ArrayList<>()).add(new Candidate(
                    release,
                    instance.stringValue(classAttribute),
                    (int) instance.value(locAttribute),
                    (int) instance.value(wmcAttribute),
                    (int) instance.value(smellsAttribute),
                    0, 0
            ));
        }
        String lastRelease = byRelease.keySet().stream().reduce((first, second) -> second)
                .orElseThrow(() -> new IOException("Il dataset non contiene release"));
        return select(lastRelease, byRelease.get(lastRelease), studentName, minimumLoc,
                minimumWmc, maximumWmc, minimumSmells, minimumPublicMethods,
                0, 0, false, 0, 0, 0, minimumSubstantialMethods,
                byRelease.get(lastRelease).size());
    }

    Selection select(String release, List<Candidate> candidates, String studentName,
                     int minimumLoc, int minimumWmc, int maximumWmc, int minimumSmells,
                     int minimumPublicMethods, int minimumDocumentedMethods,
                     double minimumDocumentedMethodRatio, boolean requireClassJavadoc,
                     int minimumParameterizedMethods, int minimumTotalParameters,
                     int minimumMaxMethodParameters, int minimumSubstantialMethods,
                     int classesInRelease)
            throws IOException {
        List<Candidate> ranking = candidates.stream()
                .filter(candidate -> candidate.loc() >= minimumLoc
                        && candidate.wmc() >= minimumWmc && candidate.wmc() <= maximumWmc
                        && candidate.nSmells() >= minimumSmells
                        && candidate.publicMethods() >= minimumPublicMethods
                        && candidate.documentedMethods() >= minimumDocumentedMethods
                        && candidate.documentedMethodRatio() >= minimumDocumentedMethodRatio
                        && (!requireClassJavadoc || candidate.classJavadoc())
                        && candidate.parameterizedMethods() >= minimumParameterizedMethods
                        && candidate.totalParameters() >= minimumTotalParameters
                        && candidate.maxMethodParameters() >= minimumMaxMethodParameters
                        && candidate.substantialMethods() >= minimumSubstantialMethods)
                .sorted(Comparator.comparingInt(Candidate::nSmells).reversed()
                        .thenComparing(Candidate::classPath))
                .toList();

        int letterNumber = firstLetterNumber(studentName);
        // Matteo's deterministic rule: M=13 and 13 % 5 = 3.  The offset is
        // one-based: select the third class from the beginning and the third
        // class from the end.  No alternative/fallback selection is applied.
        int offset = letterNumber % 5;
        if (ranking.size() < 2 * offset) {
            throw new IOException("Classi idonee insufficienti per applicare l'offset " + offset
                    + ": trovate " + ranking.size() + ", richieste almeno " + (2 * offset));
        }
        List<Candidate> selected = List.of(
                ranking.get(offset - 1), ranking.get(ranking.size() - offset));
        return new Selection(release, letterNumber, offset, minimumLoc, minimumWmc,
                maximumWmc, minimumSmells, minimumPublicMethods, minimumDocumentedMethods,
                minimumDocumentedMethodRatio, requireClassJavadoc, minimumParameterizedMethods,
                minimumTotalParameters, minimumMaxMethodParameters, minimumSubstantialMethods,
                classesInRelease,
                ranking, selected);
    }

    private static Attribute required(Instances instances, String name) throws IOException {
        Attribute attribute = instances.attribute(name);
        if (attribute == null) {
            throw new IOException("Colonna obbligatoria assente dal dataset: " + name);
        }
        return attribute;
    }

    private static int firstLetterNumber(String studentName) {
        String normalized = studentName.strip().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.charAt(0) < 'A' || normalized.charAt(0) > 'Z') {
            throw new IllegalArgumentException(
                    "Il nome dello studente deve iniziare con una lettera da A a Z");
        }
        return normalized.charAt(0) - 'A' + 1;
    }

    record Candidate(String release, String classPath, int loc, int wmc, int nSmells,
                     int publicMethods, int substantialMethods, int documentedMethods,
                     double documentedMethodRatio, int parameterizedMethods, int totalParameters,
                     int maxMethodParameters, boolean classJavadoc) {

        Candidate(String release, String classPath, int loc, int wmc, int nSmells,
                  int publicMethods, int substantialMethods) {
            this(release, classPath, loc, wmc, nSmells, publicMethods, substantialMethods,
                    0, 0, 0, 0, 0, false);
        }

        String simpleName() {
            String fileName = Path.of(classPath).getFileName().toString();
            return fileName.substring(0, fileName.length() - ".java".length());
        }
    }

    record Selection(String release, int letterNumber, int offset, int minimumLoc,
                     int minimumWmc, int maximumWmc, int minimumSmells,
                     int minimumPublicMethods, int minimumDocumentedMethods,
                     double minimumDocumentedMethodRatio, boolean requireClassJavadoc,
                     int minimumParameterizedMethods, int minimumTotalParameters,
                     int minimumMaxMethodParameters, int minimumSubstantialMethods,
                     int classesInRelease,
                     List<Candidate> ranking,
                     List<Candidate> selected) {
    }
}
