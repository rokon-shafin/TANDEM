package com.tandem.api;

import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.AccountService;
import com.tandem.service.FeatureAccessService;
import com.tandem.service.MemberDataVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Settings, profile and module-access endpoints for the Android client. */
@RestController
@RequestMapping("/api/v1")
public class SettingsApiController extends ApiController {
    private final AccountService accounts;
    private final FeatureAccessService featureAccess;
    private final MemberDataVisibilityService permissions;

    public SettingsApiController(UserAccountRepository users, AccountService accounts,
                                 FeatureAccessService featureAccess, MemberDataVisibilityService permissions) {
        super(users);
        this.accounts = accounts;
        this.featureAccess = featureAccess;
        this.permissions = permissions;
    }

    @GetMapping("/settings")
    ApiDtos.SettingsDto settings(HttpServletRequest request) {
        return dto(actor(request));
    }

    @PatchMapping("/settings")
    ApiDtos.SettingsDto updateSettings(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                        @RequestBody ApiRequests.ProfileUpdate body, HttpServletRequest request) {
        UserAccount user = actor(request);
        if (body == null) throw ApiException.badRequest("Choose the settings to update.");
        if (body.displayName() != null && !body.displayName().isBlank()) {
            accounts.updateDisplayName(user, body.displayName().trim());
        }
        if (body.timezone() != null && !body.timezone().isBlank()) {
            user.setTimezone(body.timezone().trim());
        }
        if (body.taskReminderMinutes() != null) {
            user.setTaskReminderMinutes(body.taskReminderMinutes());
        }
        if (body.theme() != null || body.accent() != null || body.background() != null
                || body.compact() != null || body.reduceMotion() != null) {
            user.setAppearance(
                    body.theme() == null ? user.getAppearanceTheme() : body.theme(),
                    body.accent() == null ? user.getAccentPalette() : body.accent(),
                    body.background() == null ? user.getBackgroundStyle() : body.background(),
                    body.compact() == null ? user.isCompactDensity() : body.compact(),
                    body.reduceMotion() == null ? user.isReduceMotion() : body.reduceMotion());
        }
        if (body.quietHoursStart() != null || body.quietHoursEnd() != null) {
            java.time.LocalTime start = body.quietHoursStart() == null ? user.getQuietHoursStart()
                    : parseQuietTime(body.quietHoursStart());
            java.time.LocalTime end = body.quietHoursEnd() == null ? user.getQuietHoursEnd()
                    : parseQuietTime(body.quietHoursEnd());
            user.setQuietHours(start, end);
        }
        if (body.accountabilityEarlyReminderMinutes() != null) {
            user.setAccountabilityEarlyReminderMinutes(body.accountabilityEarlyReminderMinutes());
        }
        users.save(user);
        return dto(user);
    }

    /** Parses a quiet-hours time, rejecting anything that is not a 24-hour clock time. */
    private static java.time.LocalTime parseQuietTime(String value) {
        try {
            return java.time.LocalTime.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Use a 24-hour time such as 22:30.");
        }
    }

    @PostMapping("/settings/password")
    ResponseEntity<Void> changePassword(@RequestHeader(value = "X-Service-Operation-ID", required = false) String operationId,
                                         @RequestBody ApiRequests.PasswordChange body, HttpServletRequest request) {
        UserAccount user = actor(request);
        if (body == null || body.currentPassword() == null || body.newPassword() == null) {
            throw ApiException.badRequest("Enter your current and new password.");
        }
        accounts.changePassword(user, body.currentPassword(), body.newPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/access")
    List<ApiDtos.ModuleAccessDto> access(HttpServletRequest request) {
        UserAccount user = actor(request);
        java.util.Set<String> enabled = featureAccess.enabledIds(user);
        return featureAccess.options().stream()
                .map(option -> {
                    boolean on = enabled.contains(option.id());
                    String module = permissionModule(option.id());
                    boolean create = on && (module == null || permissions.allows(user, user, module,
                            MemberDataVisibilityService.Operation.CREATE));
                    boolean edit = on && (module == null || permissions.allows(user, user, module,
                            MemberDataVisibilityService.Operation.EDIT));
                    boolean delete = on && (module == null || permissions.allows(user, user, module,
                            MemberDataVisibilityService.Operation.DELETE));
                    return new ApiDtos.ModuleAccessDto(option.id(), on, create, edit, delete);
                })
                .toList();
    }

    private static String permissionModule(String feature) {
        return switch (feature) {
            case "TASKS", "ATTACHMENTS", "QUICK_CAPTURE" -> "TASKS";
            case "GOALS" -> "GOALS";
            case "CALENDAR" -> "CALENDAR";
            case "PLANNER" -> "PLANNER";
            case "WEEKLY_PLAN" -> "WEEKLY_PLAN";
            case "CLASS_ROUTINE" -> "ROUTINE";
            case "HABITS" -> "HABITS";
            case "FOCUS" -> "FOCUS";
            case "TIME_TRACKING" -> "TIME_TRACKING";
            case "LEARNING" -> "LEARNING";
            case "KNOWLEDGE" -> "KNOWLEDGE";
            case "JOURNAL" -> "JOURNAL";
            case "CHALLENGES" -> "CHALLENGES";
            case "DAILY_REVIEW" -> "DAILY_REVIEW";
            case "ACHIEVEMENTS" -> "ACHIEVEMENTS";
            default -> null;
        };
    }

    private ApiDtos.SettingsDto dto(UserAccount user) {
        return new ApiDtos.SettingsDto(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getRole().name(), user.getTimezone(), user.getTaskReminderMinutes(),
                user.getAppearanceTheme(), user.getAccentPalette(), user.getBackgroundStyle(),
                user.isCompactDensity(), user.isReduceMotion(),
                user.getQuietHoursStart() == null ? null : user.getQuietHoursStart().toString(),
                user.getQuietHoursEnd() == null ? null : user.getQuietHoursEnd().toString(),
                user.getAccountabilityEarlyReminderMinutes());
    }
}
