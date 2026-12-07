package com.edumarket.core.models;

import java.util.List;
import java.util.Map;

public class CreateSocialPostRequest {
    private Long campaignId;
    private String courseTitle;
    private List<String> platforms;
    private String baseContent;
    private Map<String, String> platformOverrides;
    private String hashtags;
    private String scheduledTime;
    private boolean publishNow;

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }
    public String getCourseTitle() { return courseTitle; }
    public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }
    public List<String> getPlatforms() { return platforms; }
    public void setPlatforms(List<String> platforms) { this.platforms = platforms; }
    public String getBaseContent() { return baseContent; }
    public void setBaseContent(String baseContent) { this.baseContent = baseContent; }
    public Map<String, String> getPlatformOverrides() { return platformOverrides; }
    public void setPlatformOverrides(Map<String, String> platformOverrides) { this.platformOverrides = platformOverrides; }
    public String getHashtags() { return hashtags; }
    public void setHashtags(String hashtags) { this.hashtags = hashtags; }
    public String getScheduledTime() { return scheduledTime; }
    public void setScheduledTime(String scheduledTime) { this.scheduledTime = scheduledTime; }
    public boolean isPublishNow() { return publishNow; }
    public void setPublishNow(boolean publishNow) { this.publishNow = publishNow; }
}