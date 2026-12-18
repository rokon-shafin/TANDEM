package com.tandem.study;

import java.util.Objects;
import java.util.UUID;

public record StudyNotebook(UUID id, String title) {
    public StudyNotebook {
        Objects.requireNonNull(id, "id");
        title = requireTitle(title);
    }

    static String requireTitle(String title) {
        if (title == null || title.isBlank() || title.strip().length() > 160) {
            throw new IllegalArgumentException("Title must contain 1 to 160 characters.");
        }
        return title.strip();
    }
}
