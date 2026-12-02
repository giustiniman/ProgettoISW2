package it.uniroma2.isw2.openjpa.smell;

public record SmellViolation(String classPath, String rule, int line, int column,
                             String description) {
}
