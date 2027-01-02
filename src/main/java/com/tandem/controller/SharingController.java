package com.tandem.controller;

import com.tandem.model.SharingType;
import com.tandem.model.UserAccount;
import com.tandem.repository.UserAccountRepository;
import com.tandem.service.SharingService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** Browser views and owner-controlled consent for location and screen-time sharing. */
@Controller
@RequestMapping("/sharing")
public class SharingController {
    private final UserAccountRepository users;
    private final SharingService sharing;

    public SharingController(UserAccountRepository users, SharingService sharing) {
        this.users = users;
        this.sharing = sharing;
    }

    @GetMapping
    String index(Authentication authentication, @RequestParam(required = false) Long subjectId, Model model) {
        UserAccount actor = actor(authentication);
        List<UserAccount> visible = users.findAll().stream()
                .filter(UserAccount::isActive)
                .filter(subject -> sharing.canView(actor, subject, SharingType.LOCATION)
                        || sharing.canView(actor, subject, SharingType.SCREEN_TIME))
                .sorted(Comparator.comparing(UserAccount::getDisplayName,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        if (visible.stream().noneMatch(subject -> subject.getId().equals(actor.getId()))) {
            visible = new java.util.ArrayList<>(visible);
            visible.add(actor);
        }
        UserAccount subject = visible.stream().filter(user -> user.getId().equals(subjectId)).findFirst()
                .orElse(actor);
        boolean locationVisible = sharing.canView(actor, subject, SharingType.LOCATION);
        boolean screenTimeVisible = sharing.canView(actor, subject, SharingType.SCREEN_TIME);
        SharingService.ConsentView ownConsent = sharing.consentOf(actor.getId());
        model.addAttribute("sharingPeople", visible);
        model.addAttribute("sharingSubject", subject);
        model.addAttribute("isOwnSharing", actor.getId().equals(subject.getId()));
        model.addAttribute("locationVisible", locationVisible);
        model.addAttribute("screenTimeVisible", screenTimeVisible);
        model.addAttribute("consent", ownConsent);
        if (locationVisible) {
            sharing.latestPoint(subject.getId()).ifPresent(point -> model.addAttribute("latestLocation", point));
            model.addAttribute("locationHistory", sharing.history(subject.getId(),
                    Instant.now().minus(24, ChronoUnit.HOURS)));
        }
        if (screenTimeVisible) {
            String timezone = subject.getTimezone();
            ZoneId zone = timezone == null || timezone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(timezone);
            LocalDate from = LocalDate.now(zone).minusDays(6);
            model.addAttribute("screenTimeDays", sharing.screenTime(subject.getId(), from));
        }
        return "sharing";
    }

    @PostMapping("/consent")
    String consent(Authentication authentication,
                   @RequestParam(defaultValue = "false") boolean locationEnabled,
                   @RequestParam(defaultValue = "false") boolean screenTimeEnabled) {
        sharing.updateConsent(actor(authentication), locationEnabled, screenTimeEnabled);
        return "redirect:/sharing?consentSaved";
    }

    /** A user-triggered browser fix; continuous/background location remains an Android capability. */
    @PostMapping("/location/publish")
    String publishLocation(Authentication authentication,
                           @RequestParam double latitude,
                           @RequestParam double longitude,
                           @RequestParam(required = false) Double accuracyMeters,
                           RedirectAttributes redirect) {
        UserAccount actor = actor(authentication);
        if (!sharing.consentOf(actor.getId()).locationEnabled()) {
            redirect.addFlashAttribute("sharingError", "Turn on location sharing before publishing a location.");
            return "redirect:/sharing";
        }
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180
                || (accuracyMeters != null && (!Double.isFinite(accuracyMeters)
                || accuracyMeters < 0 || accuracyMeters > 100_000))) {
            throw new IllegalArgumentException("Location coordinates or accuracy are out of range.");
        }
        sharing.saveLocationPoints(actor.getId(), List.of(new SharingService.LocationInput(
                latitude, longitude, accuracyMeters, null, Instant.now())));
        redirect.addFlashAttribute("locationPublished", true);
        return "redirect:/sharing";
    }

    private UserAccount actor(Authentication authentication) {
        return users.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
    }
}
