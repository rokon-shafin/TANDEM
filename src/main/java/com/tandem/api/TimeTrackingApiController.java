package com.tandem.api;

import com.tandem.model.TimeEntry;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.TimeTrackingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Time-tracking endpoints for the Android client.
 *
 * <p>Mirrors the web timer: one running timer per account, started against either a task or a
 * scheduled activity, and stopped to credit the elapsed time back onto the task.
 */
@RestController
@RequestMapping("/api/v1/time")
public class TimeTrackingApiController extends ApiController {
    private final TimeTrackingService timeTracking;

    public TimeTrackingApiController(UserAccountRepository users, TimeTrackingService timeTracking) {
        super(users);
        this.timeTracking = timeTracking;
    }

    @GetMapping
    ApiDtos.TimeTrackerDto state(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        TimeEntry active = timeTracking.active(viewer);
        List<ApiDtos.TimeEntryDto> recent = timeTracking.recent(viewer).stream()
                .map(entry -> toDto(entry))
                .toList();
        return new ApiDtos.TimeTrackerDto(active == null ? null : toDto(active), recent);
    }

    @PostMapping("/start")
    ApiDtos.TimeEntryDto start(HttpServletRequest request, @RequestBody ApiRequests.TimeStart body) {
        UserAccount viewer = actor(request);
        Long taskId = body == null ? null : body.taskId();
        Long activityId = body == null ? null : body.activityId();
        String notes = body == null ? null : body.notes();
        TimeEntry started = timeTracking.start(viewer, taskId, activityId, notes);
        return toDto(started);
    }

    @PostMapping("/stop")
    ApiDtos.TimeEntryDto stop(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        timeTracking.stop(viewer);
        TimeEntry active = timeTracking.active(viewer);
        if (active != null) return toDto(active);
        List<TimeEntry> recent = timeTracking.recent(viewer);
        return recent.isEmpty() ? null : toDto(recent.get(0));
    }

    private static ApiDtos.TimeEntryDto toDto(TimeEntry entry) {
        return new ApiDtos.TimeEntryDto(
                entry.getId(),
                entry.getOwner() == null ? null : entry.getOwner().getId(),
                entry.getTask() == null ? null : String.valueOf(entry.getTask().getId()),
                entry.getTask() == null ? null : entry.getTask().getTitle(),
                entry.getActivity() == null ? null : entry.getActivity().getId(),
                entry.getActivity() == null ? null : entry.getActivity().getTitle(),
                iso(entry.getStartedAt()),
                iso(entry.getStoppedAt()),
                entry.getDurationSeconds() == null ? 0L : entry.getDurationSeconds(),
                entry.getNotes(),
                entry.isRunning());
    }
}
