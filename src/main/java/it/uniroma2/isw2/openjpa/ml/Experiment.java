package it.uniroma2.isw2.openjpa.ml;

import weka.classifiers.Classifier;
import weka.classifiers.bayes.NaiveBayes;
import weka.classifiers.lazy.IBk;
import weka.classifiers.trees.RandomForest;

record Experiment(ClassifierType classifier, PipelineVariant pipeline) {

    Classifier newClassifier(int seed, int randomForestThreads) {
        return classifier.create(seed, randomForestThreads);
    }
}

enum ClassifierType {
    RANDOM_FOREST("RandomForest") {
        @Override
        Classifier create(int seed, int randomForestThreads) {
            RandomForest classifier = new RandomForest();
            classifier.setSeed(seed);
            classifier.setNumExecutionSlots(randomForestThreads);
            return classifier;
        }
    },
    NAIVE_BAYES("NaiveBayes") {
        @Override
        Classifier create(int seed, int randomForestThreads) {
            return new NaiveBayes();
        }
    },
    IBK("IBk") {
        @Override
        Classifier create(int seed, int randomForestThreads) {
            return new IBk();
        }
    };

    private final String label;

    ClassifierType(String label) {
        this.label = label;
    }

    String label() {
        return label;
    }

    abstract Classifier create(int seed, int randomForestThreads);
}

enum PipelineVariant {
    BASELINE("Baseline", FeatureSelectionMethod.NONE, false),
    BALANCING("Balancing", FeatureSelectionMethod.NONE, true),
    INFO_GAIN("InfoGain", FeatureSelectionMethod.INFO_GAIN, false),
    INFO_GAIN_AND_BALANCING("InfoGain+Balancing", FeatureSelectionMethod.INFO_GAIN, true),
    SPEARMAN("Spearman", FeatureSelectionMethod.SPEARMAN, false),
    SPEARMAN_AND_BALANCING("Spearman+Balancing", FeatureSelectionMethod.SPEARMAN, true),
    WRAPPER_FORWARD("WrapperForward", FeatureSelectionMethod.WRAPPER_FORWARD, false),
    WRAPPER_FORWARD_AND_BALANCING(
            "WrapperForward+Balancing", FeatureSelectionMethod.WRAPPER_FORWARD, true),
    WRAPPER_BACKWARD("WrapperBackward", FeatureSelectionMethod.WRAPPER_BACKWARD, false),
    WRAPPER_BACKWARD_AND_BALANCING(
            "WrapperBackward+Balancing", FeatureSelectionMethod.WRAPPER_BACKWARD, true);

    private final String label;
    private final FeatureSelectionMethod featureSelection;
    private final boolean balancing;

    PipelineVariant(String label, FeatureSelectionMethod featureSelection, boolean balancing) {
        this.label = label;
        this.featureSelection = featureSelection;
        this.balancing = balancing;
    }

    String label() {
        return label;
    }

    FeatureSelectionMethod featureSelection() {
        return featureSelection;
    }

    boolean usesBalancing() {
        return balancing;
    }

    boolean usesWrapper() {
        return featureSelection == FeatureSelectionMethod.WRAPPER_FORWARD
                || featureSelection == FeatureSelectionMethod.WRAPPER_BACKWARD;
    }
}

enum FeatureSelectionMethod {
    NONE,
    INFO_GAIN,
    SPEARMAN,
    WRAPPER_FORWARD,
    WRAPPER_BACKWARD
}
