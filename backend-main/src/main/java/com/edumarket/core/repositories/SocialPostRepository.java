package com.edumarket.core.repositories;

import com.edumarket.core.models.SocialPostDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;

@Repository
public class SocialPostRepository {

    private final JdbcTemplate jdbcTemplate;

    public SocialPostRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private final RowMapper<SocialPostDto> rowMapper = (rs, rowNum) -> {
        SocialPostDto dto = new SocialPostDto();
        dto.setPostId(rs.getLong("post_id"));
        long cid = rs.getLong("campaign_id");
        dto.setCampaignId(rs.wasNull() ? null : cid);
        dto.setCourseTitle(rs.getString("course_title"));
        dto.setPlatform(rs.getString("platform"));
        dto.setContent(rs.getString("content"));
        dto.setHashtags(rs.getString("hashtags"));
        Timestamp sched = rs.getTimestamp("scheduled_time");
        dto.setScheduledTime(sched != null ? sched.toLocalDateTime().toString() : null);
        dto.setStatus(rs.getString("status"));
        Timestamp pub = rs.getTimestamp("published_time");
        dto.setPublishedTime(pub != null ? pub.toLocalDateTime().toString() : null);
        return dto;
    };

    public List<SocialPostDto> findAll() {
        String sql = """
            SELECT post_id, campaign_id, course_title, platform, content, hashtags,
                   scheduled_time, status, published_time
            FROM social_posts
            ORDER BY post_id DESC
            """;
        return jdbcTemplate.query(sql, rowMapper);
    }

    public void insertPost(Long campaignId, String courseTitle, String platform,
                           String content, String hashtags, Timestamp scheduledTime,
                           String status, Timestamp publishedTime) {
        String sql = """
            INSERT INTO social_posts
                (campaign_id, course_title, platform, content, hashtags, scheduled_time, status, published_time)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        jdbcTemplate.update(sql, campaignId, courseTitle, platform, content,
                hashtags, scheduledTime, status, publishedTime);
    }

    public int markAsPublished(Long postId) {
        String sql = """
            UPDATE social_posts
            SET status = 'PUBLISHED', published_time = CURRENT_TIMESTAMP
            WHERE post_id = ?
            """;
        return jdbcTemplate.update(sql, postId);
    }

    

    public int deleteById(Long postId) {
        return jdbcTemplate.update("DELETE FROM social_posts WHERE post_id = ?", postId);
    }

    public int publishDuePosts(Timestamp now) {
    String sql = """
        UPDATE social_posts
        SET status = 'PUBLISHED', published_time = ?
        WHERE status = 'SCHEDULED' AND scheduled_time <= ?
        """;
    return jdbcTemplate.update(sql, now, now);
    }
}