package com.edumarket.core.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Maps the "students" table so checkout can validate student accounts and redeem reward points.
 */
@Entity
@Table(name = "students")
public class StudentAccount {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "major", length = 100)
    private String major;

    @Column(name = "level", length = 30)
    private String level;

    @Column(name = "reward_points", nullable = false)
    private Integer rewardPoints = 0;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public Integer getRewardPoints() { return rewardPoints; }
    public void setRewardPoints(Integer rewardPoints) { this.rewardPoints = rewardPoints; }
}
