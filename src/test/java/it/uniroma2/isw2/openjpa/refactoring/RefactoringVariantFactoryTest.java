package it.uniroma2.isw2.openjpa.refactoring;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactoringVariantFactoryTest {

    @Test
    void appliesOnlyBehaviorPreservingDelegatingBrokerChanges() {
        String source = """
                    public int hashCode() {
                        return getInnermostDelegate().hashCode();
                    }

                    public boolean equals(Object other) {
                        if (other == this)
                            return true;
                        if (other instanceof DelegatingBroker)
                            other = ((DelegatingBroker) other).getInnermostDelegate();
                        return getInnermostDelegate().equals(other);
                    }

                    public void addLifecycleListener(Object listener, Class[] classes) {
                    }
                """;

        Map<Integer, String> variants = new RefactoringVariantFactory().create(Map.of(
                "module/src/main/java/example/DelegatingBroker.java", source))
                .get("module/src/main/java/example/DelegatingBroker.java");

        assertEquals(4, variants.size());
        assertEquals(1, variants.values().stream().distinct().count());
        String refactored = variants.get(1);
        assertEquals(2, refactored.split("@Override", -1).length - 1);
        assertTrue(refactored.contains("Object candidate = other;"));
        assertTrue(refactored.contains("Class... classes"));
        assertFalse(refactored.contains("other = ((DelegatingBroker) other)"));
    }

    @Test
    void leavesCleanClassesUntouched() {
        String source = "class ObjectValue {}\n";
        Map<Integer, String> variants = new RefactoringVariantFactory().create(Map.of(
                "module/src/main/java/example/ObjectValue.java", source))
                .get("module/src/main/java/example/ObjectValue.java");

        assertTrue(variants.values().stream().allMatch(source::equals));
    }
}
