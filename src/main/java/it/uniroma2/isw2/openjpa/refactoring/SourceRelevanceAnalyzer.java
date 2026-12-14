package it.uniroma2.isw2.openjpa.refactoring;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lightweight, source-based filter used to keep classes with testable public behaviour. */
final class SourceRelevanceAnalyzer {
    private static final Pattern PUBLIC_METHOD = Pattern.compile(
            "(?m)^\\s*+public\\b[^;{}()]*+\\(([^;{}()]*+)\\)[^;{}]*+\\{");

    private SourceRelevanceAnalyzer() {
    }

    static MethodProfile analyze(String source, String classPath, int substantialMethodLoc) {
        String cleaned = stripComments(source);
        Matcher matcher = PUBLIC_METHOD.matcher(cleaned);
        int publicMethods = 0;
        int substantialMethods = 0;
        int totalParameters = 0;
        int maxMethodParameters = 0;
        int parameterizedMethods = 0;
        while (matcher.find()) {
            publicMethods++;
            int bodyLines = bodyLines(cleaned, matcher.end() - 1);
            if (bodyLines >= substantialMethodLoc) {
                substantialMethods++;
            }
            int parameters = parameterCount(matcher.group(1));
            totalParameters += parameters;
            maxMethodParameters = Math.max(maxMethodParameters, parameters);
            if (parameters > 0) {
                parameterizedMethods++;
            }
        }
        int documentedMethods = countDocumentedMethods(source);
        double documentedMethodRatio = publicMethods == 0
                ? 0.0 : (double) documentedMethods / publicMethods;
        return new MethodProfile(publicMethods, substantialMethods, documentedMethods,
                documentedMethodRatio, parameterizedMethods, totalParameters,
                maxMethodParameters, hasClassJavadoc(source, className(classPath)));
    }

    static boolean isPublicConcreteTopLevelClass(String source, String classPath) {
        String simpleName = classPath.substring(classPath.lastIndexOf('/') + 1,
                classPath.length() - ".java".length());
        Pattern declaration = Pattern.compile("(?m)^\\s*public\\s+(?!abstract\\s+)(?!interface\\s+)"
                + "(?:final\\s+)?class\\s+" + Pattern.quote(simpleName) + "\\b");
        return declaration.matcher(stripComments(source)).find();
    }

    private static int bodyLines(String source, int openingBrace) {
        int depth = 0;
        int end = openingBrace;
        for (; end < source.length(); end++) {
            char c = source.charAt(end);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) break;
        }
        String body = source.substring(Math.min(openingBrace + 1, source.length()),
                Math.min(end, source.length()));
        int count = 0;
        for (String line : body.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.equals("{") && !trimmed.equals("}")) count++;
        }
        return count;
    }

    private static String stripComments(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    record MethodProfile(int publicMethods, int substantialMethods, int documentedMethods,
                         double documentedMethodRatio, int parameterizedMethods,
                         int totalParameters, int maxMethodParameters, boolean classJavadoc) {
    }

    private static int countDocumentedMethods(String source) {
        int count = 0;
        boolean inJavadoc = false;
        boolean hasJavadoc = false;
        for (String line : source.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("/**")) {
                inJavadoc = true;
                hasJavadoc = true;
            }
            if (inJavadoc && trimmed.contains("*/")) {
                inJavadoc = false;
            }
            if (hasJavadoc && trimmed.startsWith("public ") && trimmed.contains("(")) {
                count++;
                hasJavadoc = false;
            }
            if (!inJavadoc && hasJavadoc && !trimmed.isEmpty()
                    && !trimmed.startsWith("@")) {
                hasJavadoc = false;
            }
        }
        return count;
    }

    private static boolean hasClassJavadoc(String source, String simpleName) {
        Pattern declaration = Pattern.compile("(?m)^\\s*public\\s+(?:final\\s+)?class\\s+"
                + Pattern.quote(simpleName) + "\\b");
        Matcher matcher = declaration.matcher(source);
        if (!matcher.find()) {
            return false;
        }
        int declarationStart = matcher.start();
        int docStart = source.lastIndexOf("/**", Math.min(declarationStart, source.length()));
        int docEnd = source.lastIndexOf("*/", Math.min(declarationStart, source.length()));
        return docStart >= 0 && docEnd > docStart;
    }

    private static String className(String classPath) {
        String fileName = classPath.substring(classPath.lastIndexOf('/') + 1);
        return fileName.substring(0, fileName.length() - ".java".length());
    }

    private static int parameterCount(String parameters) {
        if (parameters == null || parameters.isBlank()) {
            return 0;
        }
        int depth = 0;
        int count = 1;
        for (int i = 0; i < parameters.length(); i++) {
            char current = parameters.charAt(i);
            if (current == '<' || current == '(' || current == '[') {
                depth++;
            } else if (current == '>' || current == ')' || current == ']') {
                depth = Math.max(0, depth - 1);
            } else if (current == ',' && depth == 0) {
                count++;
            }
        }
        return count;
    }
}
