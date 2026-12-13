package com.edumarket.core.repositories;

import com.edumarket.core.dto.PaymentHistoryDto;
import com.edumarket.core.models.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Query(value = """
            SELECT pay.payment_id AS paymentId,
                   pay.enrollment_id AS enrollmentId,
                   e.student_id AS studentId,
                   u.name AS studentName,
                   e.course_id AS courseId,
                   c.title AS courseTitle,
                   pay.amount AS amount,
                   pay.payment_method AS paymentMethod,
                   pay.payment_status AS paymentStatus,
                   pay.transaction_date AS transactionDate,
                   inv.invoice_id AS invoiceId,
                   inv.invoice_number AS invoiceNumber
            FROM payments pay
            JOIN enrollments e ON e.enrollment_id = pay.enrollment_id
            JOIN users u ON u.user_id = e.student_id
            JOIN courses c ON c.course_id = e.course_id
            LEFT JOIN invoices inv ON inv.payment_id = pay.payment_id
            WHERE (:studentId IS NULL OR e.student_id = :studentId)
            ORDER BY pay.transaction_date DESC, pay.payment_id DESC
            """, nativeQuery = true)
    List<PaymentHistoryDto> findPaymentHistory(@Param("studentId") Long studentId);
}
