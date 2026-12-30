package com.team.edumarket.controller;

import com.team.edumarket.dto.ChatRequest;
import com.team.edumarket.dto.ChatResponse;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.service.ChatbotService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chatbot")
public class ChatbotController {

    private final ChatbotService chatbotService;

    public ChatbotController(ChatbotService chatbotService) {
        this.chatbotService = chatbotService;
    }

    @PostMapping("/ask")
    public ResponseEntity<ChatResponse> askChatbot(
            @RequestBody ChatRequest request,
            Authentication authentication
    ) {
        if (request == null || request.getMessage() == null || request.getMessage().trim().isEmpty()) {
            return ResponseEntity.badRequest().body(new ChatResponse(null, "Message cannot be empty."));
        }
        Long resolvedUserId = request.getUserId();
        if (authentication != null && authentication.getPrincipal() != null) {
            try {
                resolvedUserId = SecurityUtils.requireClaims(authentication).userId();
            } catch (Exception ignored) {
                // Public guest chatbot usage falls back to request/default userId
            }
        }
        ChatResponse response = chatbotService.processMessage(resolvedUserId, request.getSessionId(), request.getMessage());
        return ResponseEntity.ok(response);
    }
}
