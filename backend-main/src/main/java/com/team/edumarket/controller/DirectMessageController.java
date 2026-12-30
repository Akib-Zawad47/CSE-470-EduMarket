package com.team.edumarket.controller;

import com.team.edumarket.dto.*;
import com.team.edumarket.security.SecurityUtils;
import com.team.edumarket.security.TokenService.TokenClaims;
import com.team.edumarket.service.DirectMessagingService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/messages")
public class DirectMessageController {

    private final DirectMessagingService directMessagingService;

    public DirectMessageController(DirectMessagingService directMessagingService) {
        this.directMessagingService = directMessagingService;
    }

    @GetMapping("/contacts")
    public List<ContactUserDTO> getContacts(
            @RequestParam(required = false) Long userId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (userId != null) {
            SecurityUtils.requireSelf(claims, userId);
        }
        return directMessagingService.getAvailableContacts(claims.userId());
    }

    @GetMapping("/threads")
    public List<MessageThreadDTO> getThreads(
            @RequestParam(required = false) Long userId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (userId != null) {
            SecurityUtils.requireSelf(claims, userId);
        }
        return directMessagingService.getThreadsForUser(claims.userId());
    }

    @PostMapping("/threads")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageThreadDTO createOrGetThread(
            @RequestBody CreateThreadRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (request != null && request.startedByUserId() != null) {
            SecurityUtils.requireSelf(claims, request.startedByUserId());
        }
        CreateThreadRequest scoped = new CreateThreadRequest(
                claims.userId(),
                request != null ? request.recipientUserId() : null,
                request != null ? request.initialMessage() : null
        );
        return directMessagingService.createOrGetThread(scoped);
    }

    @GetMapping("/threads/{threadId}/messages")
    public List<DirectMessageDTO> getMessages(
            @PathVariable Long threadId,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "true") boolean markRead,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (userId != null) {
            SecurityUtils.requireSelf(claims, userId);
        }
        return directMessagingService.getMessagesInThread(threadId, claims.userId(), markRead);
    }

    @PostMapping("/threads/{threadId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public DirectMessageDTO sendMessage(
            @PathVariable Long threadId,
            @RequestBody SendMessageRequest request,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (request != null && request.senderId() != null) {
            SecurityUtils.requireSelf(claims, request.senderId());
        }
        SendMessageRequest scoped = new SendMessageRequest(
                claims.userId(),
                request != null ? request.content() : null
        );
        return directMessagingService.sendMessage(threadId, scoped);
    }

    @PutMapping("/threads/{threadId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAsRead(
            @PathVariable Long threadId,
            @RequestParam(required = false) Long userId,
            Authentication authentication
    ) {
        TokenClaims claims = SecurityUtils.requireClaims(authentication);
        if (userId != null) {
            SecurityUtils.requireSelf(claims, userId);
        }
        directMessagingService.markThreadAsRead(threadId, claims.userId());
    }
}
