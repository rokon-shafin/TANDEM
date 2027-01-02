package com.tandem.controller;

import com.tandem.model.LocationPoint;
import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.SharingService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SharingControllerTimezoneTest {
    @Test
    void locationTimesAreFormattedInTheViewersAccountTimezone() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        SharingService sharing = mock(SharingService.class);
        UserAccount viewer = account(1L, "viewer@example.test", "Viewer", "America/Los_Angeles");
        UserAccount subject = account(2L, "subject@example.test", "Subject", "Asia/Dhaka");
        when(users.findByEmailIgnoreCase(viewer.getEmail())).thenReturn(Optional.of(viewer));
        when(users.findAll()).thenReturn(List.of(viewer, subject));
        when(sharing.canView(viewer, viewer, SharingType.LOCATION)).thenReturn(true);
        when(sharing.canView(viewer, viewer, SharingType.SCREEN_TIME)).thenReturn(false);
        when(sharing.canView(viewer, subject, SharingType.LOCATION)).thenReturn(true);
        when(sharing.canView(viewer, subject, SharingType.SCREEN_TIME)).thenReturn(false);
        when(sharing.consentOf(viewer.getId())).thenReturn(SharingService.ConsentView.OFF);
        LocationPoint point = new LocationPoint(subject.getId(), 37.0, -122.0, 12.0, 80,
                Instant.parse("2027-01-02T06:00:00Z"));
        when(sharing.latestPoint(subject.getId())).thenReturn(Optional.of(point));
        when(sharing.history(any(), any())).thenReturn(List.of(point));

        var model = new ExtendedModelMap();
        SharingController controller = new SharingController(users, sharing);
        String view = controller.index(new TestingAuthenticationToken(viewer.getEmail(), ""), subject.getId(), model);

        assertEquals("sharing", view);
        assertEquals("Jan 1, 2027 10:00 PM",
                ((SharingController.LocationDisplayPoint) model.getAttribute("latestLocation")).recordedAt());
        @SuppressWarnings("unchecked")
        List<SharingController.LocationDisplayPoint> history =
                (List<SharingController.LocationDisplayPoint>) model.getAttribute("locationHistory");
        assertEquals("Jan 1, 2027 10:00 PM", history.getFirst().recordedAt());
    }

    private static UserAccount account(long id, String email, String name, String timezone) {
        UserAccount account = new UserAccount();
        account.setEmail(email);
        account.setDisplayName(name);
        account.setTimezone(timezone);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }
}
