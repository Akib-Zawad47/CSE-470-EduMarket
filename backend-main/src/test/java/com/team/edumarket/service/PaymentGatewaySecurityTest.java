package com.team.edumarket.service;

import static org.junit.jupiter.api.Assertions.*;

import com.team.edumarket.dto.GatewayStatusDto;
import com.team.edumarket.dto.PaymentDetailsDto;
import com.team.edumarket.dto.PaymentIntentResponse;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class PaymentGatewaySecurityTest {

    private PaymentGatewayService gatewayService;

    @BeforeEach
    void setUp() {
        gatewayService = new PaymentGatewayService(new ObjectMapper());
    }

    @Test
    void sslCommerzIsDisabledAndNeverMarksPaymentPaidOnSessionCreation() {
        GatewayStatusDto status = gatewayService.checkGatewayStatus("SSLCOMMERZ");
        assertFalse(status.connected());
        assertEquals("DISABLED_PENDING_IPN", status.mode());

        PaymentIntentResponse intent = gatewayService.createPaymentIntent(
                new BigDecimal("4000.00"), "bKash", "Tanvir", "tanvir@edumarket.test", "SSLCOMMERZ"
        );
        assertFalse(intent.success());
        assertEquals("DISABLED", intent.status());

        PaymentDetailsDto details = new PaymentDetailsDto();
        details.setPayerName("Tanvir Hasan");
        details.setPaymentToken("tok_sandbox_bkash_approve");
        details.setGatewayProvider("SSLCOMMERZ");

        PaymentGatewayService.GatewayResult result = gatewayService.authorize(
                "bKash", details, new BigDecimal("4000.00"), "Tanvir Hasan", "tanvir@edumarket.test"
        );
        assertFalse(result.approved(), "SSLCommerz must never approve/mark PAID without verified IPN");
    }

    @Test
    void rejectsRawCardNumberInPaymentToken() {
        PaymentIntentResponse intent = gatewayService.createPaymentIntent(
                new BigDecimal("4500.00"), "Card", "Tanvir", "tanvir@edumarket.test", "SANDBOX"
        );
        assertTrue(intent.success());

        PaymentDetailsDto details = new PaymentDetailsDto();
        details.setPayerName("Tanvir Hasan");
        details.setPaymentToken("4242424242424242");
        details.setIntentId(intent.intentId());

        PaymentGatewayService.GatewayResult result = gatewayService.authorize(
                "Card", details, new BigDecimal("4500.00"), "Tanvir Hasan", "tanvir@edumarket.test"
        );
        assertFalse(result.inputValid());
        assertFalse(result.approved());
    }

    @Test
    void tokenizedSandboxIntentVerifiesAmountAndBlocksReplay() {
        PaymentIntentResponse intent = gatewayService.createPaymentIntent(
                new BigDecimal("4500.00"), "Card", "Tanvir", "tanvir@edumarket.test", "SANDBOX"
        );
        assertTrue(intent.success());
        assertNotNull(intent.intentId());

        PaymentDetailsDto mismatchDetails = new PaymentDetailsDto();
        mismatchDetails.setPayerName("Tanvir Hasan");
        mismatchDetails.setPaymentToken("tok_sandbox_card_approve");
        mismatchDetails.setIntentId(intent.intentId());

        // Mismatched amount must fail verification
        PaymentGatewayService.GatewayResult mismatch = gatewayService.authorize(
                "Card", mismatchDetails, new BigDecimal("100.00"), "Tanvir Hasan", "tanvir@edumarket.test"
        );
        assertFalse(mismatch.inputValid());
        assertFalse(mismatch.approved());

        // Exact amount succeeds
        PaymentGatewayService.GatewayResult approved = gatewayService.authorize(
                "Card", mismatchDetails, new BigDecimal("4500.00"), "Tanvir Hasan", "tanvir@edumarket.test"
        );
        assertTrue(approved.inputValid());
        assertTrue(approved.approved());
        assertNotNull(approved.transactionRef());

        // Replaying the same intentId must fail
        PaymentGatewayService.GatewayResult replay = gatewayService.authorize(
                "Card", mismatchDetails, new BigDecimal("4500.00"), "Tanvir Hasan", "tanvir@edumarket.test"
        );
        assertFalse(replay.inputValid());
        assertFalse(replay.approved());
    }
}
