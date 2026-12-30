package com.team.edumarket.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Maps the "reward_point_transactions" audit ledger table.
 */
@Entity
@Table(name = "reward_point_transactions")
public class RewardPointTransaction {

    public static final String TYPE_CHECKOUT_REDEEM = "CHECKOUT_REDEEM";
    public static final String TYPE_MANUAL_REDEEM = "MANUAL_REDEEM";
    public static final String TYPE_REFERRAL_BONUS = "REFERRAL_BONUS";
    public static final String TYPE_REFUND_RESTORE = "REFUND_RESTORE";
    public static final String TYPE_ADMIN_ADJUST = "ADMIN_ADJUST";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "tx_id")
    private Long txId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "delta_points", nullable = false)
    private Integer deltaPoints;

    @Column(name = "balance_after", nullable = false)
    private Integer balanceAfter;

    @Column(name = "tx_type", nullable = false, length = 30)
    private String txType;

    @Column(name = "reference_type", length = 30)
    private String referenceType;

    @Column(name = "reference_id")
    private Long referenceId;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getTxId() { return txId; }
    public void setTxId(Long txId) { this.txId = txId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Integer getDeltaPoints() { return deltaPoints; }
    public void setDeltaPoints(Integer deltaPoints) { this.deltaPoints = deltaPoints; }
    public Integer getBalanceAfter() { return balanceAfter; }
    public void setBalanceAfter(Integer balanceAfter) { this.balanceAfter = balanceAfter; }
    public String getTxType() { return txType; }
    public void setTxType(String txType) { this.txType = txType; }
    public String getReferenceType() { return referenceType; }
    public void setReferenceType(String referenceType) { this.referenceType = referenceType; }
    public Long getReferenceId() { return referenceId; }
    public void setReferenceId(Long referenceId) { this.referenceId = referenceId; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
