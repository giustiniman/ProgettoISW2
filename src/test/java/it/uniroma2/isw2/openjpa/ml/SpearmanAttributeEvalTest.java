package it.uniroma2.isw2.openjpa.ml;

import org.junit.jupiter.api.Test;
import weka.core.Instances;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpearmanAttributeEvalTest {

    @Test
    void ranksFeaturesByAbsoluteSpearmanCorrelationWithBuggy() throws Exception {
        Instances data = new Instances(new StringReader("""
                @relation spearman
                @attribute Direct numeric
                @attribute Inverse numeric
                @attribute Constant numeric
                @attribute Buggy {No,Yes}
                @data
                1,4,7,No
                2,3,7,No
                3,2,7,Yes
                4,1,7,Yes
                """));
        data.setClassIndex(data.numAttributes() - 1);

        SpearmanAttributeEval evaluator = new SpearmanAttributeEval();
        evaluator.buildEvaluator(data);

        assertEquals(0.894427, evaluator.evaluateAttribute(0), 1.0e-6);
        assertEquals(0.894427, evaluator.evaluateAttribute(1), 1.0e-6);
        assertEquals(0.0, evaluator.evaluateAttribute(2), 1.0e-12);
    }
}
