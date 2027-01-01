package com.tandem.api;

import com.tandem.model.MobileSession;
import com.tandem.model.TaskRecord;
import com.tandem.model.UserAccount;
import com.tandem.repository.MobileSessionRepository;
import com.tandem.repository.TaskRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that the task endpoints return the field names and shapes the Android
 * {@code TaskDto} model expects.
 */
@WebMvcTest(controllers = TaskApiController.class)
@Import(com.tandem.config.SecurityConfig.class)
class TaskApiContractTest {
    @Autowired MockMvc mvc;

    @MockBean UserAccountRepository users;
    @MockBean TaskRepository tasks;
    @MockBean TaskService taskService;
    @MockBean MemberDataVisibilityService visibility;
    @MockBean MobileSessionRepository sessions;
    @MockBean com.tandem.api.MobileTokenService tokens;
    @MockBean PersistentTokenRepository persistentTokens;
    @MockBean RememberMeServices rememberMeServices;
    @MockBean com.tandem.security.LoginRateLimiter loginRateLimiter;
    @MockBean JdbcTemplate jdbc;

    private UserAccount owner;

    @BeforeEach
    void setUp() throws Exception {
        owner = new UserAccount();
        owner.setEmail("member@example.test");
        owner.setDisplayName("Member");
        java.lang.reflect.Field id = UserAccount.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(owner, 42L);

        MobileSession session = new MobileSession();
        session.setSessionIdForCreation("session-1");
        session.setUserForCreation(owner);
        session.setDeviceNameForCreation("Pixel");
        session.setPlatformForCreation("Android");
        session.rotate("hash", "secret", Instant.now().plusSeconds(3600));
        when(tokens.resolve(org.mockito.ArgumentMatchers.startsWith("Bearer ")))
                .thenReturn(Optional.of(session));
    }

    @Test
    void taskListReturnsTheFieldsTheAndroidModelExpects() throws Exception {
        when(visibility.allows(any(), any(), anyString(), any())).thenReturn(true);
        TaskRecord task = new TaskRecord();
        java.lang.reflect.Field taskId = TaskRecord.class.getDeclaredField("id");
        taskId.setAccessible(true);
        taskId.set(task, 7L);
        task.setTitle("Write the report");
        task.setDescription("Draft section one");
        task.setCategory("Work");
        task.setPriority(TaskRecord.Priority.HIGH);
        task.setStatus(TaskRecord.Status.PENDING);
        task.setDeadline(LocalDate.of(2026, 1, 31));
        task.setOwner(owner);
        task.setEstimatedMinutes(45);

        org.mockito.Mockito.lenient().when(tasks.findVisiblePageTo(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.nullable(TaskRecord.Status.class),
                org.mockito.ArgumentMatchers.nullable(String.class),
                org.mockito.ArgumentMatchers.nullable(String.class),
                org.mockito.ArgumentMatchers.nullable(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(task), PageRequest.of(0, 30), 1));

        mvc.perform(get("/api/v1/tasks").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items[0].id").isNumber())
                .andExpect(jsonPath("$.items[0].title").value("Write the report"))
                .andExpect(jsonPath("$.items[0].description").value("Draft section one"))
                .andExpect(jsonPath("$.items[0].category").value("Work"))
                .andExpect(jsonPath("$.items[0].priority").value("HIGH"))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].deadline").value("2026-01-31"))
                .andExpect(jsonPath("$.items[0].estimatedMinutes").value(45))
                .andExpect(jsonPath("$.items[0].actualMinutes").value(0))
                .andExpect(jsonPath("$.items[0].canEdit").value(true))
                .andExpect(jsonPath("$.items[0].canDelete").value(true))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(30))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void creatingATaskRequiresATitle() throws Exception {
        mvc.perform(post("/api/v1/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .header("X-Service-Operation-ID", "op-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Work\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void creatingATaskWithAnUnknownPriorityIsRejected() throws Exception {
        mvc.perform(post("/api/v1/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Task\",\"category\":\"Work\",\"priority\":\"EXTREME\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void creatingATaskWithAMalformedDeadlineIsRejected() throws Exception {
        mvc.perform(post("/api/v1/tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Task\",\"category\":\"Work\",\"priority\":\"HIGH\",\"deadline\":\"31-01-2026\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }
}
