package com.kous.ai.ingestion;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class RAGQueryService {

	private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final RAGRetrievalCacheService retrievalCacheService;

    @Cacheable(
        cacheNames = "ragAnswers",
        key = "#question.trim().toLowerCase()"
    )
    public String ask(String question) {

        log.info("RAG answer cache MISS: {}", question);

        // Step 1: Retrieve document chunks.
        List<Document> documents =
                retrievalCacheService.retrieve(question);

        if (documents == null || documents.isEmpty()) {
            return "I could not find relevant information in the documents.";
        }

        // Step 2: Build context.
        StringBuilder contextBuilder = new StringBuilder();

        for (Document document : documents) {
            if (document.getText() != null) {
                contextBuilder
                    .append(document.getText())
                    .append("\n\n");
            }
        }

        String context = contextBuilder.toString();

        // Step 3: Generate response.
        String answer = chatClient.prompt()
            .system("""
                You are an enterprise RAG assistant.

                Answer using only the provided context.
                Do not invent or assume information.
                If the answer is unavailable in the context,
                clearly say that the information was not found.
                """)
            .user("""
                Context:
                %s

                Question:
                %s
                """.formatted(context, question))
            .call()
            .content();

        return answer;
    }
}