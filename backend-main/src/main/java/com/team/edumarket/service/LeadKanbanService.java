package com.team.edumarket.service;

import com.team.edumarket.dto.CreateLeadRequest;
import com.team.edumarket.dto.KanbanBoardResponse;
import com.team.edumarket.model.LandingPage;
import com.team.edumarket.model.Lead;
import com.team.edumarket.repository.LandingPageRepository;
import com.team.edumarket.repository.LeadRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeadKanbanService {

    private static final List<String> ORDERED_STAGES = List.of(
            Lead.STAGE_LEAD,
            Lead.STAGE_ATTENDED_DEMO,
            Lead.STAGE_ENROLLED,
            Lead.STAGE_LOST
    );

    private static final Set<String> VALID_STAGES = Set.copyOf(ORDERED_STAGES);

    private final LeadRepository leadRepository;
    private final LandingPageRepository landingPageRepository;
    private final LeadScoringService leadScoringService;

    @Autowired
    public LeadKanbanService(LeadRepository leadRepository,
                             LandingPageRepository landingPageRepository,
                             LeadScoringService leadScoringService) {
        this.leadRepository = leadRepository;
        this.landingPageRepository = landingPageRepository;
        this.leadScoringService = leadScoringService;
    }

    public LeadKanbanService(LeadRepository leadRepository,
                             LandingPageRepository landingPageRepository) {
        this(leadRepository, landingPageRepository, null);
    }

    @Transactional(readOnly = true)
    public KanbanBoardResponse getKanbanBoard() {
        List<Lead> allLeads = leadRepository.findAllPrioritized();

        Map<String, List<Lead>> columns = new LinkedHashMap<>();
        Map<String, Long> stageCounts = new LinkedHashMap<>();
        for (String stage : ORDERED_STAGES) {
            columns.put(stage, new ArrayList<>());
            stageCounts.put(stage, 0L);
        }

        long scoreSum = 0;
        for (Lead lead : allLeads) {
            String stage = VALID_STAGES.contains(lead.getStage()) ? lead.getStage() : Lead.STAGE_LEAD;
            columns.get(stage).add(lead);
            stageCounts.put(stage, stageCounts.get(stage) + 1);
            scoreSum += (lead.getScore() != null ? lead.getScore() : 0);
        }

        long totalLeads = allLeads.size();
        long enrolledCount = stageCounts.getOrDefault(Lead.STAGE_ENROLLED, 0L);

        BigDecimal conversionRate = totalLeads == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(enrolledCount)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(totalLeads), 2, RoundingMode.HALF_UP);

        BigDecimal averageScore = totalLeads == 0
                ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(scoreSum)
                        .divide(BigDecimal.valueOf(totalLeads), 1, RoundingMode.HALF_UP);

        return new KanbanBoardResponse(totalLeads, stageCounts, conversionRate, averageScore, columns);
    }

    @Transactional
    public Lead createLead(CreateLeadRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("Lead name is required");
        }
        if (request.email() == null || !request.email().contains("@")) {
            throw new IllegalArgumentException("A valid email address is required");
        }

        Lead lead = new Lead();
        if (request.pageId() != null) {
            LandingPage page = landingPageRepository.findById(request.pageId())
                    .orElseThrow(() -> new IllegalArgumentException("Landing page not found: " + request.pageId()));
            lead.setLandingPage(page);
        }
        lead.setName(request.name().trim());
        lead.setEmail(request.email().trim());
        lead.setPhone(request.phone() != null ? request.phone().trim() : null);
        lead.setStage(Lead.STAGE_LEAD);
        if (leadScoringService != null) {
            lead.setScore(leadScoringService.calculateScoreForLead(lead));
        } else {
            lead.setScore(15);
        }
        return leadRepository.save(lead);
    }

    @Transactional
    public Lead moveStage(Long leadId, String targetStage) {
        if (targetStage == null || targetStage.isBlank()) {
            throw new IllegalArgumentException("Target stage is required");
        }

        String normalizedTarget = targetStage.trim().toUpperCase();
        if (!VALID_STAGES.contains(normalizedTarget)) {
            throw new IllegalArgumentException("Invalid stage: " + targetStage);
        }

        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new IllegalArgumentException("Lead not found"));

        String currentStage = lead.getStage();
        if (Lead.STAGE_ENROLLED.equals(currentStage) && !Lead.STAGE_ENROLLED.equals(normalizedTarget)) {
            throw new IllegalArgumentException("Enrolled leads cannot be moved back to " + normalizedTarget);
        }

        lead.setStage(normalizedTarget);

        if (leadScoringService != null) {
            // Recompute using the unified LeadScoringService formula so Kanban and Scoring stay synchronized
            lead.setScore(leadScoringService.calculateScoreForLead(lead));
        } else {
            int currentScore = lead.getScore() != null ? lead.getScore() : 0;
            if (Lead.STAGE_ATTENDED_DEMO.equals(normalizedTarget)) {
                lead.setScore(Math.max(currentScore, 50));
            } else if (Lead.STAGE_ENROLLED.equals(normalizedTarget)) {
                lead.setScore(Math.max(currentScore, 90));
            } else if (Lead.STAGE_LOST.equals(normalizedTarget)) {
                lead.setScore(Math.min(currentScore, 10));
            }
        }

        return leadRepository.save(lead);
    }

    @Transactional
    public void deleteLead(Long leadId) {
        if (!leadRepository.existsById(leadId)) {
            throw new IllegalArgumentException("Lead not found");
        }
        leadRepository.deleteById(leadId);
    }
}
