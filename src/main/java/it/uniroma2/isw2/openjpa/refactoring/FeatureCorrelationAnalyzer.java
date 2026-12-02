package it.uniroma2.isw2.openjpa.refactoring;

import it.uniroma2.isw2.openjpa.ml.DatasetLoader;
import weka.core.Attribute;
import weka.core.Instance;
import weka.core.Instances;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class FeatureCorrelationAnalyzer {

    private static final List<String> STATIC_FEATURES =
            List.of("LOC", "WMC", "CBO", "RFC", "LCOM", "NSmells");

    Map<String, Double> analyze(Path dataset) throws IOException {
        Instances instances = new DatasetLoader().loadInstances(dataset);
        Attribute buggy = instances.attribute("Buggy");
        int buggyYes = buggy.indexOfValue("Yes");
        Map<String, Double> correlations = new LinkedHashMap<>();
        for (String feature : STATIC_FEATURES) {
            correlations.put(feature, pearson(instances, instances.attribute(feature), buggyYes));
        }
        return java.util.Collections.unmodifiableMap(correlations);
    }

    private static double pearson(Instances instances, Attribute feature, int buggyYes) {
        double featureMean = 0.0;
        double buggyMean = 0.0;
        for (Instance instance : instances) {
            featureMean += instance.value(feature);
            buggyMean += instance.classValue() == buggyYes ? 1.0 : 0.0;
        }
        featureMean /= instances.numInstances();
        buggyMean /= instances.numInstances();

        double covariance = 0.0;
        double featureVariance = 0.0;
        double buggyVariance = 0.0;
        for (Instance instance : instances) {
            double featureDelta = instance.value(feature) - featureMean;
            double buggyDelta = (instance.classValue() == buggyYes ? 1.0 : 0.0) - buggyMean;
            covariance += featureDelta * buggyDelta;
            featureVariance += featureDelta * featureDelta;
            buggyVariance += buggyDelta * buggyDelta;
        }
        double denominator = Math.sqrt(featureVariance * buggyVariance);
        return denominator == 0.0 ? 0.0 : covariance / denominator;
    }
}
