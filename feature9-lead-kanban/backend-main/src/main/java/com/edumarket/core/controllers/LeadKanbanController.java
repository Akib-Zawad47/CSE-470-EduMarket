package com.edumarket.core.controllers;

import com.edumarket.core.dto.CreateLeadRequest;
import com.edumarket.core.dto.KanbanBoardResponse;
import com.edumarket.core.models.Lead;
import com.edumarket.core.services.LeadKanbanService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/leads")
@CrossOrigin(origins = "http://localhost:5173")
public class LeadKanbanController {

    private final LeadKanbanService leadKanbanService;

    public LeadKanbanController(LeadKanbanService leadKanbanService) {
        this.leadKanbanService = leadKanbanService;
    }

    @GetMapping("/kanban")
    public KanbanBoardResponse getBoard() {
        return leadKanbanService.getKanbanBoard();
    }

    @PostMapping
    public Lead createLead(@RequestBody CreateLeadRequest request) {
        return leadKanbanService.createLead(request);
    }

    @PatchMapping("/{leadId}/stage")
    public Lead moveStage(@PathVariable Long leadId, @RequestParam String stage) {
        return leadKanbanService.moveStage(leadId, stage);
    }

    @DeleteMapping("/{leadId}")
    public ResponseEntity<Void> deleteLead(@PathVariable Long leadId) {
        leadKanbanService.deleteLead(leadId);
        return ResponseEntity.noContent().build();
    }
}
