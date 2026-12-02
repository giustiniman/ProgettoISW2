package it.uniroma2.isw2.openjpa.refactoring;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collections;

@SuppressWarnings("java:S6126")
final class RefactoringVariantFactory {

    private static final int VARIANT_COUNT = 4;

    Map<String, Map<Integer, String>> create(Map<String, String> originalSources) {
        Map<String, Map<Integer, String>> variants = new LinkedHashMap<>();
        for (Map.Entry<String, String> source : originalSources.entrySet()) {
            String refactored = refactor(source.getKey(), source.getValue());
            Map<Integer, String> classVariants = new LinkedHashMap<>();
            for (int variant = 1; variant <= VARIANT_COUNT; variant++) {
                classVariants.put(variant, refactored);
            }
            variants.put(source.getKey(), Collections.unmodifiableMap(classVariants));
        }
        return Collections.unmodifiableMap(variants);
    }

    private static String refactor(String classPath, String source) {
        if (!classPath.endsWith("/DelegatingBroker.java")) {
            return source;
        }
        String result = replaceExactlyOnce(source,
                "    public int hashCode() {",
                "    @Override\n    public int hashCode() {");
        result = replaceExactlyOnce(result,
                "    public boolean equals(Object other) {\n"
                        + "        if (other == this)\n"
                        + "            return true;\n"
                        + "        if (other instanceof DelegatingBroker)\n"
                        + "            other = ((DelegatingBroker) other).getInnermostDelegate();\n"
                        + "        return getInnermostDelegate().equals(other);\n"
                        + "    }",
                "    @Override\n"
                        + "    public boolean equals(Object other) {\n"
                        + "        if (other == this)\n"
                        + "            return true;\n"
                        + "        Object candidate = other;\n"
                        + "        if (candidate instanceof DelegatingBroker)\n"
                        + "            candidate = ((DelegatingBroker) candidate).getInnermostDelegate();\n"
                        + "        return getInnermostDelegate().equals(candidate);\n"
                        + "    }");
        return replaceExactlyOnce(result,
                "    public void addLifecycleListener(Object listener, Class[] classes) {",
                "    public void addLifecycleListener(Object listener, Class... classes) {");
    }

    private static String replaceExactlyOnce(String source, String target, String replacement) {
        int first = source.indexOf(target);
        if (first < 0 || source.indexOf(target, first + target.length()) >= 0) {
            throw new IllegalStateException("Trasformazione non applicabile in modo univoco: "
                    + target.lines().findFirst().orElse(target));
        }
        return source.substring(0, first) + replacement + source.substring(first + target.length());
    }
}
