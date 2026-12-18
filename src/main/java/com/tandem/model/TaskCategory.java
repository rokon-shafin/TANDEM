package com.tandem.model;

/** Category values offered by task forms; the database continues to store their labels as strings. */
public enum TaskCategory {
    STUDY("Study"), PROGRAMMING("Programming"), UNIVERSITY("University"), WORK("Work"),
    EXERCISE("Exercise"), HEALTH("Health"), PERSONAL("Personal"), READING("Reading"),
    PROJECTS("Projects"), OTHER("Other");

    private final String label;
    TaskCategory(String label) { this.label = label; }
    public String getLabel() { return label; }
}
