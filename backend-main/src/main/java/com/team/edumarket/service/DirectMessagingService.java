package com.team.edumarket.service;

import com.team.edumarket.dto.*;
import com.team.edumarket.model.DirectMessage;
import com.team.edumarket.model.MessageThread;
import com.team.edumarket.model.UserAccount;
import com.team.edumarket.repository.DirectMessageRepository;
import com.team.edumarket.repository.MessageThreadRepository;
import com.team.edumarket.repository.UserAccountRepository;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DirectMessagingService {

    private final UserAccountRepository userAccountRepository;
    private final MessageThreadRepository messageThreadRepository;
    private final DirectMessageRepository directMessageRepository;
    private final LeadScoringService leadScoringService;

    @Autowired
    public DirectMessagingService(
            UserAccountRepository userAccountRepository,
            MessageThreadRepository messageThreadRepository,
            DirectMessageRepository directMessageRepository,
            @Autowired(required = false) LeadScoringService leadScoringService
    ) {
        this.userAccountRepository = userAccountRepository;
        this.messageThreadRepository = messageThreadRepository;
        this.directMessageRepository = directMessageRepository;
        this.leadScoringService = leadScoringService;
    }

    public DirectMessagingService(
            UserAccountRepository userAccountRepository,
            MessageThreadRepository messageThreadRepository,
            DirectMessageRepository directMessageRepository
    ) {
        this(userAccountRepository, messageThreadRepository, directMessageRepository, null);
    }

    @Transactional(readOnly = true)
    public List<ContactUserDTO> getAvailableContacts(Long userId) {
        UserAccount currentUser = getUserOrThrow(userId);
        String targetRole = switch (currentUser.getRole()) {
            case "STUDENT" -> "INSTRUCTOR";
            case "INSTRUCTOR" -> "STUDENT";
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Direct messaging contacts are available for STUDENT and INSTRUCTOR roles."
            );
        };

        return userAccountRepository.findByRoleOrderByNameAsc(targetRole).stream()
                .map(u -> new ContactUserDTO(u.getUserId(), u.getName(), u.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MessageThreadDTO> getThreadsForUser(Long userId) {
        getUserOrThrow(userId);
        List<MessageThread> threads = messageThreadRepository.findAllByParticipant(userId);

        List<MessageThreadDTO> result = new ArrayList<>();
        for (MessageThread thread : threads) {
            UserAccount other = thread.getStartedBy().getUserId().equals(userId)
                    ? thread.getRecipient()
                    : thread.getStartedBy();

            Optional<DirectMessage> latestOpt = directMessageRepository
                    .findTopByThread_ThreadIdOrderBySentAtDescMessageIdDesc(thread.getThreadId());

            String lastMessage = latestOpt.map(DirectMessage::getContent).orElse("No messages yet");
            LocalDateTime lastMessageAt = latestOpt.map(DirectMessage::getSentAt).orElse(thread.getCreatedAt());
            long unreadCount = directMessageRepository
                    .countByThread_ThreadIdAndSender_UserIdNotAndIsReadFalse(thread.getThreadId(), userId);

            result.add(new MessageThreadDTO(
                    thread.getThreadId(),
                    other.getUserId(),
                    other.getName(),
                    other.getRole(),
                    lastMessage,
                    lastMessageAt,
                    unreadCount,
                    thread.getCreatedAt()
            ));
        }

        result.sort(Comparator.comparing(MessageThreadDTO::lastMessageAt).reversed());
        return result;
    }

    @Transactional
    public MessageThreadDTO createOrGetThread(CreateThreadRequest request) {
        if (request == null || request.startedByUserId() == null || request.recipientUserId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startedByUserId and recipientUserId are required.");
        }
        if (request.startedByUserId().equals(request.recipientUserId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot start a message thread with yourself.");
        }

        UserAccount starter = getUserOrThrow(request.startedByUserId());
        UserAccount recipient = getUserOrThrow(request.recipientUserId());
        validateStudentInstructorPair(starter, recipient);

        boolean[] createdNew = {false};
        MessageThread thread = messageThreadRepository
                .findBetweenUsers(starter.getUserId(), recipient.getUserId())
                .orElseGet(() -> {
                    createdNew[0] = true;
                    MessageThread newThread = new MessageThread();
                    newThread.setStartedBy(starter);
                    newThread.setRecipient(recipient);
                    return messageThreadRepository.save(newThread);
                });

        if (createdNew[0] && leadScoringService != null && "STUDENT".equalsIgnoreCase(starter.getRole())) {
            try {
                leadScoringService.recordStudentInquiry(starter.getUserId(), recipient.getUserId());
            } catch (Exception ignored) {
                // Automatic lead inquiry tracking must never block messaging
            }
        }

        if (request.initialMessage() != null && !request.initialMessage().isBlank()) {
            sendMessage(thread.getThreadId(), new SendMessageRequest(starter.getUserId(), request.initialMessage()));
        }

        UserAccount other = thread.getStartedBy().getUserId().equals(starter.getUserId())
                ? thread.getRecipient()
                : thread.getStartedBy();

        Optional<DirectMessage> latestOpt = directMessageRepository
                .findTopByThread_ThreadIdOrderBySentAtDescMessageIdDesc(thread.getThreadId());

        return new MessageThreadDTO(
                thread.getThreadId(),
                other.getUserId(),
                other.getName(),
                other.getRole(),
                latestOpt.map(DirectMessage::getContent).orElse("No messages yet"),
                latestOpt.map(DirectMessage::getSentAt).orElse(thread.getCreatedAt()),
                directMessageRepository.countByThread_ThreadIdAndSender_UserIdNotAndIsReadFalse(
                        thread.getThreadId(), starter.getUserId()
                ),
                thread.getCreatedAt()
        );
    }

    @Transactional
    public List<DirectMessageDTO> getMessagesInThread(Long threadId, Long viewerUserId, boolean markRead) {
        MessageThread thread = getThreadOrThrow(threadId);
        verifyParticipant(thread, viewerUserId);

        if (markRead) {
            directMessageRepository.markThreadMessagesAsRead(threadId, viewerUserId);
        }

        return directMessageRepository.findByThreadIdOrderBySentAtAsc(threadId).stream()
                .map(this::toMessageDTO)
                .toList();
    }

    @Transactional
    public DirectMessageDTO sendMessage(Long threadId, SendMessageRequest request) {
        if (request == null || request.senderId() == null || request.content() == null || request.content().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "senderId and non-empty content are required.");
        }

        MessageThread thread = getThreadOrThrow(threadId);
        UserAccount sender = getUserOrThrow(request.senderId());
        verifyParticipant(thread, sender.getUserId());

        DirectMessage message = new DirectMessage();
        message.setThread(thread);
        message.setSender(sender);
        message.setContent(request.content().trim());
        message.setRead(false);

        DirectMessage saved = directMessageRepository.save(message);
        return toMessageDTO(saved);
    }

    @Transactional
    public void markThreadAsRead(Long threadId, Long readerUserId) {
        MessageThread thread = getThreadOrThrow(threadId);
        verifyParticipant(thread, readerUserId);
        directMessageRepository.markThreadMessagesAsRead(threadId, readerUserId);
    }

    private UserAccount getUserOrThrow(Long userId) {
        return userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + userId));
    }

    private MessageThread getThreadOrThrow(Long threadId) {
        return messageThreadRepository.findById(threadId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Thread not found: " + threadId));
    }

    private void verifyParticipant(MessageThread thread, Long userId) {
        boolean isMember = thread.getStartedBy().getUserId().equals(userId)
                || thread.getRecipient().getUserId().equals(userId);
        if (!isMember) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "User is not a participant in this thread.");
        }
    }

    private void validateStudentInstructorPair(UserAccount a, UserAccount b) {
        boolean validPair = ("STUDENT".equals(a.getRole()) && "INSTRUCTOR".equals(b.getRole()))
                || ("INSTRUCTOR".equals(a.getRole()) && "STUDENT".equals(b.getRole()));
        if (!validPair) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Direct messages must be between a STUDENT and an INSTRUCTOR."
            );
        }
    }

    private DirectMessageDTO toMessageDTO(DirectMessage message) {
        return new DirectMessageDTO(
                message.getMessageId(),
                message.getThread().getThreadId(),
                message.getSender().getUserId(),
                message.getSender().getName(),
                message.getSender().getRole(),
                message.getContent(),
                message.getSentAt(),
                message.isRead()
        );
    }
}
