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

    Selection select(Path dataset, String studentName, int minimumLoc, int minimumWmc,
                     int minimumSmells)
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
                    (int) instance.value(smellsAttribute)
            ));
        }
        String lastRelease = byRelease.keySet().stream().reduce((first, second) -> second)
                .orElseThrow(() -> new IOException("Il dataset non contiene release"));
        List<Candidate> ranking = byRelease.get(lastRelease).stream()
                .filter(candidate -> candidate.loc() >= minimumLoc
                        && candidate.wmc() >= minimumWmc
                        && candidate.nSmells() >= minimumSmells)
                .sorted(Comparator.comparingInt(Candidate::nSmells).reversed()
                        .thenComparing(Candidate::classPath))
                .toList();

        int letterNumber = firstLetterNumber(studentName);
        int offset = letterNumber % 5;
        if (ranking.size() < 2 * offset + 2) {
            throw new IOException("Classi idonee insufficienti per applicare l'offset " + offset);
        }
        List<Candidate> selected = List.of(
                ranking.get(offset), ranking.get(ranking.size() - 1 - offset));
        return new Selection(lastRelease, letterNumber, offset, minimumLoc, minimumWmc,
                minimumSmells,
                instances.stream().filter(instance ->
                        instance.stringValue(releaseAttribute).equals(lastRelease)).toList().size(),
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

    record Candidate(String release, String classPath, int loc, int wmc, int nSmells) {

        String simpleName() {
            String fileName = Path.of(classPath).getFileName().toString();
            return fileName.substring(0, fileName.length() - ".java".length());
        }
    }

    record Selection(String release, int letterNumber, int offset, int minimumLoc,
                     int minimumWmc, int minimumSmells, int classesInRelease,
                     List<Candidate> ranking,
                     List<Candidate> selected) {
    }
}
