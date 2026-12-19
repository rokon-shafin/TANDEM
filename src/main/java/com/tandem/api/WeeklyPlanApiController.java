package com.tandem.api;

import com.tandem.model.UserAccount;
import com.tandem.model.WeeklyPlan;
import com.tandem.model.WeeklyPlanTask;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.MemberDataVisibilityService;
import com.tandem.service.WeeklyPlanService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/**
 * Weekly-plan endpoints for the Android client.
 *
 * <p>Plans are owned per member and may be shared with the workspace, so the endpoint enforces the
 * same visibility rule as the web weekly screen: a member may read a shared plan but only the
 * owner may edit it.
 */
@RestController
@RequestMapping("/api/v1/weekly")
public class WeeklyPlanApiController extends ApiController {
    private final WeeklyPlanService weekly;
    private final MemberDataVisibilityService visibility;

    public WeeklyPlanApiController(UserAccountRepository users, WeeklyPlanService weekly,
                                   MemberDataVisibilityService visibility) {
        super(users);
        this.weekly = weekly;
        this.visibility = visibility;
    }

    @GetMapping
    ApiDtos.WeeklyPlanDto week(HttpServletRequest request,
                               @RequestParam(name = "week", required = false) String week,
                               @RequestParam(name = "ownerId", required = false) Long ownerId) {
        UserAccount viewer = actor(request);
        UserAccount owner = ownerId == null ? viewer : users.findById(ownerId)
                .orElseThrow(() -> ApiException.notFound("That member is unavailable."));
        if (!visibility.mayView(owner, viewer, "WEEKLY_PLAN", owner.getId().equals(viewer.getId()))) {
            throw ApiException.forbidden("That member's weekly plan is not shared with your account.");
        }
        LocalDate monday = resolveMonday(week, viewer);
        WeeklyPlan plan = weekly.plan(owner, monday);
        WeeklyPlanService.Review review = weekly.review(owner, monday);
        List<ApiDtos.WeeklyAllocationDto> allocations = weekly.allocations(owner, monday).stream()
                .map(this::toAllocation)
                .toList();
        List<ApiDtos.WeeklyOwnerDto> owners = users.findAll().stream()
                .filter(candidate -> visibility.mayView(candidate, viewer, "WEEKLY_PLAN",
                        candidate.getId().equals(viewer.getId())))
                .map(candidate -> new ApiDtos.WeeklyOwnerDto(candidate.getId(), candidate.getDisplayName()))
                .toList();
        return new ApiDtos.WeeklyPlanDto(
                isoDate(monday),
                isoDate(monday.plusDays(6)),
                owner.getId(),
                owner.getDisplayName(),
                plan == null ? null : plan.getPriorities(),
                plan == null ? null : plan.getReflection(),
                plan == null ? null : plan.getNextWeekNotes(),
                plan == null ? 0 : plan.getTargetTasks(),
                plan == null ? 0 : plan.getPlannedFocusMinutes(),
                owner.getId().equals(viewer.getId()),
                owners,
                allocations,
                new ApiDtos.WeeklyReviewDto(
                        review.completedTasks(),
                        review.unfinishedTasks(),
                        review.goalsProgress(),
                        review.focusMinutes(),
                        review.scheduledMinutes(),
                        review.habitChecks()));
    }

    @PostMapping
    ApiDtos.WeeklyPlanDto save(HttpServletRequest request, @RequestBody ApiRequests.WeeklyPlanSave body) {
        UserAccount viewer = actor(request);
        LocalDate monday = resolveMonday(body == null ? null : body.weekStart(), viewer);
        weekly.save(viewer,
                monday,
                body == null ? null : body.priorities(),
                body == null ? null : body.reflection(),
                body == null ? null : body.nextWeekNotes(),
                body == null ? 0 : body.targetTasks(),
                body == null ? 0 : body.plannedFocusMinutes());
        return week(request, monday.toString(), null);
    }

    @PostMapping("/tasks")
    ApiDtos.WeeklyPlanDto allocate(HttpServletRequest request, @RequestBody ApiRequests.WeeklyAllocationWrite body) {
        UserAccount viewer = actor(request);
        if (body == null || body.taskId() == null) {
            throw ApiException.badRequest("Choose a task to schedule.");
        }
        LocalDate monday = resolveMonday(body.weekStart(), viewer);
        LocalDate plannedDay = parseDate(body.plannedDay(), viewer);
        weekly.allocate(viewer, monday, body.taskId(), plannedDay);
        return week(request, monday.toString(), null);
    }

    private LocalDate resolveMonday(String value, UserAccount viewer) {
        LocalDate day = parseDate(value, viewer);
        return day.with(DayOfWeek.MONDAY);
    }

    private ApiDtos.WeeklyAllocationDto toAllocation(WeeklyPlanTask allocation) {
        return new ApiDtos.WeeklyAllocationDto(
                allocation.getId(),
                allocation.getTask() == null ? null : allocation.getTask().getId(),
                allocation.getTask() == null ? null : allocation.getTask().getTitle(),
                isoDate(allocation.getPlannedDay()));
    }
}
