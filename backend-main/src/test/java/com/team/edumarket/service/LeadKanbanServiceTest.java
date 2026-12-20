package com.team.edumarket.service;

import com.team.edumarket.dto.CreateLeadRequest;
import com.team.edumarket.dto.KanbanBoardResponse;
import com.team.edumarket.model.Lead;
import com.team.edumarket.repository.LandingPageRepository;
import com.team.edumarket.repository.LeadRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeadKanbanServiceTest {

    @Mock
    private LeadRepository leadRepository;

    @Mock
    private LandingPageRepository landingPageRepository;

    @InjectMocks
    private LeadKanbanService leadKanbanService;

    @Test
    void getKanbanBoardCalculatesConversionRateAndGroupsColumns() {
        Lead l1 = new Lead();
        l1.setName("Jahid");
        l1.setEmail("jahid@test.com");
        l1.setStage(Lead.STAGE_LEAD);
        l1.setScore(20);

        Lead l2 = new Lead();
        l2.setName("Shuvo");
        l2.setEmail("shuvo@test.com");
        l2.setStage(Lead.STAGE_ENROLLED);
        l2.setScore(90);

        when(leadRepository.findAllPrioritized()).thenReturn(List.of(l1, l2));

        KanbanBoardResponse board = leadKanbanService.getKanbanBoard();

        assertEquals(2, board.getTotalLeads());
        assertEquals(1L, board.getStageCounts().get(Lead.STAGE_ENROLLED));
        assertEquals(new BigDecimal("50.00"), board.getConversionRatePercent());
        assertEquals(new BigDecimal("55.0"), board.getAverageScore());
    }

    @Test
    void moveStageUpdatesScoreAndBlocksRegressionFromEnrolled() {
        Lead lead = new Lead();
        lead.setName("Rina");
        lead.setEmail("rina@test.com");
        lead.setStage(Lead.STAGE_LEAD);
        lead.setScore(15);

        when(leadRepository.findById(1L)).thenReturn(Optional.of(lead));
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));

        Lead demo = leadKanbanService.moveStage(1L, Lead.STAGE_ATTENDED_DEMO);
        assertEquals(Lead.STAGE_ATTENDED_DEMO, demo.getStage());
        assertEquals(50, demo.getScore());

        Lead enrolled = leadKanbanService.moveStage(1L, Lead.STAGE_ENROLLED);
        assertEquals(Lead.STAGE_ENROLLED, enrolled.getStage());
        assertEquals(90, enrolled.getScore());

        assertThrows(IllegalArgumentException.class,
                () -> leadKanbanService.moveStage(1L, Lead.STAGE_LEAD));
    }

    @Test
    void createLeadRejectsInvalidEmail() {
        CreateLeadRequest req = new CreateLeadRequest(null, "Test", "invalid-email", null, null);

        assertThrows(IllegalArgumentException.class, () -> leadKanbanService.createLead(req));
    }
}
