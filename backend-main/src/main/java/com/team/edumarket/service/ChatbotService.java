package com.team.edumarket.service;

import com.team.edumarket.dto.ChatResponse;
import com.team.edumarket.model.ChatMessage;
import com.team.edumarket.model.ChatSession;
import com.team.edumarket.model.Course;
import com.team.edumarket.repository.ChatMessageRepository;
import com.team.edumarket.repository.ChatSessionRepository;
import com.team.edumarket.repository.CourseRepository;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatbotService {

    private static final Logger log = LoggerFactory.getLogger(ChatbotService.class);
    private static final int MAX_HISTORY_TURNS = 12;

    private final ChatClient chatClient;
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final CourseRepository courseRepository;
    private final String apiKey;

    @Autowired
    public ChatbotService(ChatClient.Builder chatClientBuilder,
                          ChatSessionRepository sessionRepository,
                          ChatMessageRepository messageRepository,
                          CourseRepository courseRepository,
                          @Value("${spring.ai.google.genai.api-key:not-configured}") String apiKey,
                          @Value("${spring.ai.google.genai.chat.model:gemini-2.5-flash}") String chatModel,
                          @Value("${spring.ai.google.genai.chat.temperature:0.7}") Double temperature) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.courseRepository = courseRepository;
        this.apiKey = apiKey;
        this.chatClient = chatClientBuilder != null
                ? chatClientBuilder
                        .defaultSystem(
                                "You are EduBot, the official AI course advisor for EduMarket. "
                                        + "Answer questions accurately using the provided EduMarket approved course catalog "
                                        + "and conversation history. Prices are in BDT (৳). Maintain a helpful, concise, professional tone."
                        )
                        .defaultOptions(
                                GoogleGenAiChatOptions.builder()
                                        .model(chatModel)
                                        .temperature(temperature)
                                        .build()
                        )
                        .build()
                : null;
    }

    /**
     * Package-private constructor for isolated unit testing without requiring a live Gemini ChatClient.
     */
    ChatbotService(ChatClient chatClient,
                   ChatSessionRepository sessionRepository,
                   ChatMessageRepository messageRepository,
                   CourseRepository courseRepository,
                   String apiKey) {
        this.chatClient = chatClient;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.courseRepository = courseRepository;
        this.apiKey = apiKey;
    }

    @Transactional
    public ChatResponse processMessage(Long userId, Long sessionId, String userMessage) {
        String cleanMessage = userMessage == null ? "" : userMessage.trim();
        if (cleanMessage.isEmpty()) {
            throw new IllegalArgumentException("Message cannot be empty.");
        }

        // 1. Create or fetch persistent session (returning the actual created sessionId)
        ChatSession session;
        if (sessionId == null) {
            session = createSession(userId, cleanMessage);
        } else {
            session = sessionRepository.findById(sessionId)
                    .orElseGet(() -> createSession(userId, cleanMessage));
        }

        // 2. Load prior conversation history BEFORE persisting the new turn
        List<ChatMessage> priorHistory = messageRepository.findBySessionIdOrderBySentAtAsc(session.getSessionId());

        // 3. Persist incoming user turn
        messageRepository.save(new ChatMessage(session.getSessionId(), "USER", cleanMessage));

        // 4. Generate AI reply with conversation history + approved catalog context
        String aiReply;
        if (apiKey == null || apiKey.isBlank() || "not-configured".equalsIgnoreCase(apiKey.trim()) || chatClient == null) {
            aiReply = "EduBot requires a valid GOOGLE_API_KEY environment variable on the server to generate live Gemini AI responses. "
                    + "Your message has been saved to session #" + session.getSessionId() + ".";
        } else {
            try {
                String prompt = buildContextualPrompt(priorHistory, cleanMessage);
                String reply = chatClient.prompt().user(prompt).call().content();
                aiReply = (reply != null && !reply.isBlank())
                        ? reply.trim()
                        : "I could not generate a response right now. Please try rephrasing your question.";
            } catch (Exception ex) {
                log.error("Gemini chat completion failed for session {}", session.getSessionId(), ex);
                aiReply = "EduBot is temporarily unable to reach the AI service. Please try again in a moment.";
            }
        }

        // 5. Persist bot turn and return ACTUAL sessionId + reply
        messageRepository.save(new ChatMessage(session.getSessionId(), "BOT", aiReply));
        return new ChatResponse(session.getSessionId(), aiReply);
    }

    private ChatSession createSession(Long userId, String firstMessage) {
        ChatSession created = new ChatSession();
        created.setUserId(userId != null ? userId : 1L);
        created.setTitle(firstMessage.length() > 30 ? firstMessage.substring(0, 30) + "..." : firstMessage);
        return sessionRepository.save(created);
    }

    String buildContextualPrompt(List<ChatMessage> priorHistory, String currentUserMessage) {
        StringBuilder sb = new StringBuilder();

        if (courseRepository != null) {
            List<Course> approvedCourses = courseRepository.findAll().stream()
                    .filter(Course::isPubliclyVisible)
                    .limit(20)
                    .toList();
            if (!approvedCourses.isEmpty()) {
                sb.append("Approved EduMarket Courses (prices in BDT):\n");
                for (Course c : approvedCourses) {
                    String price = c.getPrice() != null
                            ? c.getPrice().setScale(2, RoundingMode.HALF_UP).toPlainString()
                            : "0.00";
                    sb.append("- ").append(c.getTitle())
                            .append(" | Level: ").append(c.getLevel() != null ? c.getLevel() : "All Levels")
                            .append(" | Price: ").append(price).append(" BDT\n");
                }
                sb.append("\n");
            }
        }

        if (priorHistory != null && !priorHistory.isEmpty()) {
            int start = Math.max(0, priorHistory.size() - MAX_HISTORY_TURNS);
            String historyText = priorHistory.subList(start, priorHistory.size()).stream()
                    .map(m -> m.getSenderType() + ": " + m.getContent())
                    .collect(Collectors.joining("\n"));
            sb.append("Recent Conversation History:\n").append(historyText).append("\n\n");
        }

        sb.append("Current User Question:\n").append(currentUserMessage);
        return sb.toString();
    }
}
