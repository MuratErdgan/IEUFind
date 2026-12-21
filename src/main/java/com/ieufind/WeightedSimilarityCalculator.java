package com.ieufind;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;

// Weighted similarity: every field gets a score between 0 and 1,
// then the scores are added together using the weights below
// The weights add up to 1.0, so the final score is also between 0 and 1
public class WeightedSimilarityCalculator implements SimilarityStrategy {

    public static final double CATEGORY_WEIGHT = 0.30;
    public static final double NAME_WEIGHT = 0.20;
    public static final double COLOR_WEIGHT = 0.15;
    public static final double BRAND_WEIGHT = 0.15;
    public static final double LOCATION_WEIGHT = 0.10;
    public static final double DESCRIPTION_WEIGHT = 0.10;

    public static final double DEFAULT_THRESHOLD = 0.50;

    private double threshold;

    public WeightedSimilarityCalculator() {
        this(DEFAULT_THRESHOLD);
    }

    public WeightedSimilarityCalculator(double threshold) {
        this.threshold = threshold;
    }

    @Override
    public double getThreshold() {
        return threshold;
    }

    @Override
    public double calculate(Report lostReport, Report foundReport) {

        double score = 0;

        score += CATEGORY_WEIGHT * fieldSimilarity(lostReport.getCategory(), foundReport.getCategory());
        score += NAME_WEIGHT * textSimilarity(lostReport.getItemName(), foundReport.getItemName());
        score += COLOR_WEIGHT * fieldSimilarity(lostReport.getColor(), foundReport.getColor());
        score += BRAND_WEIGHT * fieldSimilarity(lostReport.getBrand(), foundReport.getBrand());
        score += LOCATION_WEIGHT * fieldSimilarity(lostReport.getLocation(), foundReport.getLocation());
        score += DESCRIPTION_WEIGHT * textSimilarity(lostReport.getDescription(), foundReport.getDescription());

        return score;
    }

    // For short fields like color or brand: same text gives 1.0,
    // otherwise we compare the words (e.g. "dark blue" and "blue" gives 0.5)
    public double fieldSimilarity(String first, String second) {

        String a = normalize(first);
        String b = normalize(second);

        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }

        if (a.equals(b)) {
            return 1;
        }

        return textSimilarity(a, b);
    }

    // Jaccard similarity of the words: common words / all different words
    public double textSimilarity(String first, String second) {

        HashSet<String> firstWords = toWords(first);
        HashSet<String> secondWords = toWords(second);

        if (firstWords.isEmpty() || secondWords.isEmpty()) {
            return 0;
        }

        HashSet<String> common = new HashSet<String>(firstWords);
        common.retainAll(secondWords);

        HashSet<String> all = new HashSet<String>(firstWords);
        all.addAll(secondWords);

        return (double) common.size() / all.size();
    }

    // Lower case, Turkish letters to English letters, extra spaces removed
    public String normalize(String text) {

        if (text == null) {
            return "";
        }

        // 'İ' is replaced first, because lower case of 'İ' is not a normal 'i'
        String result = text.replace('İ', 'i')
                .toLowerCase(Locale.ROOT)
                .replace('ı', 'i')
                .replace('ğ', 'g')
                .replace('ü', 'u')
                .replace('ş', 's')
                .replace('ö', 'o')
                .replace('ç', 'c');

        return result.replaceAll("[^a-z0-9]+", " ").trim();
    }

    // Splits the text into a set of words. Very short words like "a" are ignored
    public HashSet<String> toWords(String text) {

        HashSet<String> words = new HashSet<String>();
        String normalized = normalize(text);

        if (normalized.isEmpty()) {
            return words;
        }

        String[] parts = normalized.split(" ");
        for (String part : parts) {
            if (part.length() > 1) {
                words.add(part);
            }
        }

        // Remove a few common words that do not help matching
        Iterator<String> iterator = words.iterator();
        while (iterator.hasNext()) {
            String word = iterator.next();
            if (word.equals("the") || word.equals("and") || word.equals("with")
                    || word.equals("ve") || word.equals("bir")) {
                iterator.remove();
            }
        }

        return words;
    }
}
