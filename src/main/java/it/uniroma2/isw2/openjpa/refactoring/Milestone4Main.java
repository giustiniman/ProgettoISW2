package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.refactoring.ClassSelector.Candidate;
import it.uniroma2.isw2.openjpa.refactoring.RefactoringAnalysisService.AnalysisResult;

import java.util.logging.Logger;

public final class Milestone4Main {

    private static final Logger LOGGER = Logger.getLogger(Milestone4Main.class.getName());

    private Milestone4Main() {
    }

    public static void main(String[] args) {
        try {
            Milestone4Config config = Milestone4Config.load();
            AnalysisResult result = new RefactoringAnalysisService().analyze(config);
            new RefactoringResultsExporter().write(config.outputDirectory(), result);

            LOGGER.info(() -> "Milestone 4: release " + result.selection().release()
                    + ", tag " + result.snapshot().tag() + ", M mod 5 = "
                    + result.selection().offset());
            for (Candidate candidate : result.selection().selected()) {
                LOGGER.info(() -> "  selezionata: " + candidate.classPath()
                        + " (LOC=" + candidate.loc() + ", WMC=" + candidate.wmc()
                        + ", NSmells=" + candidate.nSmells()
                        + ", publicMethods=" + candidate.publicMethods()
                        + ", substantialMethods=" + candidate.substantialMethods() + ")");
            }
            LOGGER.info(() -> "Input e prompt Milestone 4 scritti in: "
                    + config.outputDirectory());
        } catch (Exception exception) {
            throw new IllegalStateException("Milestone 4 interrotta", exception);
        }
    }
}
