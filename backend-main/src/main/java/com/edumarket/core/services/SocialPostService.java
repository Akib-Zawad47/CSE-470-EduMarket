package com.edumarket.core.services;

import com.edumarket.core.models.CreateSocialPostRequest;
import com.edumarket.core.models.SocialPostDto;
import com.edumarket.core.repositories.SocialPostRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class SocialPostService {

    private static final List<String> ALLOWED_PLATFORMS = List.of(
            "LINKEDIN", "FACEBOOK", "X_TWITTER", "INSTAGRAM"
    );

    private final SocialPostRepository socialPostRepository;

    public SocialPostService(SocialPostRepository socialPostRepository) {
        this.socialPostRepository = socialPostRepository;
    }

    @Scheduled(fixedRate = 15000)
    public void processScheduledPosts() {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        int publishedCount = socialPostRepository.publishDuePosts(now);
        if (publishedCount > 0) {
            System.out.println("[Auto-Poster Worker] Dispatched " + publishedCount + " scheduled post(s).");
        }
    }

    public List<SocialPostDto> getAllPosts() {
        return socialPostRepository.findAll();
    }

    public List<SocialPostDto> createMultiChannelPost(CreateSocialPostRequest req) {
        if (req.getPlatforms() == null || req.getPlatforms().isEmpty()) {
            throw new IllegalArgumentException("Select at least one target platform.");
        }
        if (req.getBaseContent() == null || req.getBaseContent().isBlank()) {
            throw new IllegalArgumentException("Post content cannot be empty.");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime scheduledLdt = (req.getScheduledTime() != null && !req.getScheduledTime().isBlank())
                ? LocalDateTime.parse(req.getScheduledTime())
                : now;

        String status = req.isPublishNow() ? "PUBLISHED" : "SCHEDULED";
        Timestamp scheduledTs = Timestamp.valueOf(req.isPublishNow() ? now : scheduledLdt);
        Timestamp publishedTs = req.isPublishNow() ? Timestamp.valueOf(now) : null;
        String courseTitle = (req.getCourseTitle() != null && !req.getCourseTitle().isBlank())
                ? req.getCourseTitle().trim()
                : "General EduMarket Promo";

        for (String rawPlatform : req.getPlatforms()) {
            String platform = rawPlatform.trim().toUpperCase();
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

    public List<SocialPostDto> publishPostNow(Long postId) {
        socialPostRepository.markAsPublished(postId);
        return socialPostRepository.findAll();
    }

    public List<SocialPostDto> deletePost(Long postId) {
        socialPostRepository.deleteById(postId);
        return socialPostRepository.findAll();
    }
}