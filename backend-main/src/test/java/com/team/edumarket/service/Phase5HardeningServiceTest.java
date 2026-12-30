package com.team.edumarket.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.*;
import com.team.edumarket.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class Phase5HardeningServiceTest {

    @Mock private AnalyticsRepository analyticsRepository;
    @Mock private ChatSessionRepository chatSessionRepository;
    @Mock private ChatMessageRepository chatMessageRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private NotificationBroadcastRepository broadcastRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private AudienceService audienceService;
    @Mock private EmailService emailService;
    @Mock private LeadRepository leadRepository;
    @Mock private LandingPageRepository landingPageRepository;
    @Mock private CompetitorPriceRepository competitorPriceRepository;
    @Mock private SocialPostRepository socialPostRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private RewardPointTransactionRepository rewardPointTransactionRepository;
    @Mock private AffiliateCommissionRepository affiliateCommissionRepository;
    @Mock private RefundRepository refundRepository;
    @Mock private AdminAuditLogRepository adminAuditLogRepository;

    @Test
    void reportServiceNeutralizesCsvFormulaInjectionAndUsesLocaleUsAndBdt() {
        ReportService reportService = new ReportService(analyticsRepository, new PdfCampaignReportGenerator());
        CampaignPerformanceDto campaign = new CampaignPerformanceDto() {
            @Override public Long getCampaignId() { return 7L; }
            @Override public String getCampaignName() { return "=CMD|' /C calc'!A0"; }
            @Override public Double getBudget() { return 5000.50; }
            @Override public Long getImpressions() { return 1000L; }
            @Override public Long getClicks() { return 120L; }
            @Override public Long getConversions() { return 15L; }
            @Override public Double getTotalSpend() { return 1250.25; }
            @Override public Double getTotalRevenue() { return 6000.00; }
            @Override public Double getCtrPercent() { return 12.0; }
            @Override public Double getRoiPercent() { return 379.90; }
        };
        CampaignAuditLogDto log1 = new CampaignAuditLogDto() {
            @Override public Long getAuditId() { return 1L; }
            @Override public String getAction() { return "+SUM(1,2)"; }
            @Override public String getDescription() { return "@HYPERLINK(\"http://evil\")"; }
            @Override public String getActionDate() { return "-2026-12-25"; }
        };

        when(analyticsRepository.findCampaignPerformanceById(7L)).thenReturn(Optional.of(campaign));
        when(analyticsRepository.findAuditLogsByCampaignId(7L)).thenReturn(List.of(log1));

        String csv = reportService.generateCampaignAuditCsv(7L);
        assertTrue(csv.contains("Budget (BDT)"));
        assertTrue(csv.contains("\"'=CMD|' /C calc'!A0\""));
        assertTrue(csv.contains("\"'+SUM(1,2)\""));
        assertTrue(csv.contains("\"'@HYPERLINK(\"\"http://evil\"\")\""));
        assertTrue(csv.contains("\"'-2026-12-25\""));
        assertTrue(csv.contains("5000.50"));
    }

    @Test
    void chatbotReturnsCreatedSessionIdIncludesCatalogHistoryAndHidesRawExceptions() {
        Course approved = new Course();
        approved.setCourseId(1L);
        approved.setTitle("Python Bootcamp");
        approved.setLevel("Beginner");
        approved.setPrice(new BigDecimal("3500.00"));
        approved.setApprovalStatus(Course.APPROVAL_APPROVED);
        approved.setIsActive(true);

        when(chatSessionRepository.save(any(ChatSession.class))).thenAnswer(inv -> {
            ChatSession s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "sessionId", 88L);
            return s;
        });
        when(chatMessageRepository.findBySessionIdOrderBySentAtAsc(88L))
                .thenReturn(List.of(new ChatMessage(88L, "USER", "Previous turn")));
        when(courseRepository.findAll()).thenReturn(List.of(approved));

        // 1. Failing ChatClient must NOT leak raw stack/exception message to caller
        ChatClient failingClient = mock(ChatClient.class);
        when(failingClient.prompt()).thenThrow(new RuntimeException("INTERNAL_SECRET_KEY_LEAK"));

        ChatbotService service = new ChatbotService(
                failingClient, chatSessionRepository, chatMessageRepository, courseRepository, "live-key"
        );

        // Verify prompt includes catalog + conversation history
        String prompt = service.buildContextualPrompt(
                List.of(new ChatMessage(88L, "USER", "Hi")), "Tell me about Python");
        assertTrue(prompt.contains("Python Bootcamp"));
        assertTrue(prompt.contains("3500.00 BDT"));
        assertTrue(prompt.contains("USER: Hi"));

        ChatResponse resp = service.processMessage(4L, null, "Recommend a course");
        assertEquals(88L, resp.getSessionId(), "Must return the newly created sessionId");
        assertFalse(resp.getResponse().contains("INTERNAL_SECRET_KEY_LEAK"), "Raw exception must never leak");
        assertTrue(resp.getResponse().toLowerCase(Locale.ROOT).contains("temporarily unable"));
    }

    @Test
    void broadcastSendNowUsesAtomicConditionalUpdateToPreventRaceCondition() {
        NotificationClock clock = new NotificationClock("Asia/Dhaka");
        BroadcastService service = new BroadcastService(
                broadcastRepository, notificationRepository, audienceService, emailService, clock, null
        );
        NotificationBroadcast scheduled = new NotificationBroadcast();
        ReflectionTestUtils.setField(scheduled, "broadcastId", 5L);
        scheduled.setStatus(NotificationBroadcast.SCHEDULED);

        when(broadcastRepository.findById(5L)).thenReturn(Optional.of(scheduled));
        // Simulate another worker already claiming/cancelling it -> atomic UPDATE affects 0 rows
        when(broadcastRepository.scheduleNowIfScheduled(eq(5L), any())).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> service.sendNow(5L));
    }

    @Test
    void leadScoringAndKanbanShareUnifiedFormulaAndSupportUnregisteredProspects() {
        LeadScoringService scoringService = new LeadScoringService(leadRepository, landingPageRepository);
        LeadKanbanService kanbanService = new LeadKanbanService(leadRepository, landingPageRepository, scoringService);

        Lead prospect = new Lead();
        ReflectionTestUtils.setField(prospect, "leadId", 12L);
        prospect.setName("Nadia Prospect");
        prospect.setEmail("nadia.unregistered@example.com");
        prospect.setPhone("01711111111");
        prospect.setStage(Lead.STAGE_LEAD);
        prospect.setScore(5);

        when(leadRepository.findById(12L)).thenReturn(Optional.of(prospect));
        when(leadRepository.findUserIdByEmail("nadia.unregistered@example.com")).thenReturn(Optional.empty());
        when(leadRepository.findFallbackCourseId()).thenReturn(Optional.of(1L));
        when(leadRepository.findEngagementSignalsByEmail("nadia.unregistered@example.com")).thenReturn(List.of());
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));

        // Recording engagement signal for unregistered prospect MUST succeed (no 400 error!)
        LeadScoreDTO afterSignal = scoringService.recordEngagementSignal(12L, new RecordSignalRequest(null, "WEBINAR"));
        assertTrue(afterSignal.score() > 5, "Prospect lead score should increase after WEBINAR signal");
        verify(leadRepository).insertFunnelEvent(eq(null), eq(1L), eq("WEBINAR"), any());

        // Moving stage via LeadKanbanService uses LeadScoringService unified formula (not conflicting 50/90 overrides)
        Lead moved = kanbanService.moveStage(12L, Lead.STAGE_ATTENDED_DEMO);
        int unifiedScore = scoringService.calculateScoreForLead(moved);
        assertEquals(unifiedScore, moved.getScore());
    }

    @Test
    void landingPageValidatorBlocksProtocolRelativeAndJavascriptUrls() {
        LandingPageRequest protocolRelative = new LandingPageRequest(
                "Promo", "promo-page", 1L, 2L,
                List.of(Map.of("type", "hero", "props", Map.of("buttonLink", "//evil.example/phish")))
        );
        ResponseStatusException ex1 = assertThrows(ResponseStatusException.class,
                () -> LandingPageValidator.validate(protocolRelative));
        assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatusCode());

        LandingPageRequest jsUrl = new LandingPageRequest(
                "Promo", "promo-page", 1L, 2L,
                List.of(Map.of("type", "cta", "props", Map.of("buttonLink", "javascript:alert(1)")))
        );
        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class,
                () -> LandingPageValidator.validate(jsUrl));
        assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatusCode());

        LandingPageRequest valid = new LandingPageRequest(
                "Promo", "promo-page", 1L, 2L,
                List.of(Map.of("type", "hero", "props", Map.of("buttonLink", "/checkout?courseId=1")))
        );
        assertDoesNotThrow(() -> LandingPageValidator.validate(valid));
    }

    @Test
    void competitorBenchmarkEnforcesInstructorOwnershipAndAvoidsNPlusOne() {
        CompetitorBenchmarkService service = new CompetitorBenchmarkService(competitorPriceRepository, courseRepository);
        Course owned = new Course();
        owned.setCourseId(1L);
        owned.setInstructorId(2L);
        owned.setTitle("Course A");
        owned.setPrice(new BigDecimal("4000.00"));

        Course foreign = new Course();
        foreign.setCourseId(2L);
        foreign.setInstructorId(9L);
        foreign.setTitle("Course B");
        foreign.setPrice(new BigDecimal("5000.00"));

        when(courseRepository.findAll()).thenReturn(List.of(owned, foreign));
        when(competitorPriceRepository.findAll()).thenReturn(List.of());

        // Batched load: 1 findAll call instead of N per-course queries
        List<CompetitorBenchmarkReport> all = service.getAllBenchmarks();
        assertEquals(2, all.size());
        verify(competitorPriceRepository, times(1)).findAll();
        verify(competitorPriceRepository, never()).findByCourseIdOrderByCompetitorPriceAsc(any());

        // Instructor 2 only sees their own course
        List<CompetitorBenchmarkReport> mine = service.getBenchmarksForInstructor(2L);
        assertEquals(1, mine.size());
        assertEquals(1L, mine.get(0).getCourseId());

        // Instructor 2 blocked from adding competitor price on Instructor 9's course
        when(courseRepository.findById(2L)).thenReturn(Optional.of(foreign));
        AddCompetitorPriceRequest req = new AddCompetitorPriceRequest();
        req.setCourseId(2L);
        req.setCompetitorName("Udemy");
        req.setCompetitorPrice(new BigDecimal("4500.00"));
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.addCompetitorPrice(req, 2L));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
    }

    @Test
    void socialPostServiceRejectsPastScheduledTimes() {
        SocialPostService service = new SocialPostService(socialPostRepository, "Asia/Dhaka");
        CreateSocialPostRequest req = new CreateSocialPostRequest();
        req.setPlatforms(List.of("LINKEDIN"));
        req.setBaseContent("New course launch!");
        req.setPublishNow(false);
        req.setScheduledTime(LocalDateTime.now().minusDays(2).toString());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.createMultiChannelPost(req));
        assertTrue(ex.getMessage().toLowerCase(Locale.ROOT).contains("past"));
    }

    @Test
    void adminRefundServiceMarksRefundedCancelsEnrollmentRestoresPointsAndReversesCommissions() {
        AdminRefundService refundService = new AdminRefundService(
                paymentRepository, enrollmentRepository, invoiceRepository,
                studentRepository, rewardPointTransactionRepository,
                affiliateCommissionRepository, refundRepository, adminAuditLogRepository
        );

        Payment payment = new Payment();
        ReflectionTestUtils.setField(payment, "paymentId", 50L);
        payment.setEnrollmentId(60L);
        payment.setAmount(new BigDecimal("4000.00"));
        payment.setPaymentStatus(Payment.STATUS_PAID);

        Enrollment enrollment = new Enrollment();
        ReflectionTestUtils.setField(enrollment, "enrollmentId", 60L);
        enrollment.setStudentId(4L);
        enrollment.setCourseId(1L);
        enrollment.setStatus(Enrollment.STATUS_ACTIVE);

        Invoice invoice = new Invoice();
        invoice.setPaymentId(50L);
        invoice.setPointsRedeemed(25);

        Student student = new Student();
        ReflectionTestUtils.setField(student, "userId", 4L);
        ReflectionTestUtils.setField(student, "rewardPoints", 75);

        AffiliateCommission comm = new AffiliateCommission();
        comm.setCommissionId(70L);
        comm.setPaymentId(50L);
        comm.setStatus(AffiliateCommission.STATUS_EARNED);

        when(paymentRepository.findById(50L)).thenReturn(Optional.of(payment));
        when(enrollmentRepository.findById(60L)).thenReturn(Optional.of(enrollment));
        when(invoiceRepository.findByPaymentId(50L)).thenReturn(Optional.of(invoice));
        when(studentRepository.findById(4L)).thenReturn(Optional.of(student));
        when(affiliateCommissionRepository.findByPaymentId(50L)).thenReturn(List.of(comm));
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> {
            Refund r = inv.getArgument(0);
            r.setRefundId(99L);
            return r;
        });

        RefundResponseDto dto = refundService.processRefund(50L, 1L, "Student requested withdrawal");

        assertEquals(Payment.STATUS_REFUNDED, payment.getPaymentStatus());
        assertEquals(Enrollment.STATUS_CANCELLED, enrollment.getStatus());
        assertEquals(25, dto.restoredRewardPoints());
        assertEquals(1, dto.reversedCommissionsCount());
        assertEquals(AffiliateCommission.STATUS_REVERSED, comm.getStatus());
        verify(studentRepository).addPoints(4L, 25);
        verify(rewardPointTransactionRepository).save(argThat(tx ->
                tx.getDeltaPoints() == 25 && RewardPointTransaction.TYPE_REFUND_RESTORE.equals(tx.getTxType())));
        verify(adminAuditLogRepository).save(argThat(a -> "PAYMENT_REFUNDED".equals(a.getAction())));
    }

    @Test
    void automaticLeadScoringCreatesLeadRecordsInquiryAndPromotesToEnrolledOnPurchase() {
        LeadScoringService scoringService = new LeadScoringService(leadRepository, landingPageRepository);
        List<Lead> savedLeads = new ArrayList<>();
        List<Object[]> signals = new ArrayList<>();

        when(leadRepository.findStudentBasicById(7L))
                .thenReturn(List.<Object[]>of(new Object[]{"Sara Student", "sara@edumarket.test", "01712345678"}));
        when(leadRepository.findApprovedCourseIdByInstructorId(2L)).thenReturn(Optional.of(10L));
        when(leadRepository.findFirstByEmailIgnoreCase("sara@edumarket.test")).thenAnswer(inv ->
                savedLeads.isEmpty() ? Optional.empty() : Optional.of(savedLeads.get(savedLeads.size() - 1)));
        when(leadRepository.findEngagementSignalsByEmail("sara@edumarket.test")).thenAnswer(inv -> List.copyOf(signals));
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> {
            Lead l = inv.getArgument(0);
            savedLeads.add(l);
            return l;
        });

        // 1. Direct messaging an instructor automatically logs INQUIRY and creates + scores lead
        signals.add(new Object[]{"INQUIRY", 10L, java.sql.Timestamp.valueOf(LocalDateTime.now())});
        scoringService.recordStudentInquiry(7L, 2L);
        verify(leadRepository).insertFunnelEvent(eq(7L), eq(10L), eq("INQUIRY"), any());
        assertFalse(savedLeads.isEmpty());
        Lead lead = savedLeads.get(savedLeads.size() - 1);
        int scoreAfterInquiry = lead.getScore();
        assertEquals("sara@edumarket.test", lead.getEmail());
        assertEquals(Lead.STAGE_LEAD, lead.getStage());
        assertTrue(scoreAfterInquiry >= 30, "INQUIRY + phone bonus should yield automatic score >= 30");

        // 2. Completing a purchase automatically promotes lead stage to ENROLLED and recalculates score
        signals.add(new Object[]{"PURCHASE", 10L, java.sql.Timestamp.valueOf(LocalDateTime.now())});
        scoringService.syncLeadAfterFunnelActivity(7L, "sara@edumarket.test", "Sara Student", "PURCHASE");
        int scoreAfterPurchase = lead.getScore();
        assertEquals(Lead.STAGE_ENROLLED, lead.getStage());
        assertTrue(scoreAfterPurchase > scoreAfterInquiry,
                "ENROLLED + PURCHASE should increase score (" + scoreAfterPurchase + " vs " + scoreAfterInquiry + ")");
    }
}
