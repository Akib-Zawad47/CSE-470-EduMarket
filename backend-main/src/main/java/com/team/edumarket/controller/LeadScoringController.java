package com.team.edumarket.controller;

import com.team.edumarket.dto.*;
import com.team.edumarket.service.LeadScoringService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/leads")
@CrossOrigin(origins = "*")
public class LeadScoringController {

    private final LeadScoringService leadScoringService;

    public LeadScoringController(LeadScoringService leadScoringService) {
        this.leadScoringService = leadScoringService;
    }

    @GetMapping("/prioritized")
    public List<LeadScoreDTO> getPrioritizedLeads(
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String tier
    ) {
        return leadScoringService.getPrioritizedLeads(stage, tier);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeadScoreDTO createLead(@RequestBody CreateLeadRequest request) {
        return leadScoringService.createLead(request);
    }

    @PostMapping("/recalculate")
    public List<LeadScoreDTO> recalculateAll(@RequestParam(required = false) String stage) {
        return leadScoringService.recalculateAllScores(stage);
    }

    @PostMapping("/{leadId}/recalculate")
    public LeadScoreDTO recalculateOne(@PathVariable Long leadId) {
        return leadScoringService.recalculateSingleLead(leadId);
    }

    @PatchMapping("/{leadId}/stage")
    public LeadScoreDTO updateStage(
            @PathVariable Long leadId,
            @RequestBody Map<String, String> payload
    ) {
        return leadScoringService.updateLeadStage(leadId, payload.get("stage"));
    }

    @PostMapping("/{leadId}/signals")
    @ResponseStatus(HttpStatus.CREATED)
    public LeadScoreDTO recordSignal(
            @PathVariable Long leadId,
            @RequestBody RecordSignalRequest request
    ) {
        return leadScoringService.recordEngagementSignal(leadId, request);
    }

    @GetMapping("/scoring-config")
    public LeadScoringConfigDTO getScoringConfig() {
        return leadScoringService.getScoringConfig();
    }

    @PutMapping("/scoring-config")
    public List<LeadScoreDTO> updateScoringConfig(@RequestBody LeadScoringConfigDTO config) {
        return leadScoringService.updateScoringConfig(config);
    }
}
