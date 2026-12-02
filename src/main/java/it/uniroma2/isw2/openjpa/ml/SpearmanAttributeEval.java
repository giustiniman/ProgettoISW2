package it.uniroma2.isw2.openjpa.ml;

import weka.attributeSelection.ASEvaluation;
import weka.attributeSelection.AttributeEvaluator;
import weka.core.Instance;
import weka.core.Instances;

import java.io.Serial;
import java.util.Arrays;

/**
 * Valuta ogni feature con il valore assoluto della correlazione di Spearman
 * rispetto a Buggy. I punteggi sono appresi esclusivamente dal training fold.
 */
final class SpearmanAttributeEval extends ASEvaluation implements AttributeEvaluator {

    @Serial
    private static final long serialVersionUID = 1L;

    private double[] merits;
    private int classIndex;

    @Override
    public void buildEvaluator(Instances data) {
        if (data.classIndex() < 0 || !data.classAttribute().isNominal()) {
            throw new IllegalArgumentException("Spearman richiede una classe nominale configurata");
        }
        int positiveClass = data.classAttribute().indexOfValue("Yes");
        if (positiveClass < 0) {
            throw new IllegalArgumentException("La classe positiva Buggy=Yes non e' presente");
        }

        classIndex = data.classIndex();
        merits = new double[data.numAttributes()];
        for (int attribute = 0; attribute < data.numAttributes(); attribute++) {
            if (attribute != classIndex) {
                merits[attribute] = absoluteSpearman(data, attribute, positiveClass);
            }
        }
    }

    @Override
    public double evaluateAttribute(int attribute) {
        if (merits == null) {
            throw new IllegalStateException("Valutatore Spearman non addestrato");
        }
        if (attribute == classIndex) {
            throw new IllegalArgumentException("Buggy non puo' essere valutata come feature");
        }
        return merits[attribute];
    }

    private static double absoluteSpearman(Instances data, int attribute, int positiveClass) {
        Sample[] samples = new Sample[data.numInstances()];
        int size = 0;
        for (Instance instance : data) {
            if (!instance.isMissing(attribute) && !instance.classIsMissing()) {
                samples[size++] = new Sample(instance.value(attribute),
                        (int) instance.classValue() == positiveClass ? 1.0 : 0.0);
            }
        }
        if (size < 2) {
            return 0.0;
        }

        samples = Arrays.copyOf(samples, size);
        Arrays.sort(samples, (left, right) -> Double.compare(left.value(), right.value()));
        double[] ranks = averageRanks(samples);
        double meanRank = Arrays.stream(ranks).average().orElse(0.0);
        double meanClass = Arrays.stream(samples).mapToDouble(Sample::positive).average().orElse(0.0);

        double covariance = 0.0;
        double rankVariance = 0.0;
        double classVariance = 0.0;
        for (int index = 0; index < samples.length; index++) {
            double rankDelta = ranks[index] - meanRank;
            double classDelta = samples[index].positive() - meanClass;
            covariance += rankDelta * classDelta;
            rankVariance += rankDelta * rankDelta;
            classVariance += classDelta * classDelta;
        }
        double denominator = Math.sqrt(rankVariance * classVariance);
        return denominator == 0.0 ? 0.0 : Math.abs(covariance / denominator);
    }

    private static double[] averageRanks(Sample[] sorted) {
        double[] ranks = new double[sorted.length];
        int start = 0;
        while (start < sorted.length) {
            int end = start + 1;
            while (end < sorted.length
                    && Double.compare(sorted[start].value(), sorted[end].value()) == 0) {
                end++;
            }
            double averageRank = (start + 1 + end) / 2.0;
            Arrays.fill(ranks, start, end, averageRank);
            start = end;
        }
        return ranks;
    }

    private record Sample(double value, double positive) {
    }
}
