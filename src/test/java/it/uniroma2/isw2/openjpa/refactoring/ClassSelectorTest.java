package it.uniroma2.isw2.openjpa.refactoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClassSelectorTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void matteoSelectsFourthClassFromBothEnds() throws Exception {
        Path dataset = temporaryDirectory.resolve("dataset.csv");
        StringBuilder csv = new StringBuilder(
                "Project,Release,Class,LOC,WMC,NSmells,Buggy\n");
        csv.append("OPENJPA,1.0.0,old.java,60,10,0,No\n");
        for (int index = 0; index < 10; index++) {
            csv.append("OPENJPA,2.0.0,class").append(index).append(".java,60,10,")
                    .append(10 - index).append(index % 2 == 0 ? ",Yes\n" : ",No\n");
        }
        Files.writeString(dataset, csv);

        ClassSelector.Selection result = new ClassSelector()
                .select(dataset, "Matteo", 50, 5, 1);

        assertEquals("2.0.0", result.release());
        assertEquals(13, result.letterNumber());
        assertEquals(3, result.offset());
        assertEquals("class3.java", result.selected().get(0).classPath());
        assertEquals("class6.java", result.selected().get(1).classPath());
    }
}
