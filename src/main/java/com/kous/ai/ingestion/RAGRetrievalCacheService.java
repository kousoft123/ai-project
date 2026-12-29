package com.kous.ai.ingestion;
import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class RAGRetrievalCacheService {

    private final VectorStore vectorStore;

    @Cacheable(
        cacheNames = "ragRetrieval",
        key = "#question"
    )
    public List<Document> retrieve(String question) {

        log.info("Retrieval cache MISS: {}", question);

        return vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(question)
                        .topK(5)
                        .similarityThreshold(0.75)
                        .build()
        );
    }
}