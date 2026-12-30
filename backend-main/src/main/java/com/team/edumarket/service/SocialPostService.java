package com.team.edumarket.service;

import com.team.edumarket.dto.CreateSocialPostRequest;
import com.team.edumarket.dto.SocialPostDto;
import com.team.edumarket.repository.SocialPostRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SocialPostService {

    private static final Logger log = LoggerFactory.getLogger(SocialPostService.class);
    private static final List<String> ALLOWED_PLATFORMS = List.of(
            "LINKEDIN", "FACEBOOK", "X_TWITTER", "INSTAGRAM"
    );

    private final SocialPostRepository socialPostRepository;
    private final ZoneId appZone;

    @Autowired
    public SocialPostService(
            SocialPostRepository socialPostRepository,
            @Value("${edumarket.notifications.timezone:Asia/Dhaka}") String timezone
    ) {
        this.socialPostRepository = socialPostRepository;
        this.appZone = ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Asia/Dhaka");
    }

    public SocialPostService(SocialPostRepository socialPostRepository) {
        this(socialPostRepository, "Asia/Dhaka");
    }

    @Scheduled(fixedRate = 15000)
    @Transactional
    public void processScheduledPosts() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now(appZone));
        int publishedCount = socialPostRepository.publishDuePosts(now);
        if (publishedCount > 0) {
            log.info("[Auto-Poster Worker] Dispatched {} scheduled post(s).", publishedCount);
        }
    }

    public List<SocialPostDto> getAllPosts() {
        return socialPostRepository.findAll();
    }

    @Transactional
    public List<SocialPostDto> createMultiChannelPost(CreateSocialPostRequest req) {
        if (req == null || req.getPlatforms() == null || req.getPlatforms().isEmpty()) {
            throw new IllegalArgumentException("Select at least one target platform.");
        }
        if (req.getBaseContent() == null || req.getBaseContent().isBlank()) {
            throw new IllegalArgumentException("Post content cannot be empty.");
        }

        LocalDateTime now = LocalDateTime.now(appZone);
        LocalDateTime scheduledLdt;
        if (req.isPublishNow()) {
            scheduledLdt = now;
        } else if (req.getScheduledTime() != null && !req.getScheduledTime().isBlank()) {
            try {
                scheduledLdt = LocalDateTime.parse(req.getScheduledTime().trim());
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Invalid scheduledTime format. Expected ISO-8601 local date-time (yyyy-MM-ddTHH:mm).");
            }
            if (scheduledLdt.isBefore(now.minusMinutes(1))) {
                throw new IllegalArgumentException("Scheduled time cannot be in the past.");
            }
        } else {
            throw new IllegalArgumentException("scheduledTime is required when publishNow is false.");
        }

        String status = req.isPublishNow() ? "PUBLISHED" : "SCHEDULED";
        Timestamp scheduledTs = Timestamp.valueOf(scheduledLdt);
        Timestamp publishedTs = req.isPublishNow() ? Timestamp.valueOf(now) : null;
        String courseTitle = (req.getCourseTitle() != null && !req.getCourseTitle().isBlank())
                ? req.getCourseTitle().trim()
                : "General EduMarket Promo";

        for (String rawPlatform : req.getPlatforms()) {
            String platform = rawPlatform == null ? "" : rawPlatform.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_PLATFORMS.contains(platform)) {
                throw new IllegalArgumentException("Unsupported platform: " + rawPlatform);
            }

            String finalCopy = req.getBaseContent().trim();
            if (req.getPlatformOverrides() != null && req.getPlatformOverrides().containsKey(platform)) {
                String custom = req.getPlatformOverrides().get(platform);
                if (custom != null && !custom.isBlank()) {
                    finalCopy = custom.trim();
                }
            }

            socialPostRepository.insertPost(
                    req.getCampaignId(),
                    courseTitle,
                    platform,
                    finalCopy,
                    req.getHashtags(),
                    scheduledTs,
                    status,
                    publishedTs
            );
        }

        return socialPostRepository.findAll();
    }

    @Transactional
    public List<SocialPostDto> publishPostNow(Long postId) {
        if (postId == null || postId <= 0) {
            throw new IllegalArgumentException("Valid postId is required.");
        }
        socialPostRepository.markAsPublished(postId);
        return socialPostRepository.findAll();
    }

    @Transactional
    public List<SocialPostDto> deletePost(Long postId) {
        if (postId == null || postId <= 0) {
            throw new IllegalArgumentException("Valid postId is required.");
        }
        socialPostRepository.deleteById(postId);
        return socialPostRepository.findAll();
    }
}
