# Optionraag System & Operational Documentation

This document describes the architecture, operation, endpoints, and deployment of the **Optionraag RAG Application**.

---

## 1. System Architecture

The application is split into two main components:
1. **Java Backend (Spring Boot)**: Exposes business-facing REST endpoints for document ingestion and natural language querying.
2. **Python Vector Service (FastAPI)**: Manages embedding indexing, similarity search, and persistence. Supports either FAISS or ChromaDB.

```mermaid
graph TD
    User([User Client]) -->|POST /api/v1/ingest| JavaApp[Spring Boot Backend]
    User -->|POST /api/v1/query| JavaApp
    JavaApp -->|Embed text/query| OpenAI[OpenAI Embedding Service]
    JavaApp -->|POST /add, /search, /delete| PyService[FastAPI Vector Service]
    PyService -->|Read/Write Vectors| DB[(Vector DB: FAISS or ChromaDB)]
    JavaApp -->|Chat completion using context| OpenAI_Chat[OpenAI Chat Service]
```

### Component Details
* **Java Application Port**: `8080` (configured in [application.properties](file:///c:/D%20Backup%20file/Code/optionraag/src/main/resources/application.properties))
* **Python Vector Service Port**: `8082` (configured in properties as `faiss.serviceUrl`)

---

## 2. Core Java Components

The Java backend resides in the package `com.ai.business` under [src/main/java/com/ai/business/](file:///c:/D%20Backup%20file/Code/optionraag/src/main/java/com/ai/business/).

* **`controller.RagController`**: 
  Exposes external REST endpoints to ingest files and run queries.
* **`service.IngestService`**: 
  Reads JSON files from a specified local directory, chunks the text, invokes the embedding service, and posts them to the vector service.
* **`service.EmbeddingService`**: 
  Uses the Spring AI / OpenAI SDK to generate 1536-dimensional float vectors using the `text-embedding-3-small` model.
* **`service.FaissClient`**: 
  Handles low-level HTTP requests to the Python Vector service.
* **`service.RagService`**: 
  Orchestrates the Retrieval-Augmented Generation flow. It retrieves context vectors, builds a prompt context, calls GPT-4-mini, and returns the compiled response.

---

## 3. Python Vector Services

The Python service maintains the vector store. There are two interchangeable service scripts:
1. **FAISS-based** ([main.py](file:///c:/D%20Backup%20file/Code/main.py)): Uses FAISS CPU Flat index wrapped with an `IndexIDMap` for ID-based deletions. Writes to `data/faiss.index`.
2. **ChromaDB-based** ([faiss-service/main.py](file:///c:/D%20Backup%20file/Code/faiss-service/main.py)): Uses ChromaDB client for persistent sqlite storage. Writes to `data/chroma`.

Both expose the identical REST API, enabling the Java backend to communicate with either implementation transparently.

---

## 4. REST API Reference

### Java Backend Endpoints (Port `8080`)

#### A. Ingest Documents
* **Method**: `POST`
* **Path**: `/api/v1/ingest`
* **Headers**: `Content-Type: application/json`
* **Request Body**:
```json
{
  "path": "./data/json"
}
```
* **Description**: Recursively walks the specified folder, processes JSON files, cleans up their old vectors, chunks their text content, generates embeddings, and adds them to the vector DB.

#### B. Query RAG
* **Method**: `POST`
* **Path**: `/api/v1/query`
* **Headers**: `Content-Type: application/json`
* **Request Body**:
```json
{
  "question": "What are the latest stock options metrics?"
}
```
* **Response Body**:
```json
{
  "answer": "The latest stock options metrics show...",
  "sources": [
    {
      "id": 12,
      "distance": 0.354,
      "metadata": {
        "file": "options_data.json",
        "chunkIndex": 0,
        "text": "...",
        "timestamp": 1783084800
      }
    }
  ]
}
```

---

### Python Vector Service Endpoints (Port `8082`)

#### A. Add Embedding
* **Path**: `/add` (`POST`)
* **Body**: `{"vector": [...], "metadata": {...}}`
* **Response**: `{"id": int}`

#### B. Delete File Vectors
* **Path**: `/delete` (`POST`)
* **Body**: `{"file": "filename.json"}`
* **Response**: `{"status": "success"}`

#### C. Search Vectors
* **Path**: `/search` (`POST`)
* **Body**: `{"vector": [...], "top_k": int, "min_timestamp": float}`
* **Response**: `{"results": [{"id": int, "distance": float, "metadata": {...}}]}`

---

## 5. Operations & Workflows

### A. Ingestion & Duplicate Cleanup Workflow

When `/api/v1/ingest` is called:
1. `IngestService` scans the directory for `.json` files.
2. For each file, the service:
   a. Calls `deleteFile("filename.json")` on `FaissClient`.
   b. The Python service receives `POST /delete` and removes all existing vector IDs associated with that filename.
   c. `IngestService` reads the file content, extracts text, and breaks it into overlapping chunks.
   d. Each chunk is embedded using the `EmbeddingService`.
   e. The chunk's text, index, filename, current timestamp (epoch seconds), and file modified timestamp are packaged into a metadata map and added using `faissClient.add()`.

### B. Time-based Query Workflow

When `/api/v1/query` is called:
1. `RagService` computes the query threshold timestamp: `minTimestamp = CurrentTime - (maxAgeMinutes * 60)`.
2. The user query is embedded.
3. `FaissClient.search` is invoked with the query embedding, `top_k`, and `minTimestamp`.
4. The Python service filters the index:
   * **ChromaDB**: Filters using a native query `where={"timestamp": {"$gte": minTimestamp}}`.
   * **FAISS**: Performs an expanded search and filters the returned candidate results by `timestamp` in-memory.
5. The matching chunks within the 15-minute window are formatted as context.
6. The model uses the retrieved context to answer the user query.

---

## 6. How to Run the Applications

### Prerequisites
* JDK 17+
* Python 3.9+ with packages listed in `requirement.txt` (including `faiss-cpu` or `chromadb`)

### Step 1: Start the Python Service
Navigate to the directory of the service you want to run (e.g. `faiss-service`) and start the FastAPI server:

```powershell
# Using the ChromaDB service
cd "c:\D Backup file\Code\faiss-service"
.venv\Scripts\activate
uvicorn main:app --port 8082 --host 127.0.0.1
```

### Step 2: Run the Spring Boot Application
Navigate to the `optionraag` directory and start the Java application:

```powershell
cd "c:\D Backup file\Code\optionraag"
./mvnw.cmd spring-boot:run
```
