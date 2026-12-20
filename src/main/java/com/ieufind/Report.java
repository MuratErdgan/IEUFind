package com.ieufind;

import java.io.Serializable;
import java.time.LocalDate;

// Common fields of a lost or found report.
// This class is abstract, so no object is created from it directly:
// we always create a LostReport or a FoundReport (see Report.create).
public abstract class Report implements Serializable {

    private static final long serialVersionUID = 1L;

    // Same values as the CHECK constraints of the items table
    public enum Type { LOST, FOUND }

    public enum Status { OPEN, MATCHED, RETURNED }

    private int id;
    private int userId;
    private String ownerName;      // username of the owner, filled when read from the database
    private String itemName;
    private String category;
    private String color;
    private String brand;
    private String location;
    private LocalDate itemDate;
    private String description;
    private Status status = Status.OPEN;

    // Only for found reports: a question about a special detail of the item.
    // The answer is only sent once, from the client to the server. The server stores
    // it as a hash and never sends it back, so nobody else can read it.
    private String securityQuestion;
    private String securityAnswer;

    // Creates the correct subclass for a report type
    public static Report create(Type type) {

        if (type == Type.LOST) {
            return new LostReport();
        }

        return new FoundReport();
    }

    // LOST or FOUND
    public abstract Type getType();

    // The type of report this one can be matched with
    public abstract Type getOppositeType();

    // Text shown next to the date, e.g. "Date lost"
    public abstract String getDateLabel();

    // Checks the required fields. Throws an error with a readable message if something is wrong.
    public void validate() {

        if (isEmpty(itemName)) {
            throw new IllegalArgumentException("Item name cannot be empty.");
        }

        if (isEmpty(category)) {
            throw new IllegalArgumentException("Please choose a category.");
        }

        if (isEmpty(location)) {
            throw new IllegalArgumentException("Please enter a location.");
        }

        if (itemDate == null) {
            throw new IllegalArgumentException("Please enter a date.");
        }

        if (itemDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date cannot be in the future.");
        }
    }

    protected static boolean isEmpty(String text) {
        return text == null || text.trim().isEmpty();
    }

    private static String valueOrDash(String text) {
        if (isEmpty(text)) {
            return "-";
        }
        return text;
    }

    // Multi-line text used in the match details window
    public String toDetailText() {
        return "Item: " + itemName + "\n" +
                "Category: " + category + "\n" +
                "Color: " + valueOrDash(color) + "\n" +
                "Brand: " + valueOrDash(brand) + "\n" +
                "Location: " + location + "\n" +
                getDateLabel() + ": " + itemDate + "\n" +
                "Description: " + valueOrDash(description) + "\n" +
                "Reported by: " + valueOrDash(ownerName);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getItemName() {
        return itemName;
    }

    public void setItemName(String itemName) {
        this.itemName = itemName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocalDate getItemDate() {
        return itemDate;
    }

    public void setItemDate(LocalDate itemDate) {
        this.itemDate = itemDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSecurityQuestion() {
        return securityQuestion;
    }

    public void setSecurityQuestion(String securityQuestion) {
        this.securityQuestion = securityQuestion;
    }

    public String getSecurityAnswer() {
        return securityAnswer;
    }

    public void setSecurityAnswer(String securityAnswer) {
        this.securityAnswer = securityAnswer;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return itemName + " (" + category + ")";
    }

    // ==================== SUBCLASSES ====================

    public static class LostReport extends Report {

        private static final long serialVersionUID = 1L;

        @Override
        public Type getType() {
            return Type.LOST;
        }

        @Override
        public Type getOppositeType() {
            return Type.FOUND;
        }

        @Override
        public String getDateLabel() {
            return "Date lost";
        }
    }

    public static class FoundReport extends Report {

        private static final long serialVersionUID = 1L;

        @Override
        public Type getType() {
            return Type.FOUND;
        }

        @Override
        public Type getOppositeType() {
            return Type.LOST;
        }

        @Override
        public String getDateLabel() {
            return "Date found";
        }

        // A found report also needs a security question and its answer
        @Override
        public void validate() {

            super.validate();

            if (isEmpty(getSecurityQuestion())) {
                throw new IllegalArgumentException("Please write a security question about a special detail of the item.");
            }

            if (isEmpty(getSecurityAnswer())) {
                throw new IllegalArgumentException("Please write the answer of the security question.");
            }
        }
    }
}
