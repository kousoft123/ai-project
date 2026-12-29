package com.kous.ai.ingestion;



import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;

import com.networknt.schema.path.Path;

import jakarta.annotation.Resource;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

@Service
public class DocumentIngestionService implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);
    @Value("classpath:/pdf/spring-boot-reference.pdf")
    private String resource;
    private final VectorStore vectorStore;
    private final CacheManager cacheManager;
    
    private static final int CHUNK_SIZE = 300;
    private static final int CHUNK_OVERLAP = 50;

    

   public DocumentIngestionService(VectorStore vectorStore, CacheManager cacheManager) {
		
		this.vectorStore = vectorStore;
		this.cacheManager = cacheManager;
	}

   /* @Override
    public void run(String... args) {
    	TikaDocumentReader reader = new TikaDocumentReader(resource);
    	TokenTextSplitter textSplitter = new TokenTextSplitter();
        
        log.info("Ingesting PDF file");
        vectorStore.accept(textSplitter.split(reader.read()));
        log.info("Completed Ingesting PDF file");
    }*/
    
   

    @Override
    public void run(String... args) {

        List<Document> documents = loadDocuments();

        log.info("Total source documents: {}", documents.size());

        int totalChunks = 0;

        for (Document document : documents) {

            String content = document.getText();

            if (content == null || content.isBlank()) {
                continue;
            }

            List<Document> chunks = splitDocument(document);

            log.info("Generated {} chunks", chunks.size());

            // Send one chunk per embedding request.
            for (Document chunk : chunks) {

                String text = chunk.getText();

                log.info("Embedding chunk with {} characters", text.length());

                vectorStore.add(List.of(chunk));

                totalChunks++;
            }
        }
        clearRagCache();
        log.info("Ingestion completed. Total embedded chunks: {}",
                totalChunks);
    }

    private List<Document> splitDocument(Document document) {

        String content = document.getText();

        List<Document> chunks = new ArrayList<>();

        int start = 0;

        while (start < content.length()) {

            int end = Math.min(start + CHUNK_SIZE, content.length());

            // Avoid splitting words where possible.
            if (end < content.length()) {

                int lastSpace = content.lastIndexOf(' ', end);

                if (lastSpace > start) {
                    end = lastSpace;
                }
            }

            String chunkText = content.substring(start, end).trim();

            if (!chunkText.isBlank()) {

                Document chunk = new Document(
                        chunkText,
                        document.getMetadata()
                );

                chunks.add(chunk);
            }

            if (end >= content.length()) {
                break;
            }

            start = Math.max(start + 1, end - CHUNK_OVERLAP);
        }

        return chunks;
    }
    private List<Document> loadDocuments() {
    	 String filePath = "src/main/resources/pdf/spring-boot-reference.pdf";

    	    FileSystemResource resource = new org.springframework.core.io.FileSystemResource(Paths.get(filePath).toFile());

    	    PagePdfDocumentReader pdfReader =
    	            new PagePdfDocumentReader(resource);

    	    return pdfReader.get();
    }
    
    private void clearRagCache() {

    	clearCache("ragAnswers");
        clearCache("ragRetrieval");

        log.info("RAG caches cleared after document ingestion");
    }
    private void clearCache(String cacheName) {

        Cache cache = cacheManager.getCache(cacheName);

        if (cache != null) {
            cache.clear();
        } else {
            log.warn("Cache '{}' was not configured", cacheName);
        }
    }
}