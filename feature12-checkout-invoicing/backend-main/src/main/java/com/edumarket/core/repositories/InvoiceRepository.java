package com.edumarket.core.repositories;

import com.edumarket.core.models.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    interface InvoiceDetailProjection {
        Long getInvoiceId();
        String getInvoiceNumber();
        Long getPaymentId();
        Long getEnrollmentId();
        Long getStudentId();
        String getStudentName();
        String getStudentEmail();
        String getStudentMajor();
        String getStudentLevel();
        Long getCourseId();
        String getCourseTitle();
        BigDecimal getOriginalPrice();
        BigDecimal getPromoDiscount();
        String getCouponCode();
        String getPromotionType();
        String getPaymentMethod();
        String getPaymentStatus();
        BigDecimal getTotalAmount();
        Date getIssueDate();
        Timestamp getTransactionDate();
    }

    @Query(value = """
            SELECT inv.invoice_id AS invoiceId,
                   inv.invoice_number AS invoiceNumber,
                   pay.payment_id AS paymentId,
                   e.enrollment_id AS enrollmentId,
                   e.student_id AS studentId,
                   u.name AS studentName,
                   u.email AS studentEmail,
                   COALESCE(s.major, '') AS studentMajor,
                   COALESCE(s.level, '') AS studentLevel,
                   c.course_id AS courseId,
                   c.title AS courseTitle,
                   c.price AS originalPrice,
                   GREATEST(c.price - inv.total_amount, 0) AS promoDiscount,
                   p.coupon_code AS couponCode,
                   p.type AS promotionType,
                   pay.payment_method AS paymentMethod,
                   pay.payment_status AS paymentStatus,
                   inv.total_amount AS totalAmount,
                   inv.issue_date AS issueDate,
                   pay.transaction_date AS transactionDate
            FROM invoices inv
            JOIN payments pay ON pay.payment_id = inv.payment_id
            JOIN enrollments e ON e.enrollment_id = pay.enrollment_id
            JOIN users u ON u.user_id = e.student_id
            LEFT JOIN students s ON s.user_id = e.student_id
            JOIN courses c ON c.course_id = e.course_id
            LEFT JOIN promotions p ON p.promotion_id = pay.promotion_id
            WHERE (:studentId IS NULL OR e.student_id = :studentId)
            ORDER BY inv.invoice_id DESC
            """, nativeQuery = true)
    List<InvoiceDetailProjection> findInvoiceDetails(@Param("studentId") Long studentId);

    @Query(value = """
            SELECT inv.invoice_id AS invoiceId,
                   inv.invoice_number AS invoiceNumber,
                   pay.payment_id AS paymentId,
                   e.enrollment_id AS enrollmentId,
                   e.student_id AS studentId,
                   u.name AS studentName,
                   u.email AS studentEmail,
                   COALESCE(s.major, '') AS studentMajor,
                   COALESCE(s.level, '') AS studentLevel,
                   c.course_id AS courseId,
                   c.title AS courseTitle,
                   c.price AS originalPrice,
                   GREATEST(c.price - inv.total_amount, 0) AS promoDiscount,
                   p.coupon_code AS couponCode,
                   p.type AS promotionType,
                   pay.payment_method AS paymentMethod,
                   pay.payment_status AS paymentStatus,
                   inv.total_amount AS totalAmount,
                   inv.issue_date AS issueDate,
                   pay.transaction_date AS transactionDate
            FROM invoices inv
            JOIN payments pay ON pay.payment_id = inv.payment_id
            JOIN enrollments e ON e.enrollment_id = pay.enrollment_id
            JOIN users u ON u.user_id = e.student_id
            LEFT JOIN students s ON s.user_id = e.student_id
            JOIN courses c ON c.course_id = e.course_id
            LEFT JOIN promotions p ON p.promotion_id = pay.promotion_id
            WHERE inv.invoice_id = :invoiceId
            """, nativeQuery = true)
    Optional<InvoiceDetailProjection> findInvoiceDetailById(@Param("invoiceId") Long invoiceId);

    @Query(value = """
            SELECT inv.invoice_id AS invoiceId,
                   inv.invoice_number AS invoiceNumber,
                   pay.payment_id AS paymentId,
                   e.enrollment_id AS enrollmentId,
                   e.student_id AS studentId,
                   u.name AS studentName,
                   u.email AS studentEmail,
                   COALESCE(s.major, '') AS studentMajor,
                   COALESCE(s.level, '') AS studentLevel,
                   c.course_id AS courseId,
                   c.title AS courseTitle,
                   c.price AS originalPrice,
                   GREATEST(c.price - inv.total_amount, 0) AS promoDiscount,
                   p.coupon_code AS couponCode,
                   p.type AS promotionType,
                   pay.payment_method AS paymentMethod,
                   pay.payment_status AS paymentStatus,
                   inv.total_amount AS totalAmount,
                   inv.issue_date AS issueDate,
                   pay.transaction_date AS transactionDate
            FROM invoices inv
            JOIN payments pay ON pay.payment_id = inv.payment_id
            JOIN enrollments e ON e.enrollment_id = pay.enrollment_id
            JOIN users u ON u.user_id = e.student_id
            LEFT JOIN students s ON s.user_id = e.student_id
            JOIN courses c ON c.course_id = e.course_id
            LEFT JOIN promotions p ON p.promotion_id = pay.promotion_id
            WHERE inv.invoice_id IN (:invoiceIds)
            ORDER BY inv.invoice_id ASC
            """, nativeQuery = true)
    List<InvoiceDetailProjection> findInvoiceDetailsByIds(@Param("invoiceIds") List<Long> invoiceIds);

    @Query(value = "SELECT COALESCE(MAX(invoice_id), 0) FROM invoices", nativeQuery = true)
    Long findMaxInvoiceId();

    boolean existsByInvoiceNumber(String invoiceNumber);
}
