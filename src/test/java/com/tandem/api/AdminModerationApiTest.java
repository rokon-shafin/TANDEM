package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.UserAccount;
import com.tandem.repository.AuditLogRepository;
import com.tandem.repository.InvitationRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountService;
import com.tandem.service.AdminModerationService;
import com.tandem.service.FeatureAccessService;
import com.tandem.service.MemberDataVisibilityService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminModerationApiTest {

    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final AdminModerationService moderation = mock(AdminModerationService.class);
    private final AdminApiController controller = new AdminApiController(users,
            mock(AccountService.class), mock(MemberDataVisibilityService.class),
            mock(InvitationRepository.class), mock(FeatureAccessService.class),
            mock(AuditLogRepository.class), moderation);

    private static UserAccount user(long id, UserAccount.Role role) {
        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        return user;
    }

    private final UserAccount admin = user(1L, UserAccount.Role.MASTER_ADMIN);
    private final UserAccount member = user(2L, UserAccount.Role.USER);

    private MockHttpServletRequest requestAs(UserAccount actor) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MobileSession session = mock(MobileSession.class);
        when(session.getUser()).thenReturn(actor);
        ApiAuthContext.set(request, session);
        return request;
    }

    @Test
    void memberCannotUseModerationEndpoints() {
        ApiException ex = assertThrows(ApiException.class,
                () -> controller.clearData(2L, "tasks", requestAs(member)));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verifyNoInteractions(moderation);
    }

    @Test
    void adminClearReturnsContractShape() {
        when(users.findById(2L)).thenReturn(Optional.of(member));
        when(moderation.clearCategory(admin, member, "tasks"))
                .thenReturn(new AdminModerationService.ModerationResult("tasks", 5));

        ApiDtos.AdminDataDeleteDto dto = controller.clearData(2L, "tasks", requestAs(admin));

        assertEquals(2L, dto.userId());
        assertEquals("tasks", dto.category());
        assertNull(dto.itemId());
        assertEquals(5, dto.deletedCount());
    }

    @Test
    void adminTargetIsProtectedAndUnknownCategoryListsSupportedOnes() {
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        ApiException protectedEx = assertThrows(ApiException.class,
                () -> controller.clearData(1L, "tasks", requestAs(admin)));
        assertEquals(HttpStatus.FORBIDDEN, protectedEx.getStatus());

        when(users.findById(2L)).thenReturn(Optional.of(member));
        ApiException unknownEx = assertThrows(ApiException.class,
                () -> controller.clearData(2L, "calendar", requestAs(admin)));
        assertEquals(HttpStatus.BAD_REQUEST, unknownEx.getStatus());
        assertTrue(unknownEx.getMessage().contains("tasks"));
        assertTrue(unknownEx.getMessage().contains("screen-time"));
        verifyNoInteractions(moderation);
    }

    @Test
    void countsAndItemDeleteDelegateToTheService() {
        when(users.findById(2L)).thenReturn(Optional.of(member));
        when(moderation.counts(admin, member)).thenReturn(Map.of("tasks", 3L));
        when(moderation.deleteItem(admin, member, "journal", "9"))
                .thenReturn(new AdminModerationService.ModerationResult("journal", 1));

        assertEquals(3L, controller.dataCounts(2L, requestAs(admin)).counts().get("tasks"));
        ApiDtos.AdminDataDeleteDto dto =
                controller.deleteDataItem(2L, "journal", "9", requestAs(admin));
        assertEquals("9", dto.itemId());
        assertEquals(1, dto.deletedCount());
    }
}
