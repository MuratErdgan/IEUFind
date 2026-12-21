package com.ieufind;

// A report for an item that a user has found
public class FoundReport extends Report {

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
