package com.observe.domain.session.file_store;

public enum FileSlot {

    REPORT("report.json");

    private final String filename;

    FileSlot(String filename) {
        this.filename = filename;
    }

    public String filename() {
        return filename;
    }
}