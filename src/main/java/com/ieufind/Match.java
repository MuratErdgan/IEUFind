package com.ieufind;

import java.io.Serializable;
import java.util.Comparator;

// A possible match between one lost report and one found report
public class Match implements Serializable {

    private static final long serialVersionUID = 1L;

    // Same values as the CHECK constraint of the matches table
    public enum Status { PENDING, ACCEPTED, REJECTED }

    private int id;
    private Report lostReport;
    private Report foundReport;
    private double similarityScore;
    private Status status;

    public Match(int id, Report lostReport, Report foundReport,
                 double similarityScore, Status status) {
        this.id = id;
        this.lostReport = lostReport;
        this.foundReport = foundReport;
        this.similarityScore = similarityScore;
        this.status = status;
    }

    public int getId() {
        return id;
    }

    public Report getLostReport() {
        return lostReport;
    }

    public Report getFoundReport() {
        return foundReport;
    }

    public double getSimilarityScore() {
        return similarityScore;
    }

    // Score as a whole percentage, e.g. 0.8234 -> 82
    public int getScorePercent() {
        return (int) Math.round(similarityScore * 100);
    }

    public Status getStatus() {
        return status;
    }

    // True if the user owns the lost or the found report
    public boolean involvesUser(int userId) {
        return lostReport.getUserId() == userId || foundReport.getUserId() == userId;
    }

    // The report that belongs to the user
    public Report getReportOf(int userId) {
        if (lostReport.getUserId() == userId) {
            return lostReport;
        }
        return foundReport;
    }

    // The report that belongs to the other side of the match
    public Report getOtherReport(int userId) {
        if (lostReport.getUserId() == userId) {
            return foundReport;
        }
        return lostReport;
    }

    @Override
    public String toString() {
        return "Match{id=" + id + ", lost=" + lostReport + ", found=" + foundReport +
                ", score=" + getScorePercent() + "%, status=" + status + "}";
    }

    // Sorts matches from the highest score to the lowest
    public static class ScoreComparator implements Comparator<Match> {

        @Override
        public int compare(Match first, Match second) {
            return Double.compare(second.getSimilarityScore(), first.getSimilarityScore());
        }
    }
}
