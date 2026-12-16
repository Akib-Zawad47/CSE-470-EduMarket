package com.team.edumarket.controller;

import com.team.edumarket.dto.*;
import com.team.edumarket.service.DirectMessagingService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/messages")
@CrossOrigin(origins = "*")
public class DirectMessageController {

    private final DirectMessagingService directMessagingService;

    public DirectMessageController(DirectMessagingService directMessagingService) {
        this.directMessagingService = directMessagingService;
    }

    @GetMapping("/contacts")
    public List<ContactUserDTO> getContacts(@RequestParam Long userId) {
        return directMessagingService.getAvailableContacts(userId);
    }

    @GetMapping("/threads")
    public List<MessageThreadDTO> getThreads(@RequestParam Long userId) {
        return directMessagingService.getThreadsForUser(userId);
    }

    @PostMapping("/threads")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageThreadDTO createOrGetThread(@RequestBody CreateThreadRequest request) {
        return directMessagingService.createOrGetThread(request);
    }

    @GetMapping("/threads/{threadId}/messages")
    public List<DirectMessageDTO> getMessages(
            @PathVariable Long threadId,
            @RequestParam Long userId,
            @RequestParam(defaultValue = "true") boolean markRead
    ) {
        return directMessagingService.getMessagesInThread(threadId, userId, markRead);
    }

    @PostMapping("/threads/{threadId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public DirectMessageDTO sendMessage(
            @PathVariable Long threadId,
            @RequestBody SendMessageRequest request
    ) {
        return directMessagingService.sendMessage(threadId, request);
    }

    @PutMapping("/threads/{threadId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAsRead(
            @PathVariable Long threadId,
            @RequestParam Long userId
    ) {
        directMessagingService.markThreadAsRead(threadId, userId);
    }
}
