package com.ieufind;

// A way of calculating how similar a lost report and a found report are.
// No object is created from this interface; WeightedSimilarityCalculator implements it.
public interface SimilarityStrategy {

    // Returns a score between 0.0 (not similar) and 1.0 (same)
    double calculate(Report lostReport, Report foundReport);

    // Matches with a score at or above this value are suggested to the users
    double getThreshold();
}
