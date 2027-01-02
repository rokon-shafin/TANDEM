package com.tandem.service;

import com.tandem.model.LearningPath;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.GoalRepository;
import com.tandem.repository.LearningPathRepository;
import com.tandem.repository.LearningTopicRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LearningPathServiceTest {
    @Test
    void deleteRequiresAnExplicitLearningDeleteGrant() {
        LearningPathRepository paths = mock(LearningPathRepository.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        MemberDataVisibilityService visibility = mock(MemberDataVisibilityService.class);
        LearningPath path = mock(LearningPath.class);
        UserAccount owner = mock(UserAccount.class);
        UserAccount member = mock(UserAccount.class);
        when(path.getOwner()).thenReturn(owner);
        when(path.getTitle()).thenReturn("Language practice");
        when(paths.findById(17L)).thenReturn(Optional.of(path));
        LearningPathService service = new LearningPathService(paths, mock(LearningTopicRepository.class),
                mock(GoalRepository.class), audit, visibility);

        when(visibility.allowsDeleteWhenExplicitlyGranted(owner, member, "LEARNING")).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.delete(17L, member, "cleanup"));
        verify(paths, never()).delete(path);

        when(visibility.allowsDeleteWhenExplicitlyGranted(owner, member, "LEARNING")).thenReturn(true);
        service.delete(17L, member, "cleanup");
        verify(visibility, org.mockito.Mockito.times(2))
                .allowsDeleteWhenExplicitlyGranted(owner, member, "LEARNING");
        verify(audit).save(org.mockito.ArgumentMatchers.any());
        verify(paths).delete(path);
    }
}
