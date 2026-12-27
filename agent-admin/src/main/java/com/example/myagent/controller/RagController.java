package com.example.myagent.controller;

import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.domain.AiKnowledge;
import com.example.myagent.domain.AiKnowledgeDocument;
import com.example.myagent.domain.AiKnowledgeSegment;
import com.example.myagent.service.RagService;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * RAG 知识库入口：Embedding 自检、知识库与文档管理、相似度检索
 */
@RestController
@RequestMapping("/api/rag")
public class RagController {

    private final EmbeddingModel embeddingModel;
    private final VectorStore vectorStore;
    private final RagService ragService;

    public RagController(EmbeddingModel embeddingModel, VectorStore vectorStore, RagService ragService) {
        this.embeddingModel = embeddingModel;
        this.vectorStore = vectorStore;
        this.ragService = ragService;
    }

    /** 验证 Embedding 模型与内存向量库是否可用 */
    @GetMapping("/embedding-test")
    public Mono<CommonResult<Map<String, Object>>> embeddingTest(
            @RequestParam(defaultValue = "测试 RAG 向量化") String text) {
        return bounded(() -> {
            float[] vector = embeddingModel.embed(text);
            return CommonResult.success(Map.<String, Object>of(
                    "ok", true,
                    "dimension", vector.length,
                    "sample", Arrays.copyOf(vector, Math.min(5, vector.length)),
                    "vectorStore", vectorStore.getClass().getSimpleName()
            ));
        });
    }

    @GetMapping("/knowledge")
    public Mono<CommonResult<List<AiKnowledge>>> listKnowledge() {
        return bounded(() -> CommonResult.success(ragService.listKnowledge()));
    }

    @PostMapping("/knowledge")
    public Mono<CommonResult<AiKnowledge>> createKnowledge(
            @RequestParam String name,
            @RequestParam(required = false) String description) {
        return bounded(() -> CommonResult.success(ragService.createKnowledge(name, description)));
    }

    @GetMapping("/documents")
    public Mono<CommonResult<List<AiKnowledgeDocument>>> listDocuments(
            @RequestParam(required = false) Long knowledgeId) {
        return bounded(() -> CommonResult.success(ragService.listDocuments(knowledgeId)));
    }

    /** 文档入库：保存文档 → 切片 → Ollama 向量化 → 写入 VectorStore 与分段表 */
    @PostMapping("/documents")
    public Mono<CommonResult<AiKnowledgeDocument>> addDocument(@RequestBody DocumentAddRequest request) {
        return bounded(() -> CommonResult.success(
                ragService.addDocument(request.knowledgeId(), request.name(), request.content())));
    }

    /** 真实文件上传：原件存 MinIO → Tika 解析 → 切片向量化 */
    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<CommonResult<AiKnowledgeDocument>> uploadDocument(
            @RequestPart("knowledgeId") String knowledgeId,
            @RequestPart(value = "name", required = false) String name,
            @RequestPart("file") FilePart file) {
        return DataBufferUtils.join(file.content()).flatMap(buffer -> {
            byte[] bytes = new byte[buffer.readableByteCount()];
            buffer.read(bytes);
            DataBufferUtils.release(buffer);
            return bounded(() -> CommonResult.success(
                    ragService.uploadDocument(Long.valueOf(knowledgeId), name, file.filename(), bytes)));
        });
    }

    /** 下载原始文件（从 MinIO 读出） */
    @GetMapping("/documents/{id}/download")
    public Mono<ResponseEntity<byte[]>> downloadOriginal(@PathVariable Long id) {
        return bounded(() -> {
            AiKnowledgeDocument document = ragService.listDocuments(null).stream()
                    .filter(d -> id.equals(d.getId()))
                    .findFirst()
                    .orElse(null);
            String filename = document == null ? "document" : document.getName();
            byte[] bytes = ragService.downloadOriginal(id);
            String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(bytes);
        });
    }

    /** 存储与解析链路状态：MinIO 是否在线、支持格式、向量库类型 */
    @GetMapping("/storage/status")
    public Mono<CommonResult<Map<String, Object>>> storageStatus() {
        return bounded(() -> CommonResult.success(ragService.storageStatus()));
    }

    @GetMapping("/documents/{id}/segments")
    public Mono<CommonResult<List<AiKnowledgeSegment>>> listSegments(@PathVariable Long id) {
        return bounded(() -> CommonResult.success(ragService.listSegments(id)));
    }

    @DeleteMapping("/documents/{id}")
    public Mono<CommonResult<Boolean>> deleteDocument(@PathVariable Long id) {
        return bounded(() -> CommonResult.success(ragService.deleteDocument(id)));
    }

    /** 相似度检索：返回 Top-K 知识片段及分数，供对话注入上下文 */
    @GetMapping("/search")
    public Mono<CommonResult<List<RagService.SearchHit>>> search(
            @RequestParam(required = false) Long knowledgeId,
            @RequestParam String query,
            @RequestParam(required = false) Integer topK,
            @RequestParam(required = false) Double similarityThreshold) {
        return bounded(() -> CommonResult.success(
                ragService.search(knowledgeId, query, topK, similarityThreshold)));
    }

    @PostMapping("/rebuild")
    public Mono<CommonResult<Integer>> rebuild() {
        return bounded(() -> CommonResult.success(ragService.rebuildIndex()));
    }

    private <T> Mono<T> bounded(java.util.function.Supplier<T> supplier) {
        return Mono.fromSupplier(supplier).subscribeOn(Schedulers.boundedElastic());
    }

    public record DocumentAddRequest(Long knowledgeId, String name, String content) {
    }
}
