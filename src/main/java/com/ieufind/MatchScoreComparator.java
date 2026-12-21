package com.ieufind;

import java.util.Comparator;

// Sorts matches from the highest score to the lowest
public class MatchScoreComparator implements Comparator<Match> {

    @Override
    public int compare(Match first, Match second) {
        return Double.compare(second.getSimilarityScore(), first.getSimilarityScore());
    }
}
