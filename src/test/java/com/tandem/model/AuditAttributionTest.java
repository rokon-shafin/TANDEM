package com.tandem.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class AuditAttributionTest {
    @Test
    void actorReferencesAreOptionalAndCanBeUpdated() {
        AuditAttribution attribution = new AuditAttribution();
        UserAccount creator = new UserAccount();
        UserAccount updater = new UserAccount();

        assertNull(attribution.getCreatedBy());
        assertNull(attribution.getUpdatedBy());

        attribution.setCreatedBy(creator);
        attribution.setUpdatedBy(updater);

        assertSame(creator, attribution.getCreatedBy());
        assertSame(updater, attribution.getUpdatedBy());
    }
}
