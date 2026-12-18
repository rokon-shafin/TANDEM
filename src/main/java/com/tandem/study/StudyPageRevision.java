package com.tandem.study;

import java.util.Objects;
import java.util.function.UnaryOperator;

/** A local revision check. Persistence must enforce the same check atomically. */
public record StudyPageRevision(StudyPage page, long version) {
    public StudyPageRevision {
        Objects.requireNonNull(page, "page");
        if (version < 0) throw new IllegalArgumentException("Version cannot be negative.");
    }

    public StudyPageRevision apply(long expectedVersion, UnaryOperator<StudyPage> change) {
        if (expectedVersion != version) throw new RevisionConflict(version);
        StudyPage updated = Objects.requireNonNull(change.apply(page), "page");
        if (!updated.id().equals(page.id()) || !updated.notebookId().equals(page.notebookId())
                || !updated.date().equals(page.date()) || !updated.zone().equals(page.zone())) {
            throw new IllegalArgumentException("Page identity and date cannot change.");
        }
        return updated.equals(page) ? this : new StudyPageRevision(updated, Math.incrementExact(version));
    }

    public static final class RevisionConflict extends IllegalStateException {
        private final long currentVersion;

        public RevisionConflict(long currentVersion) {
            super("Study page has changed.");
            this.currentVersion = currentVersion;
        }

        public long currentVersion() {
            return currentVersion;
        }
    }
}
