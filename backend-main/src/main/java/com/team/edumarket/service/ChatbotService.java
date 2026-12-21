package com.team.edumarket.service;

import com.team.edumarket.model.ChatMessage;
import com.team.edumarket.model.ChatSession;
import com.team.edumarket.repository.ChatMessageRepository;
import com.team.edumarket.repository.ChatSessionRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatbotService {

    private final ChatClient chatClient;
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final String apiKey;

    public ChatbotService(ChatClient.Builder chatClientBuilder,
                          ChatSessionRepository sessionRepository,
                          ChatMessageRepository messageRepository,
                          @Value("${spring.ai.google.genai.api-key:not-configured}") String apiKey,
                          @Value("${spring.ai.google.genai.chat.model:gemini-2.5-flash}") String chatModel,
                          @Value("${spring.ai.google.genai.chat.temperature:0.7}") Double temperature) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.apiKey = apiKey;
        this.chatClient = chatClientBuilder
                .defaultSystem(
                    "You are EduBot, the official AI assistant for EduMarket, a premier university online course platform. " +
                    "Assist users with available courses, course categories, prices, discounts, instructor info, " +
                    "enrollment procedures, and payment questions. Maintain a helpful, professional tone."
                )
                .defaultOptions(
                    GoogleGenAiChatOptions.builder()
                        .model(chatModel)
                        .temperature(temperature)
                        .build()
                )
                .build();
    }

    @Transactional
    public String processMessage(Long userId, Long sessionId, String userMessage) {
        // 1. Create or fetch session
        ChatSession session;
        if (sessionId == null || !sessionRepository.existsById(sessionId)) {
            session = new ChatSession();
            session.setUserId(userId != null ? userId : 1L);
            session.setTitle(userMessage.length() > 30 ? userMessage.substring(0, 30) + "..." : userMessage);
            session = sessionRepository.save(session);
        } else {
            session = sessionRepository.findById(sessionId).get();
        }

        // 2. Save user message to database
        messageRepository.save(new ChatMessage(session.getSessionId(), "USER", userMessage));

        // 3. Get AI response from Gemini via Spring AI (or return friendly guidance when key is unset)
        String aiReply;
        if (apiKey == null || apiKey.isBlank() || "not-configured".equalsIgnoreCase(apiKey.trim())) {
            aiReply = "EduBot needs a valid GOOGLE_GEMINI_API_KEY environment variable to generate live AI responses. Your message was saved to the chat session.";
        } else {
            try {
                aiReply = chatClient.prompt().user(userMessage).call().content();
            } catch (Exception e) {
                e.printStackTrace();
                aiReply = "AI Error: " + e.getMessage();
            }
        }

        // 4. Save bot response to database
        messageRepository.save(new ChatMessage(session.getSessionId(), "BOT", aiReply));

        return aiReply;
    }
}
