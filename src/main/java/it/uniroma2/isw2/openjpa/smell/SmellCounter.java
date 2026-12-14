package it.uniroma2.isw2.openjpa.smell;

import net.sourceforge.pmd.PMDConfiguration;
import net.sourceforge.pmd.PmdAnalysis;
import net.sourceforge.pmd.lang.LanguageRegistry;
import net.sourceforge.pmd.reporting.Report;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.net.URL;
import java.util.logging.Logger;

public final class SmellCounter {

    private static final Logger LOGGER = Logger.getLogger(SmellCounter.class.getName());

    public Map<String, Integer> count(Path worktree, List<String> classPaths) throws IOException {
        Map<String, Integer> result = new HashMap<>();
        for (SmellViolation violation : findViolations(worktree, classPaths)) {
            result.merge(violation.classPath(), 1, Integer::sum);
        }
        return result;
    }

    public List<SmellViolation> findViolations(Path worktree, List<String> classPaths)
            throws IOException {
        try {
            return analyze(worktree, classPaths);
        } catch (StackOverflowError overflow) {
            // PMD 7 may recurse indefinitely while resolving the type hierarchy of
            // some old OpenJPA snapshots. Retry per file so that one malformed
            // hierarchy does not abort the whole release analysis.
            LOGGER.warning("PMD stack overflow; retrying files individually");
            java.util.ArrayList<SmellViolation> recovered = new java.util.ArrayList<>();
            for (String classPath : classPaths) {
                try {
                    recovered.addAll(analyze(worktree, List.of(classPath)));
                } catch (StackOverflowError fileOverflow) {
                    LOGGER.warning(() -> "PMD skipped " + classPath
                            + " because type resolution caused a stack overflow");
                }
            }
            return List.copyOf(recovered);
        }
    }

    private List<SmellViolation> analyze(Path worktree, List<String> classPaths)
            throws IOException {
        PMDConfiguration configuration = configuration();
        for (String classPath : classPaths) {
            configuration.addInputPath(worktree.resolve(classPath));
        }

        Thread thread = Thread.currentThread();
        ClassLoader originalContext = thread.getContextClassLoader();
        thread.setContextClassLoader(configuration.getClassLoader());
        try (PmdAnalysis analysis = PmdAnalysis.create(configuration)) {
            Report report = analysis.performAnalysisAndCollectReport();
            if (!report.getProcessingErrors().isEmpty()) {
                Report.ProcessingError first = report.getProcessingErrors().get(0);
                throw new IOException("PMD non ha analizzato " + first.getFileId()
                        + ": " + first.getMsg(), first.getError());
            }
            return report.getViolations().stream().map(violation -> {
                Path absolute = Path.of(violation.getFileId().getAbsolutePath()).normalize();
                String relative = worktree.toAbsolutePath().normalize().relativize(absolute)
                        .toString().replace('\\', '/');
                return new SmellViolation(relative, violation.getRule().getName(),
                        violation.getBeginLine(), violation.getBeginColumn(),
                        violation.getDescription());
            }).toList();
        } finally {
            thread.setContextClassLoader(originalContext);
        }
    }

    static PMDConfiguration configuration() {
        PMDConfiguration configuration = new PMDConfiguration();
        // PMD 7.7 defaults to one worker per CPU. Its Java type resolution may fail
        // intermittently on these old, incomplete snapshots when files run in parallel.
        configuration.setThreads(1);
        configuration.setDefaultLanguageVersion(
                LanguageRegistry.PMD.getLanguageVersionById("java", "17"));
        // Keep PMD independent from optional project-under-analysis jars that may be
        // present on this tool's runtime classpath. Milestone 1 analyzes snapshots
        // from source, with binding recovery, and Milestone 4 must use the same setup.
        configuration.setClassLoader(new ProjectJarFilteringClassLoader(
                SmellCounter.class.getClassLoader()));
        configuration.addRuleSet("rulesets/openjpa-smells.xml");
        return configuration;
    }

    private static final class ProjectJarFilteringClassLoader extends ClassLoader {

        private ProjectJarFilteringClassLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("org.apache.openjpa.")) {
                throw new ClassNotFoundException(name);
            }
            return super.loadClass(name, resolve);
        }

        @Override
        public URL getResource(String name) {
            return isProjectClassResource(name) ? null : super.getResource(name);
        }

        @Override
        public Enumeration<URL> getResources(String name) throws IOException {
            return isProjectClassResource(name)
                    ? Collections.emptyEnumeration() : super.getResources(name);
        }

        private static boolean isProjectClassResource(String name) {
            return name.startsWith("org/apache/openjpa/") && name.endsWith(".class");
        }
    }
}
