# Spring AI RAG Application

A Retrieval-Augmented Generation (RAG) application built with **Java**,
**Spring Boot**, **Spring AI**, **Ollama**, and a **VectorStore**. The
application ingests PDF documents, splits their content into smaller
chunks, stores embeddings in a vector store, retrieves relevant chunks
for a user question, and asks an LLM to generate a context-grounded
answer.

> **Project status:** This README documents the implementation discussed
> in this project. Confirm the exact Spring Boot, Spring AI, Ollama
> model, and vector-store versions/configuration in your `pom.xml` and
> `application.yml` before deployment.

## Table of contents

-   [Features](#features)
-   [Architecture](#architecture)
-   [Technology stack](#technology-stack)
-   [Prerequisites](#prerequisites)
-   [Project structure](#project-structure)
-   [Configuration](#configuration)
-   [Run the application](#run-the-application)
-   [Document ingestion](#document-ingestion)
-   [Ask questions](#ask-questions)
-   [Caching](#caching)
-   [Chunking and embedding limits](#chunking-and-embedding-limits)
-   [Troubleshooting](#troubleshooting)
-   [Production considerations](#production-considerations)

## Features

-   PDF document ingestion from the application classpath.
-   Text chunking with configurable chunk size and overlap.
-   Embedding generation through the configured Spring AI embedding
    model.
-   Vector similarity search for relevant document chunks.
-   Context-grounded answer generation through Spring AI `ChatClient`.
-   Caffeine caching for retrieved chunks and generated answers.
-   Cache invalidation after successful document ingestion.
-   A conservative configuration suitable for local development on a
    CPU-only machine.

## Architecture

``` text
                    +----------------------+
                    |      Client          |
                    +----------+-----------+
                               |
                               v
                    +----------------------+
                    |    RAG Controller    |
                    |      /rag            |
                    +----------+-----------+
                               |
                 +-------------+-------------+
                 |                           |
                 v                           v
       +--------------------+      +---------------------+
       |  RAGQueryService   |      | Document ingestion  |
       +---------+----------+      +----------+----------+
                 |                            |
                 v                            v
       +--------------------+      +---------------------+
       | Answer cache       |      | Load PDF document   |
       | ragAnswers         |      +----------+----------+
       +---------+----------+                 |
                 | cache miss                 v
                 v                 +---------------------+
       +--------------------+      | Split into chunks   |
       | Retrieval cache    |      +----------+----------+
       | ragRetrieval       |                 |
       +---------+----------+                 v
                 | cache miss      +---------------------+
                 v                 | Embedding model     |
       +--------------------+      +----------+----------+
       | Vector similarity  |                 |
       | search             |                 v
       +---------+----------+      +---------------------+
                 |                 | VectorStore         |
                 v                 +---------------------+
       +--------------------+
       | Relevant chunks    |
       +---------+----------+
                 |
                 v
       +--------------------+
       | Ollama Chat Model  |
       | Generate answer    |
       +---------+----------+
                 |
                 v
       +--------------------+
       | Return and cache   |
       | answer             |
       +--------------------+
```

### Query flow

1.  The client submits a question to the RAG endpoint.
2.  `RAGQueryService` checks the `ragAnswers` cache.
3.  On an answer-cache miss, `RAGRetrievalCacheService` checks
    `ragRetrieval`.
4.  On a retrieval-cache miss, the service runs vector similarity
    search.
5.  The retrieved chunks are added to the prompt as context.
6.  `ChatClient` calls the configured chat model.
7.  The answer is returned and cached.

### Ingestion flow

1.  Load the configured PDF resource.
2.  Extract its pages and text.
3.  Split the text into overlapping chunks.
4.  Generate an embedding for each chunk.
5.  Add the chunks to the vector store.
6.  Clear the answer and retrieval caches so later queries use the newly
    ingested content.

## Technology stack

  Component                             Technology
  ------------------------------------- ----------------------------------------
  Language                              Java
  Application framework                 Spring Boot
  AI integration                        Spring AI
  Chat model                            Ollama (as configured)
  Embedding model                       Ollama embedding model (as configured)
  Retrieval                             Spring AI `VectorStore`
  Cache                                 Caffeine via Spring Cache
  Document format currently described   PDF
  Build tool                            Maven

The concrete vector-store implementation is determined by the
application's Spring configuration and dependencies. Check your
configuration to determine whether it is a persistent store or an
in-memory store. An in-memory vector store is not suitable for durable
production data.

## Prerequisites

-   Java version compatible with the Spring Boot version used by the
    project.
-   Maven.
-   Ollama installed and running locally, if using the local Ollama
    configuration.
-   The chat and embedding models configured in Ollama.
-   A configured Spring AI `VectorStore` bean.
-   A PDF file placed at the classpath location configured by the
    ingestion service.

Check Ollama is available:

``` bash
ollama --version
ollama list
```

Pull the models that match your `application.yml` configuration. Example
model names only:

``` bash
ollama pull qwen2.5:3b
ollama pull nomic-embed-text
```

Use the same embedding model consistently for document ingestion and
query embedding. Changing embedding models or vector dimensions
generally requires re-embedding the documents and
recreating/reconfiguring the vector collection/table.

## Project structure

The package names below follow the implementation discussed in this
project. Adjust the tree if your repository uses different class names
or packages.

``` text
src/
└── main/
    ├── java/
    │   └── com/
    │       └── kous/
    │           └── ai/
    │               ├── config/
    │               │   └── CacheConfig.java
    │               ├── controller/
    │               │   └── RAGController.java
    │               └── ingestion/
    │                   ├── DocumentIngestionService.java
    │                   ├── RAGQueryService.java
    │                   └── RAGRetrievalCacheService.java
    └── resources/
        ├── application.yml
        └── pdf/
            └── spring-boot-reference.pdf
```

Your actual project may also contain document extraction services, DTOs,
additional controllers, and vector-store configuration classes.

## Configuration

Configure the Ollama base URL, chat model, embedding model, and vector
store in `src/main/resources/application.yml`.

Example starting point:

``` yaml
spring:
  ai:
    ollama:
      base-url: http://localhost:11434
      chat:
        options:
          model: qwen2.5:3b
          temperature: 0.2
      embedding:
        options:
          model: nomic-embed-text
```

This is an illustrative configuration. Property names and supported
options can vary by Spring AI version and starter. Keep the model names
aligned with the models installed in Ollama and verify the exact
property structure against the version used by your project.

If your vector store requires connection details, configure them in the
same file or through environment variables. Do not commit credentials,
API keys, or production database passwords.

### Caffeine dependencies

If not already present, add Spring Cache and Caffeine to `pom.xml`:

``` xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-cache</artifactId>
</dependency>

<dependency>
    <groupId>com.github.ben-manes.caffeine</groupId>
    <artifactId>caffeine</artifactId>
</dependency>
```

Use Spring Boot dependency management for dependency versions unless
your project deliberately manages them itself.

## Run the application

Start Ollama:

``` bash
ollama serve
```

In a separate terminal, verify that the configured models are available:

``` bash
ollama list
```

Build and test the project:

``` bash
mvn clean test
```

Run the application:

``` bash
mvn spring-boot:run
```

Alternatively, package and run the JAR:

``` bash
mvn clean package
java -jar target/<application-jar>.jar
```

Replace `<application-jar>.jar` with the actual generated JAR name.

## Document ingestion

The ingestion service described here loads a PDF from:

``` text
src/main/resources/pdf/spring-boot-reference.pdf
```

The resource path must match the path used in
`DocumentIngestionService`. The service extracts the PDF text, splits it
into chunks, embeds the chunks, and adds them to the vector store.

### Chunking

The example implementation starts with:

-   Chunk size: 300 characters.
-   Chunk overlap: 50 characters.

These are character counts, not token counts. The maximum safe input
depends on the embedding model's context/token limit and tokenizer. If
Ollama returns an input-length/context-length error, reduce the chunk
size and test again.

For large documents, consider batching chunks carefully rather than
issuing too many simultaneous embedding requests on a CPU-only machine.

### Re-ingestion

If ingestion runs every time the application starts, the vector store
may accumulate duplicate chunks unless the ingestion process is
idempotent. For repeatable ingestion, consider:

-   Assigning stable document and chunk IDs.
-   Tracking source filename, version, and checksum in metadata.
-   Skipping unchanged documents.
-   Deleting or updating old chunks when a source document changes.
-   Using the vector store's supported update/upsert or delete
    operations.

## Ask questions

The query service described here retrieves up to five chunks with a
similarity threshold of `0.75`, then sends the context and question to
the chat model.

The controller mapping in the project context is `/rag`. Confirm the
exact method mapping in `RAGController` before using the example request
below.

Example, if your controller exposes `POST /rag/ask` and accepts JSON:

``` bash
curl -X POST http://localhost:8080/rag/ask \
  -H "Content-Type: application/json" \
  -d "{\"question\":\"What does the document say about the topic?\"}"
```

The request field and response format depend on your controller DTO or
method signature. Update the example to match your actual endpoint
contract.

## Caching

The application uses two Caffeine caches:

  -----------------------------------------------------------------------
  Cache                   Stores                  Benefit
  ----------------------- ----------------------- -----------------------
  `ragAnswers`            Final answer for a      Skips retrieval and the
                          question                LLM call for a cache
                                                  hit

  `ragRetrieval`          Retrieved document      Skips vector similarity
                          chunks for a question   search for a cache hit
  -----------------------------------------------------------------------

Example cache settings:

-   Maximum entries: 100 per cache.
-   Expiration after write: 5 minutes.
-   Cache statistics enabled.

These are starting values, not a hard memory limit. The maximum size
applies separately to each cache.

### Cache invalidation

After successful document ingestion, clear both caches:

``` java
cacheManager.getCache("ragAnswers").clear();
cacheManager.getCache("ragRetrieval").clear();
```

Perform the same invalidation after document updates or deletions.
Otherwise, users may receive answers based on stale content until the
cache entries expire.

### Cache scope and security

The example cache key is based on the normalized question. This is
suitable only when all users share the same knowledge base and access
permissions. In a multi-tenant or access-controlled system:

-   Include tenant and authorization scope in the cache key.
-   Apply the same scope as a filter to vector retrieval.
-   Never reuse a cached answer across users who are allowed to see
    different documents.

This implementation caches retrieval results and generated answers. It
does **not** implement embedding-vector caching or semantic similarity
caching. Similar but differently worded questions are separate exact-key
cache entries.

## Chunking and embedding limits

An error such as:

``` text
HTTP 400 - the input length exceeds the context length
```

during `OllamaApi.embed` indicates that the text sent to the embedding
model is too long for that model's embedding input limit.

Recommended checks:

1.  Log the character length of each chunk before embedding.
2.  Reduce chunk size and test with a representative PDF.
3.  Confirm the embedding model and its documented input limits.
4.  Ensure ingestion and query-time embedding use the same model and
    vector dimensions.
5.  Do not assume chat-model context settings change the embedding
    model's input limit.

Ollama KV cache settings affect chat inference memory/performance; they
do not fix an oversized embedding input.

## Troubleshooting

  --------------------------------------------------------------------------------------------------
  Symptom                                         Likely cause            Checks
  ----------------------------------------------- ----------------------- --------------------------
  `No qualifying bean of type ChatClient`         No `ChatClient` bean is Define a `ChatClient` bean
                                                  configured              from the configured
                                                                          `ChatModel`, or
                                                                          inject/build it using the
                                                                          pattern supported by your
                                                                          Spring AI version

  `the input length exceeds the context length`   A chunk is too large    Reduce chunk size and
                                                  for the embedding model verify embedding model
                                                                          limits

  `Connection refused` from Ollama                Ollama is not running   Start Ollama and check
                                                  or URL/port is          `http://localhost:11434`
                                                  incorrect               

  Model not found                                 Required model is not   Run `ollama list` and pull
                                                  installed locally       the configured model

  Vector dimension mismatch                       Ingestion and query     Use one embedding model
                                                  embeddings use          consistently and
                                                  different               rebuild/re-embed the
                                                  models/dimensions, or   vector store when changing
                                                  the store schema has a  dimensions
                                                  different dimension     

  Empty retrieval results                         No chunks were          Check ingestion logs,
                                                  ingested, similarity    vector-store contents,
                                                  threshold is too high,  `topK`, and similarity
                                                  or query/context do not threshold
                                                  match                   

  Duplicate chunks after restart                  Startup ingestion adds  Add stable IDs/checksums
                                                  the same content        and idempotent update
                                                  repeatedly              logic

  Old answer after document update                Cache was not           Clear both RAG caches
                                                  invalidated             after every successful
                                                                          content change

  `getFile()` fails after packaging               A classpath resource    Read the resource as a
                                                  inside a JAR is not a   stream or use Spring's
                                                  normal filesystem file  resource APIs
  --------------------------------------------------------------------------------------------------

## Production considerations

Before deploying this application, consider the following:

-   **Persistent vector storage:** Use a durable vector database/store
    rather than an in-memory store.
-   **Ingestion lifecycle:** Move large or slow ingestion jobs out of
    application startup and into a controlled job or asynchronous
    workflow.
-   **Idempotency:** Avoid duplicate vectors when documents are
    reprocessed.
-   **Document metadata:** Preserve source document, page, chunk ID, and
    ingestion version for traceability and citations.
-   **Access control:** Enforce tenant/document permissions during
    retrieval and cache lookup.
-   **Cache invalidation:** Invalidate cached retrievals and answers on
    every relevant document change.
-   **Observability:** Record ingestion counts, chunk sizes, embedding
    failures, retrieval latency, cache hit/miss rates, and LLM latency.
-   **Resilience:** Configure sensible timeouts, bounded retries, and
    graceful handling of unavailable model services.
-   **Resource limits:** On a 16 GB CPU-only machine, start with small
    quantized chat models, low concurrency, and modest context sizes;
    measure memory and latency before increasing them.
-   **Secrets:** Keep credentials in environment variables or a secret
    manager.
-   **Evaluation:** Test retrieval quality and answer faithfulness with
    a representative question set before production use.

## License

Add the license applicable to your repository before publishing or
distributing this project.
