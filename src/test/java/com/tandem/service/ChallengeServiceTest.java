package com.tandem.service;

import com.tandem.model.UserAccount;
import com.tandem.model.Challenge;
import com.tandem.repository.ChallengeRepository;
import com.tandem.service.MemberDataVisibilityService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ChallengeServiceTest {
    @Test
    void rejectsChallengeEndingBeforeItStarts() {
        UserAccount admin = new UserAccount();
        admin.setRole(UserAccount.Role.MASTER_ADMIN);
        ChallengeService service = new ChallengeService(null, null, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> service.create(
                admin, "Reading", "Read every day", 10, "pages",
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1), false));
    }

    @Test
    void explicitChallengeDenialBlocksParticipationEvenWhenLegacyRecordIsVisible() {
        ChallengeRepository challenges = mock(ChallengeRepository.class);
        Challenge challenge = mock(Challenge.class);
        UserAccount creator = mock(UserAccount.class);
        UserAccount member = mock(UserAccount.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        when(challenge.getDeletedAt()).thenReturn(null);
        when(challenge.getCreator()).thenReturn(creator);
        when(creator.getId()).thenReturn(1L);
        when(member.getId()).thenReturn(2L);
        when(member.getRole()).thenReturn(UserAccount.Role.USER);
        when(challenges.findById(4L)).thenReturn(Optional.of(challenge));
        when(visibility.mayView(creator, member, "CHALLENGES", true)).thenReturn(false);
        ChallengeService service = new ChallengeService(challenges, null, null, null, null, visibility);

        assertThrows(AccessDeniedException.class, () -> service.join(4L, member));
    }
}
