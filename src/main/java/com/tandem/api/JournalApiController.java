package com.tandem.api;

import com.tandem.model.JournalEntry;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.JournalService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Journal endpoints for the Android client.
 *
 * <p>Entries are personal by default: a viewer sees their own entries plus entries their owners
 * chose to share with members. Editing is limited to the owner; deletion follows the same
 * Master-Admin rule as the web journal.
 */
@RestController
@RequestMapping("/api/v1/journal")
public class JournalApiController extends ApiController {
    private final JournalService journal;

    public JournalApiController(UserAccountRepository users, JournalService journal) {
        super(users);
        this.journal = journal;
    }

    @GetMapping
    List<ApiDtos.JournalEntryDto> list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        return journal.listVisibleTo(viewer).stream()
                .map(entry -> toDto(entry, viewer))
                .toList();
    }

    @PostMapping
    ApiDtos.JournalEntryDto create(HttpServletRequest request, @RequestBody ApiRequests.JournalCreate body) {
        UserAccount viewer = actor(request);
        LocalDate date = parseDate(body.date(), viewer);
        String title = requireTitle(body.title());
        String content = body.content() == null ? "" : body.content();
        JournalEntry.Mood mood = parseEnum(JournalEntry.Mood.class, body.mood(), null, "mood");
        boolean hidden = body.hiddenFromMembers() == null || body.hiddenFromMembers();
        JournalEntry created = journal.create(viewer, date, title, content, mood, hidden);
        return toDto(created, viewer);
    }

    @PutMapping("/{id}")
    ApiDtos.JournalEntryDto update(HttpServletRequest request, @PathVariable Long id,
                                    @RequestBody ApiRequests.JournalUpdate body) {
        UserAccount viewer = actor(request);
        LocalDate date = parseDate(body.date(), viewer);
        String title = requireTitle(body.title());
        String content = body.content() == null ? "" : body.content();
        JournalEntry.Mood mood = parseEnum(JournalEntry.Mood.class, body.mood(), null, "mood");
        journal.edit(id, viewer, date, title, content, mood);
        return journal.listVisibleTo(viewer).stream()
                .filter(entry -> entry.getId().equals(id))
                .findFirst()
                .map(entry -> toDto(entry, viewer))
                .orElseThrow(() -> ApiException.notFound("That journal entry is unavailable."));
    }

    @PatchMapping("/{id}/visibility")
    ApiDtos.JournalEntryDto visibility(HttpServletRequest request, @PathVariable Long id,
                                        @RequestBody ApiRequests.JournalVisibility body) {
        UserAccount viewer = actor(request);
        journal.setHidden(id, body.hidden(), viewer);
        return journal.listVisibleTo(viewer).stream()
                .filter(entry -> entry.getId().equals(id))
                .findFirst()
                .map(entry -> toDto(entry, viewer))
                .orElseThrow(() -> ApiException.notFound("That journal entry is unavailable."));
    }

    @DeleteMapping("/{id}")
    void delete(HttpServletRequest request, @PathVariable Long id) {
        journal.delete(id, actor(request));
    }

    private static String requireTitle(String title) {
        if (title == null || title.isBlank()) throw ApiException.badRequest("Add a title for the entry.");
        if (title.length() > 160) throw ApiException.badRequest("Titles must be 160 characters or fewer.");
        return title.trim();
    }

    private static ApiDtos.JournalEntryDto toDto(JournalEntry entry, UserAccount viewer) {
        boolean admin = viewer.getRole() == UserAccount.Role.MASTER_ADMIN;
        boolean owner = entry.getOwner() != null && entry.getOwner().getId().equals(viewer.getId());
        return new ApiDtos.JournalEntryDto(
                entry.getId(),
                entry.getOwner() == null ? null : entry.getOwner().getId(),
                entry.getOwner() == null ? null : entry.getOwner().getDisplayName(),
                isoDate(entry.getEntryDate()),
                entry.getTitle(),
                entry.getContent(),
                entry.getMood() == null ? null : entry.getMood().name(),
                entry.isHiddenFromMembers(),
                admin || owner,
                admin,
                iso(entry.getCreatedAt()));
    }
}
