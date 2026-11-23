package com.tandem.service;

import com.tandem.model.UserAccount;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ChallengeServiceTest {
    @Test
    void rejectsChallengeEndingBeforeItStarts() {
        ChallengeService service = new ChallengeService(null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> service.create(
                new UserAccount(), "Reading", "Read every day", 10, "pages",
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1), false));
    }
}
