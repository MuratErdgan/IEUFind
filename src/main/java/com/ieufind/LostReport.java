package com.ieufind;

// A report for an item that a user has lost
public class LostReport extends Report {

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
