package it.uniroma2.isw2.openjpa.ml;

import weka.attributeSelection.ASEvaluation;
import weka.attributeSelection.ASSearch;
import weka.attributeSelection.SubsetEvaluator;
import weka.core.Instances;

import java.io.Serial;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/** Ricerca wrapper sequenziale, deterministica e mai priva di predittori. */
final class SequentialWrapperSearch extends ASSearch {

    @Serial
    private static final long serialVersionUID = 1L;
    private static final double EPSILON = 1.0e-9;

    enum Direction {
        FORWARD,
        BACKWARD
    }

    private final Direction direction;

    SequentialWrapperSearch(Direction direction) {
        this.direction = direction;
    }

    @Override
    public int[] search(ASEvaluation evaluation, Instances data) throws Exception {
        if (!(evaluation instanceof SubsetEvaluator evaluator)) {
            throw new IllegalArgumentException("La ricerca wrapper richiede un SubsetEvaluator");
        }
        return direction == Direction.FORWARD
                ? forward(evaluator, data)
                : backward(evaluator, data);
    }

    private static int[] forward(SubsetEvaluator evaluator, Instances data) throws Exception {
        BitSet selected = new BitSet(data.numAttributes());
        Candidate first = bestAddition(evaluator, data, selected);
        selected.set(first.attribute());
        double currentMerit = first.merit();

        while (selected.cardinality() < data.numAttributes() - 1) {
            Candidate candidate = bestAddition(evaluator, data, selected);
            if (candidate.merit() <= currentMerit + EPSILON) {
                break;
            }
            selected.set(candidate.attribute());
            currentMerit = candidate.merit();
        }
        return indices(selected);
    }

    private static int[] backward(SubsetEvaluator evaluator, Instances data) throws Exception {
        BitSet selected = predictors(data);
        double currentMerit = merit(evaluator, selected);
        while (selected.cardinality() > 1) {
            Candidate candidate = bestRemoval(evaluator, data, selected);
            if (candidate.merit() + EPSILON < currentMerit) {
                break;
            }
            selected.clear(candidate.attribute());
            currentMerit = candidate.merit();
        }
        return indices(selected);
    }

    private static Candidate bestAddition(SubsetEvaluator evaluator, Instances data,
                                          BitSet selected) throws Exception {
        Candidate best = null;
        for (int attribute = 0; attribute < data.numAttributes(); attribute++) {
            if (attribute == data.classIndex() || selected.get(attribute)) {
                continue;
            }
            BitSet candidate = (BitSet) selected.clone();
            candidate.set(attribute);
            best = better(best, new Candidate(attribute, merit(evaluator, candidate)));
        }
        if (best == null) {
            throw new IllegalStateException("Nessuna feature disponibile per il wrapper forward");
        }
        return best;
    }

    private static Candidate bestRemoval(SubsetEvaluator evaluator, Instances data,
                                         BitSet selected) throws Exception {
        Candidate best = null;
        for (int attribute = selected.nextSetBit(0); attribute >= 0;
             attribute = selected.nextSetBit(attribute + 1)) {
            if (attribute == data.classIndex()) {
                continue;
            }
            BitSet candidate = (BitSet) selected.clone();
            candidate.clear(attribute);
            best = better(best, new Candidate(attribute, merit(evaluator, candidate)));
        }
        if (best == null) {
            throw new IllegalStateException("Nessuna feature disponibile per il wrapper backward");
        }
        return best;
    }

    private static double merit(SubsetEvaluator evaluator, BitSet subset) throws Exception {
        double value = evaluator.evaluateSubset(subset);
        return Double.isFinite(value) ? value : Double.NEGATIVE_INFINITY;
    }

    private static Candidate better(Candidate current, Candidate candidate) {
        return current == null || candidate.merit() > current.merit() ? candidate : current;
    }

    private static BitSet predictors(Instances data) {
        BitSet selected = new BitSet(data.numAttributes());
        selected.set(0, data.numAttributes());
        selected.clear(data.classIndex());
        return selected;
    }

    private static int[] indices(BitSet selected) {
        List<Integer> indices = new ArrayList<>(selected.cardinality());
        for (int attribute = selected.nextSetBit(0); attribute >= 0;
             attribute = selected.nextSetBit(attribute + 1)) {
            indices.add(attribute);
        }
        return indices.stream().mapToInt(Integer::intValue).toArray();
    }

    private record Candidate(int attribute, double merit) {
    }
}
