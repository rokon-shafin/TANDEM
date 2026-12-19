package com.tandem.api;

import com.tandem.model.Achievement;
import com.tandem.model.UserAccount;
import com.tandem.model.UserAchievement;
import com.tandem.repository.AchievementRepository;
import com.tandem.repository.UserAccountRepository;
import com.tandem.repository.UserAchievementRepository;
import com.tandem.service.AchievementService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Achievement endpoints for the Android client.
 *
 * <p>The catalogue is shared by every account, while the earned history is per account, so the
 * response reports both the definition and whether the signed-in account has earned it.
 */
@RestController
@RequestMapping("/api/v1/achievements")
public class AchievementApiController extends ApiController {
    private final AchievementRepository achievements;
    private final UserAchievementRepository earned;
    private final AchievementService achievementService;

    public AchievementApiController(UserAccountRepository users, AchievementRepository achievements,
                                    UserAchievementRepository earned, AchievementService achievementService) {
        super(users);
        this.achievements = achievements;
        this.earned = earned;
        this.achievementService = achievementService;
    }

    @GetMapping
    ApiDtos.AchievementSummaryDto list(HttpServletRequest request) {
        UserAccount viewer = actor(request);
        // Evaluate first so newly earned badges appear without a separate call.
        achievementService.evaluate(viewer);

        Map<String, String> earnedAt = new LinkedHashMap<>();
        for (UserAchievement row : earned.findAllByUserIdOrderByEarnedAtDesc(viewer.getId())) {
            earnedAt.put(row.getAchievement().getCode(), iso(row.getEarnedAt()));
        }

        List<ApiDtos.AchievementDto> rows = achievements.findAll().stream()
                .map(achievement -> new ApiDtos.AchievementDto(achievement.getId(), achievement.getCode(),
                        achievement.getTitle(), achievement.getDescription(),
                        earnedAt.containsKey(achievement.getCode()), earnedAt.get(achievement.getCode())))
                .toList();

        AchievementService.Streak streak = achievementService.streak(viewer);
        long earnedCount = rows.stream().filter(ApiDtos.AchievementDto::earned).count();
        return new ApiDtos.AchievementSummaryDto(rows,
                new ApiDtos.StreakDto(streak.current(), streak.longest()),
                earnedCount, rows.size());
    }
}
