package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.LandingPage;
import com.team.edumarket.model.Lead;
import com.team.edumarket.repository.LandingPageRepository;
import com.team.edumarket.repository.LeadRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LeadScoringService {

    private static final Set<String> VALID_STAGES = Set.of("LEAD", "ATTENDED_DEMO", "ENROLLED", "LOST");
    private static final Set<String> VALID_EVENTS = Set.of(
            "PAGE_VIEW", "SEARCH", "INQUIRY", "WEBINAR",
            "ADD_TO_CART", "CHECKOUT_START", "PURCHASE", "ABANDON"
    );

    private final LeadRepository leadRepository;
    private final LandingPageRepository landingPageRepository;

    private final Map<String, Integer> eventWeights = new ConcurrentHashMap<>(Map.of(
            "PAGE_VIEW", 5,
            "SEARCH", 8,
            "INQUIRY", 20,
            "WEBINAR", 25,
            "ADD_TO_CART", 18,
            "CHECKOUT_START", 25,
            "PURCHASE", 40,
            "ABANDON", -10
    ));

    private final Map<String, Integer> stageBonuses = new ConcurrentHashMap<>(Map.of(
            "LEAD", 0,
            "ATTENDED_DEMO", 20,
            "ENROLLED", 35,
            "LOST", -25
    ));

    private volatile int landingPageBonus = 10;
    private volatile int targetCourseBonus = 5;
    private volatile int hotThreshold = 70;
    private volatile int warmThreshold = 35;

    public LeadScoringService(
            LeadRepository leadRepository,
            LandingPageRepository landingPageRepository
    ) {
        this.leadRepository = leadRepository;
        this.landingPageRepository = landingPageRepository;
    }

    public LeadScoringConfigDTO getScoringConfig() {
        return new LeadScoringConfigDTO(
                new TreeMap<>(eventWeights),
                new TreeMap<>(stageBonuses),
                landingPageBonus,
                targetCourseBonus,
                hotThreshold,
                warmThreshold
        );
    }

    @Transactional
    public List<LeadScoreDTO> updateScoringConfig(LeadScoringConfigDTO newConfig) {
        if (newConfig == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Scoring configuration payload is required.");
        }
        if (newConfig.eventWeights() != null) {
            newConfig.eventWeights().forEach((event, weight) -> {
                String key = event.toUpperCase(Locale.ROOT);
                if (VALID_EVENTS.contains(key) && weight != null) {
                    eventWeights.put(key, weight);
                }
            });
        }
        if (newConfig.stageBonuses() != null) {
            newConfig.stageBonuses().forEach((stage, bonus) -> {
                String key = stage.toUpperCase(Locale.ROOT);
                if (VALID_STAGES.contains(key) && bonus != null) {
                    stageBonuses.put(key, bonus);
                }
            });
        }
        if (newConfig.landingPageBonus() >= 0) {
            this.landingPageBonus = newConfig.landingPageBonus();
        }
        if (newConfig.targetCourseBonus() >= 0) {
            this.targetCourseBonus = newConfig.targetCourseBonus();
        }
        if (newConfig.hotThreshold() > newConfig.warmThreshold() && newConfig.warmThreshold() >= 0) {
            this.hotThreshold = newConfig.hotThreshold();
            this.warmThreshold = newConfig.warmThreshold();
        }
        return recalculateAllScores(null);
    }

    @Transactional(readOnly = true)
    public List<LeadScoreDTO> getPrioritizedLeads(String stage, String tier) {
        List<Lead> leads = (stage != null && !stage.isBlank())
                ? leadRepository.findByStagePrioritized(normalizeStage(stage))
                : leadRepository.findAllPrioritized();

        List<LeadScoreDTO> evaluated = new ArrayList<>();
        for (Lead lead : leads) {
            LeadEvaluation eval = evaluateLead(lead);
            evaluated.add(toDTO(lead, eval, 0));
        }

        evaluated.sort(Comparator
                .comparingInt(LeadScoreDTO::score).reversed()
                .thenComparing(LeadScoreDTO::createdAt, Comparator.nullsLast(Comparator.reverseOrder())));

        List<LeadScoreDTO> ranked = new ArrayList<>();
        int rank = 1;
        for (LeadScoreDTO item : evaluated) {
            if (tier != null && !tier.isBlank() && !item.priorityTier().equalsIgnoreCase(tier.trim())) {
                continue;
            }
            ranked.add(new LeadScoreDTO(
                    item.leadId(),
                    item.name(),
                    item.email(),
                    item.phone(),
                    item.stage(),
                    item.pageId(),
                    item.landingPageTitle(),
                    item.targetCourseId(),
                    item.score(),
                    item.priorityTier(),
                    rank++,
                    item.totalSignals(),
                    item.signalCounts(),
                    item.createdAt()
            ));
        }
        return ranked;
    }

    @Transactional
    public LeadScoreDTO recalculateSingleLead(Long leadId) {
        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lead not found: " + leadId));

        LeadEvaluation eval = evaluateLead(lead);
        lead.setScore(eval.score());
        leadRepository.save(lead);

        return getPrioritizedLeads(null, null).stream()
                .filter(dto -> dto.leadId().equals(leadId))
                .findFirst()
                .orElse(toDTO(lead, eval, 1));
    }

    @Transactional
    public List<LeadScoreDTO> recalculateAllScores(String stageFilter) {
        List<Lead> leads = leadRepository.findAllPrioritized();
        for (Lead lead : leads) {
            LeadEvaluation eval = evaluateLead(lead);
            lead.setScore(eval.score());
        }
        leadRepository.saveAll(leads);
        return getPrioritizedLeads(stageFilter, null);
    }

    @Transactional
    public LeadScoreDTO createLead(CreateLeadRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()
                || request.email() == null || request.email().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lead name and email are required.");
        }

        Lead lead = new Lead();
        lead.setName(request.name().trim());
        lead.setEmail(request.email().trim());
        lead.setPhone(request.phone() != null ? request.phone().trim() : null);
        lead.setStage(request.stage() != null && !request.stage().isBlank()
                ? normalizeStage(request.stage())
                : "LEAD");

        if (request.pageId() != null) {
            LandingPage page = landingPageRepository.findById(request.pageId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Landing page not found: " + request.pageId()
                    ));
            lead.setLandingPage(page);
        }

        LeadEvaluation eval = evaluateLead(lead);
        lead.setScore(eval.score());
        Lead saved = leadRepository.save(lead);
        return recalculateSingleLead(saved.getLeadId());
    }

    @Transactional
    public LeadScoreDTO updateLeadStage(Long leadId, String stage) {
        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lead not found: " + leadId));
        lead.setStage(normalizeStage(stage));
        LeadEvaluation eval = evaluateLead(lead);
        lead.setScore(eval.score());
        leadRepository.save(lead);
        return recalculateSingleLead(leadId);
    }

    @Transactional
    public LeadScoreDTO recordEngagementSignal(Long leadId, RecordSignalRequest request) {
        if (request == null || request.eventType() == null || request.eventType().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "eventType is required.");
        }
        String normalizedEvent = request.eventType().trim().toUpperCase(Locale.ROOT);
        if (!VALID_EVENTS.contains(normalizedEvent)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid eventType. Allowed values: " + VALID_EVENTS
            );
        }

        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lead not found: " + leadId));

        Long resolvedCourseId = request.courseId();
        if (resolvedCourseId == null && lead.getLandingPage() != null) {
            resolvedCourseId = lead.getLandingPage().getCourseId();
        }
        if (resolvedCourseId == null) {
            resolvedCourseId = leadRepository.findFallbackCourseId().orElse(null);
        }

        Optional<Long> matchedUserId = leadRepository.findUserIdByEmail(lead.getEmail());
        if (matchedUserId.isPresent()) {
            if (resolvedCourseId == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No courseId provided and no courses exist in the database."
                );
            }
            leadRepository.insertFunnelEvent(
                    matchedUserId.get(),
                    resolvedCourseId,
                    normalizedEvent,
                    Timestamp.valueOf(LocalDateTime.now())
            );
            return recalculateSingleLead(leadId);
        }

        // Unregistered prospect lead: record anonymous funnel event (if a course exists) and apply weighted delta
        if (resolvedCourseId != null) {
            leadRepository.insertFunnelEvent(
                    null,
                    resolvedCourseId,
                    normalizedEvent,
                    Timestamp.valueOf(LocalDateTime.now())
            );
        }
        int baseScore = lead.getScore() != null ? lead.getScore() : evaluateLead(lead).score();
        int delta = (int) Math.round(eventWeights.getOrDefault(normalizedEvent, 0) * 1.25);
        Long targetCourseId = lead.getLandingPage() != null ? lead.getLandingPage().getCourseId() : null;
        if (targetCourseId != null && targetCourseId.equals(resolvedCourseId) && delta > 0) {
            delta += targetCourseBonus;
        }
        int updatedScore = Math.max(0, baseScore + delta);
        lead.setScore(updatedScore);
        leadRepository.save(lead);

        LeadEvaluation eval = new LeadEvaluation(
                updatedScore,
                classifyTier(updatedScore),
                1L,
                Map.of(normalizedEvent, 1L)
        );
        return toDTO(lead, eval, 1);
    }

    /**
     * Unified scoring entry point shared with {@link LeadKanbanService} so Kanban stage moves
     * and Lead Scoring calculations never overwrite each other with conflicting formulas.
     */
    public int calculateScoreForLead(Lead lead) {
        if (lead == null) return 0;
        return evaluateLead(lead).score();
    }

    /**
     * Automatically ensures a lead record exists for a student (e.g. upon registration or site activity)
     * and calculates its initial score. Safe and idempotent.
     */
    @Transactional
    public Lead ensureLeadForStudent(String name, String email, String phone, Long pageId) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String normalizedEmail = email.trim();
        Optional<Lead> existingOpt = leadRepository.findFirstByEmailIgnoreCase(normalizedEmail);
        Lead lead;
        if (existingOpt.isPresent()) {
            lead = existingOpt.get();
            if (lead.getLandingPage() == null && pageId != null && landingPageRepository != null) {
                landingPageRepository.findById(pageId).ifPresent(lead::setLandingPage);
            }
            if ((lead.getPhone() == null || lead.getPhone().isBlank()) && phone != null && !phone.isBlank()) {
                lead.setPhone(phone.trim());
            }
        } else {
            lead = new Lead();
            lead.setName(name != null && !name.isBlank() ? name.trim() : normalizedEmail);
            lead.setEmail(normalizedEmail);
            lead.setPhone(phone != null && !phone.isBlank() ? phone.trim() : null);
            lead.setStage(Lead.STAGE_LEAD);
            if (pageId != null && landingPageRepository != null) {
                landingPageRepository.findById(pageId).ifPresent(lead::setLandingPage);
            }
        }
        lead.setScore(evaluateLead(lead).score());
        return leadRepository.save(lead);
    }

    /**
     * Automatically syncs a student's lead record and recalculates their score after a funnel event
     * has already been persisted (such as ADD_TO_CART, CHECKOUT_START, PURCHASE, ABANDON, SEARCH, PAGE_VIEW).
     * Automatically promotes the lead stage to ENROLLED upon a verified PURCHASE.
     */
    @Transactional
    public void syncLeadAfterFunnelActivity(Long userId, String emailHint, String nameHint, String eventType) {
        String email = emailHint != null && !emailHint.isBlank() ? emailHint.trim() : null;
        String name = nameHint != null && !nameHint.isBlank() ? nameHint.trim() : null;
        String phone = null;

        if (userId != null && (email == null || phone == null)) {
            List<Object[]> rows = leadRepository.findStudentBasicById(userId);
            if (rows != null && !rows.isEmpty()) {
                Object[] row = rows.get(0);
                if (name == null && row[0] != null) name = String.valueOf(row[0]);
                if (email == null && row[1] != null) email = String.valueOf(row[1]);
                if (phone == null && row.length > 2 && row[2] != null) phone = String.valueOf(row[2]);
            } else if (email == null) {
                return; // Only track STUDENT accounts as leads
            }
        }
        if (email == null || email.isBlank()) {
            return;
        }

        Lead lead = ensureLeadForStudent(name, email, phone, null);
        if (lead == null) {
            return;
        }
        if ("PURCHASE".equalsIgnoreCase(eventType) && !Lead.STAGE_ENROLLED.equals(lead.getStage())) {
            lead.setStage(Lead.STAGE_ENROLLED);
        }
        lead.setScore(evaluateLead(lead).score());
        leadRepository.save(lead);
    }

    /**
     * Automatically records a student funnel event (e.g. PAGE_VIEW on wishlist/catalog or INQUIRY on messaging)
     * into funnel_events and updates the student's lead score.
     */
    @Transactional
    public void recordAutomaticStudentEvent(Long studentUserId, Long courseId, String eventType) {
        if (studentUserId == null || eventType == null || eventType.isBlank()) {
            return;
        }
        String normalizedEvent = eventType.trim().toUpperCase(Locale.ROOT);
        if (!VALID_EVENTS.contains(normalizedEvent)) {
            return;
        }
        List<Object[]> studentRows = leadRepository.findStudentBasicById(studentUserId);
        if (studentRows == null || studentRows.isEmpty()) {
            return;
        }
        Long targetCourseId = courseId != null
                ? courseId
                : leadRepository.findFallbackCourseId().orElse(null);
        if (targetCourseId == null) {
            return;
        }
        leadRepository.insertFunnelEvent(
                studentUserId,
                targetCourseId,
                normalizedEvent,
                Timestamp.valueOf(LocalDateTime.now())
        );
        Object[] row = studentRows.get(0);
        String name = row[0] != null ? String.valueOf(row[0]) : null;
        String email = row[1] != null ? String.valueOf(row[1]) : null;
        syncLeadAfterFunnelActivity(studentUserId, email, name, normalizedEvent);
    }

    /**
     * Automatically logs an INQUIRY engagement signal when a student initiates a direct message with an instructor.
     */
    @Transactional
    public void recordStudentInquiry(Long studentUserId, Long instructorUserId) {
        if (studentUserId == null) {
            return;
        }
        Long courseId = instructorUserId != null
                ? leadRepository.findApprovedCourseIdByInstructorId(instructorUserId).orElse(null)
                : null;
        recordAutomaticStudentEvent(studentUserId, courseId, "INQUIRY");
    }

    private LeadEvaluation evaluateLead(Lead lead) {
        double rawScore = 0.0;

        if (lead.getLandingPage() != null) {
            rawScore += landingPageBonus;
        }
        if (lead.getPhone() != null && !lead.getPhone().isBlank()) {
            rawScore += 5;
        }

        rawScore += stageBonuses.getOrDefault(lead.getStage(), 0);

        Long targetCourseId = lead.getLandingPage() != null ? lead.getLandingPage().getCourseId() : null;
        List<Object[]> rows = leadRepository.findEngagementSignalsByEmail(lead.getEmail());

        Map<String, Long> signalCounts = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();

        for (Object[] row : rows) {
            String eventType = String.valueOf(row[0]).toUpperCase(Locale.ROOT);
            Long eventCourseId = row[1] instanceof Number n ? n.longValue() : null;
            LocalDateTime eventTime = toLocalDateTime(row[2]);

            signalCounts.merge(eventType, 1L, Long::sum);

            int baseWeight = eventWeights.getOrDefault(eventType, 0);
            double recencyMultiplier = computeRecencyMultiplier(eventTime, now);
            double eventPoints = baseWeight * recencyMultiplier;

            if (targetCourseId != null && targetCourseId.equals(eventCourseId) && baseWeight > 0) {
                eventPoints += targetCourseBonus;
            }
            rawScore += eventPoints;
        }

        int evaluatedScore = Math.max(0, (int) Math.round(rawScore));
        // Preserve prospect-recorded signal increments when the lead has no registered user account yet
        int finalScore = (rows.isEmpty() && lead.getScore() != null && lead.getScore() > evaluatedScore
                && !"LOST".equals(lead.getStage()))
                ? lead.getScore()
                : evaluatedScore;
        String tier = classifyTier(finalScore);
        return new LeadEvaluation(finalScore, tier, rows.size(), signalCounts);
    }

    private double computeRecencyMultiplier(LocalDateTime eventTime, LocalDateTime now) {
        if (eventTime == null) {
            return 1.0;
        }
        long daysAgo = Math.max(0, Duration.between(eventTime, now).toDays());
        if (daysAgo <= 7) {
            return 1.25;
        }
        if (daysAgo <= 30) {
            return 1.0;
        }
        return 0.75;
    }

    private String classifyTier(int score) {
        if (score >= hotThreshold) {
            return "HOT";
        }
        if (score >= warmThreshold) {
            return "WARM";
        }
        return "COLD";
    }

    private String normalizeStage(String stage) {
        String normalized = stage.trim().toUpperCase(Locale.ROOT);
        if (!VALID_STAGES.contains(normalized)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid lead stage. Allowed values: " + VALID_STAGES
            );
        }
        return normalized;
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt;
        }
        return null;
    }

    private LeadScoreDTO toDTO(Lead lead, LeadEvaluation eval, int rank) {
        LandingPage page = lead.getLandingPage();
        return new LeadScoreDTO(
                lead.getLeadId(),
                lead.getName(),
                lead.getEmail(),
                lead.getPhone(),
                lead.getStage(),
                page != null ? page.getPageId() : null,
                page != null ? page.getTitle() : null,
                page != null ? page.getCourseId() : null,
                eval.score(),
                eval.priorityTier(),
                rank,
                eval.totalSignals(),
                eval.signalCounts(),
                lead.getCreatedAt()
        );
    }

    private record LeadEvaluation(
            int score,
            String priorityTier,
            long totalSignals,
            Map<String, Long> signalCounts
    ) {}
}
