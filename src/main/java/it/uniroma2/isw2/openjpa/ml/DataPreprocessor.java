package it.uniroma2.isw2.openjpa.ml;

import weka.attributeSelection.AttributeSelection;
import weka.attributeSelection.ASEvaluation;
import weka.attributeSelection.InfoGainAttributeEval;
import weka.attributeSelection.Ranker;
import weka.attributeSelection.WrapperSubsetEval;
import weka.classifiers.Classifier;
import weka.classifiers.lazy.IBk;
import weka.classifiers.meta.FilteredClassifier;
import weka.classifiers.trees.RandomForest;
import weka.core.Instances;
import weka.core.SelectedTag;
import weka.core.neighboursearch.KDTree;
import weka.filters.Filter;
import weka.filters.supervised.instance.Resample;
import weka.filters.unsupervised.attribute.Remove;
import weka.filters.unsupervised.attribute.Standardize;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class DataPreprocessor {

    private static final List<String> IDENTIFIERS = List.of("Project", "Release", "Class");
    private static final int WRAPPER_FOLDS = 3;
    private static final int WRAPPER_RANDOM_FOREST_TREES = 10;
    private final int featureSelectionCount;
    private final Map<SelectionKey, int[]> selectionCache = new ConcurrentHashMap<>();

    DataPreprocessor(int featureSelectionCount) {
        this.featureSelectionCount = featureSelectionCount;
    }

    PreparedData prepare(Instances rawTraining, Instances rawTest, Experiment experiment,
                         int seed) throws Exception {
        FittedPreprocessor fitted = fit(rawTraining, experiment, seed);
        Instances training = fitted.trainingForClassifier(seed);
        Instances test = fitted.transform(rawTest);
        return new PreparedData(training, test, fitted.unbalancedTrainingSize());
    }

    FittedPreprocessor fit(Instances rawTraining, Experiment experiment, int seed) throws Exception {
        Instances training = removeIdentifiers(rawTraining);
        int[] selectedAttributes = null;
        PipelineVariant variant = experiment.pipeline();

        if (variant.featureSelection() != FeatureSelectionMethod.NONE) {
            SelectionKey key = selectionKey(training, experiment, seed);
            selectedAttributes = selectionCache.get(key);
            if (selectedAttributes == null) {
                AttributeSelection selection = featureSelection(training, experiment, seed);
                selection.SelectAttributes(training);
                selectedAttributes = selection.selectedAttributes();
                int[] previous = selectionCache.putIfAbsent(key, selectedAttributes.clone());
                if (previous != null) {
                    selectedAttributes = previous;
                }
            }
            training = selectAttributes(training, selectedAttributes);
        }

        Standardize standardize = new Standardize();
        standardize.setInputFormat(training);
        training = Filter.useFilter(training, standardize);
        return new FittedPreprocessor(training, selectedAttributes, standardize, variant);
    }

    @SuppressWarnings("java:S112")
    private AttributeSelection featureSelection(Instances training, Experiment experiment,
                                                int seed) throws Exception {
        AttributeSelection selection = new AttributeSelection();
        switch (experiment.pipeline().featureSelection()) {
            case INFO_GAIN -> configureRanker(selection, new InfoGainAttributeEval(), training);
            case SPEARMAN -> configureRanker(selection, new SpearmanAttributeEval(), training);
            case WRAPPER_FORWARD -> configureWrapper(selection, experiment, training, seed,
                    SequentialWrapperSearch.Direction.FORWARD);
            case WRAPPER_BACKWARD -> configureWrapper(selection, experiment, training, seed,
                    SequentialWrapperSearch.Direction.BACKWARD);
            case NONE -> throw new IllegalArgumentException("Nessuna feature selection configurata");
        }
        return selection;
    }

    private void configureRanker(AttributeSelection selection,
                                 ASEvaluation evaluator,
                                 Instances training) {
        Ranker ranker = new Ranker();
        ranker.setNumToSelect(Math.min(featureSelectionCount, training.numAttributes() - 1));
        selection.setEvaluator(evaluator);
        selection.setSearch(ranker);
    }

    private static void configureWrapper(AttributeSelection selection, Experiment experiment,
                                         Instances training, int seed,
                                         SequentialWrapperSearch.Direction direction) {
        FilteredClassifier standardizedClassifier = new FilteredClassifier();
        standardizedClassifier.setFilter(new Standardize());
        Classifier wrapperClassifier = experiment.newClassifier(seed, 1);
        if (wrapperClassifier instanceof RandomForest randomForest) {
            randomForest.setNumIterations(WRAPPER_RANDOM_FOREST_TREES);
        } else if (wrapperClassifier instanceof IBk ibk) {
            ibk.setNearestNeighbourSearchAlgorithm(new KDTree());
        }
        standardizedClassifier.setClassifier(wrapperClassifier);

        WrapperSubsetEval evaluator = new WrapperSubsetEval();
        evaluator.setClassifier(standardizedClassifier);
        evaluator.setFolds(Math.min(WRAPPER_FOLDS, training.numInstances()));
        evaluator.setSeed(seed);
        evaluator.setEvaluationMeasure(new SelectedTag(
                WrapperSubsetEval.EVAL_AUC, WrapperSubsetEval.TAGS_EVALUATION));
        evaluator.setIRClassValue("Yes");

        selection.setEvaluator(evaluator);
        selection.setSearch(new SequentialWrapperSearch(direction));
    }

    private static Instances removeIdentifiers(Instances source) throws Exception {
        int[] indices = IDENTIFIERS.stream()
                .map(source::attribute)
                .mapToInt(attribute -> {
                    if (attribute == null) {
                        throw new IllegalArgumentException("Identificatore assente: " + IDENTIFIERS);
                    }
                    return attribute.index();
                })
                .sorted()
                .toArray();
        Remove remove = new Remove();
        remove.setAttributeIndicesArray(indices);
        remove.setInputFormat(source);
        Instances result = Filter.useFilter(source, remove);
        result.setClass(result.attribute("Buggy"));
        return result;
    }

    private static Instances selectAttributes(Instances source, int[] selected) throws Exception {
        Remove keep = new Remove();
        keep.setAttributeIndicesArray(selected);
        keep.setInvertSelection(true);
        keep.setInputFormat(source);
        Instances result = Filter.useFilter(source, keep);
        result.setClass(result.attribute("Buggy"));
        return result;
    }

    private static SelectionKey selectionKey(Instances training, Experiment experiment, int seed) {
        long fingerprint = 1L;
        for (weka.core.Instance instance : training) {
            for (int attribute = 0; attribute < training.numAttributes(); attribute++) {
                fingerprint = 31L * fingerprint
                        + Double.doubleToLongBits(instance.value(attribute));
            }
        }
        return new SelectionKey(fingerprint, training.numInstances(), training.numAttributes(),
                experiment.classifier(), experiment.pipeline().featureSelection(), seed);
    }

    record PreparedData(Instances training, Instances test, int unbalancedTrainingSize) {
    }

    record FittedPreprocessor(Instances standardizedTraining,
                              int[] selectedAttributes,
                              Standardize standardize,
                              PipelineVariant variant) {

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof FittedPreprocessor fitted)) return false;
            return java.util.Objects.equals(standardizedTraining, fitted.standardizedTraining)
                    && java.util.Arrays.equals(selectedAttributes, fitted.selectedAttributes)
                    && java.util.Objects.equals(standardize, fitted.standardize)
                    && variant == fitted.variant;
        }

        @Override
        public int hashCode() {
            int result = java.util.Objects.hash(standardizedTraining, standardize, variant);
            return 31 * result + java.util.Arrays.hashCode(selectedAttributes);
        }

        @Override
        public String toString() {
            return "FittedPreprocessor[standardizedTraining=" + standardizedTraining
                    + ", selectedAttributes=" + java.util.Arrays.toString(selectedAttributes)
                    + ", standardize=" + standardize + ", variant=" + variant + "]";
        }

        Instances trainingForClassifier(int seed) throws Exception {
            Instances training = new Instances(standardizedTraining);
            return variant.usesBalancing() ? balance(training, seed) : training;
        }

        Instances transform(Instances rawData) throws Exception {
            Instances transformed = removeIdentifiers(rawData);
            if (selectedAttributes != null) {
                transformed = selectAttributes(transformed, selectedAttributes);
            }
            Standardize fittedCopy = (Standardize) Filter.makeCopy(standardize);
            return Filter.useFilter(transformed, fittedCopy);
        }

        int unbalancedTrainingSize() {
            return standardizedTraining.numInstances();
        }

        int featureCount() {
            return standardizedTraining.numAttributes() - 1;
        }

        private static Instances balance(Instances training, int seed) throws Exception {
            int[] counts = training.attributeStats(training.classIndex()).nominalCounts;
            int majority = Arrays.stream(counts).max().orElse(0);
            int minority = Arrays.stream(counts).min().orElse(0);
            if (minority == 0 || majority == minority) {
                return training;
            }

            Resample resample = new Resample();
            resample.setBiasToUniformClass(1.0);
            resample.setSampleSizePercent(200.0 * majority / training.numInstances());
            resample.setRandomSeed(seed);
            resample.setInputFormat(training);
            Instances balanced = Filter.useFilter(training, resample);
            balanced.setClassIndex(training.classIndex());
            return balanced;
        }
    }

    private record SelectionKey(long fingerprint, int instances, int attributes,
                                ClassifierType classifier, FeatureSelectionMethod method,
                                int seed) {

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof SelectionKey key)) return false;
            return fingerprint == key.fingerprint && instances == key.instances
                    && attributes == key.attributes && classifier == key.classifier
                    && method == key.method && seed == key.seed;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(fingerprint, instances, attributes,
                    classifier, method, seed);
        }
    }
}
