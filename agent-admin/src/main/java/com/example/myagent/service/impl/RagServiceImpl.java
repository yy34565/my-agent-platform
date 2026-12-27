package com.example.myagent.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.domain.AiKnowledge;
import com.example.myagent.domain.AiKnowledgeDocument;
import com.example.myagent.domain.AiKnowledgeSegment;
import com.example.myagent.mapper.AiKnowledgeDocumentMapper;
import com.example.myagent.mapper.AiKnowledgeMapper;
import com.example.myagent.mapper.AiKnowledgeSegmentMapper;
import com.example.myagent.service.DocumentParser;
import com.example.myagent.service.DocumentReranker;
import com.example.myagent.service.FileStorage;
import com.example.myagent.service.RagService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * RAG 轻量版实现：
 * 文档切片 → VectorStore（当前 SimpleVectorStore，背后由 Ollama bge-m3 向量化）→ MySQL 分段留痕
 * 检索时统一走 Spring AI VectorStore 接口，后续切换 Qdrant 只需替换 Bean，本类无需改动。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagServiceImpl implements RagService {

    private static final int DEFAULT_SEGMENT_MAX_TOKENS = 500;
    private static final double DEFAULT_SIMILARITY_THRESHOLD = 0.25;

    private final VectorStore vectorStore;
    private final FileStorage fileStorage;
    private final DocumentParser documentParser;
    private final DocumentReranker reranker;
    private final AiKnowledgeMapper knowledgeMapper;
    private final AiKnowledgeDocumentMapper documentMapper;
    private final AiKnowledgeSegmentMapper segmentMapper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public AiKnowledge createKnowledge(String name, String description) {
        if (!StringUtils.hasText(name)) {
            throw new ServiceException(400, "知识库名称不能为空");
        }
        AiKnowledge knowledge = new AiKnowledge();
        knowledge.setCode("KB_" + UUID.randomUUID().toString().substring(0, 8));
        knowledge.setName(name.trim());
        knowledge.setDescription(description);
        knowledge.setEmbeddingModel("bge-m3");
        knowledge.setTopK(4);
        knowledge.setSimilarityThreshold(DEFAULT_SIMILARITY_THRESHOLD);
        knowledge.setStatus(0);
        knowledge.setCreator("user");
        knowledgeMapper.insert(knowledge);
        return knowledge;
    }

    @Override
    public List<AiKnowledge> listKnowledge() {
        return knowledgeMapper.selectList(Wrappers.<AiKnowledge>lambdaQuery()
                .orderByDesc(AiKnowledge::getId));
    }

    @Override
    public AiKnowledgeDocument addDocument(Long knowledgeId, String name, String content) {
        return transactionTemplate.execute(status ->
                saveDocument(knowledgeId, name, content, "", "paragraph"));
    }

    @Override
    public AiKnowledgeDocument uploadDocument(Long knowledgeId, String name, String filename, byte[] bytes) {
        AiKnowledge knowledge = knowledgeMapper.selectById(knowledgeId);
        if (knowledge == null) {
            throw new ServiceException(404, "知识库不存在: " + knowledgeId);
        }
        if (bytes == null || bytes.length == 0) {
            throw new ServiceException(400, "请选择要上传的文件");
        }
        String originalName = StringUtils.hasText(filename) ? filename : "document.bin";
        if (!documentParser.supports(originalName)) {
            throw new ServiceException(400, "不支持的文件类型: " + originalName
                    + "，支持 " + documentParser.supportedExtensions());
        }

        String objectKey = null;
        try {
            objectKey = "kb/" + knowledgeId + "/doc_"
                    + UUID.randomUUID().toString().substring(0, 8) + "_" + sanitizeFilename(originalName);
            // 1) 原件上传 MinIO（S3 兼容）
            fileStorage.upload(objectKey, bytes, null);
            // 2) Tika 解析正文
            String content = documentParser.parse(originalName, bytes);
            // 3) 切片 + 向量化 + 分段落库；失败则由事务回滚数据库
            String docName = StringUtils.hasText(name) ? name.trim()
                    : originalName.replaceFirst("\\.[^.]+$", "");
            String finalObjectKey = objectKey;
            return transactionTemplate.execute(status ->
                    saveDocument(knowledgeId, docName, content, finalObjectKey, "tika"));
        } catch (Exception e) {
            if (objectKey != null) {
                fileStorage.delete(objectKey);
            }
            if (e instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException(500, "文件上传与解析失败: " + e.getMessage());
        }
    }

    @Override
    public byte[] downloadOriginal(Long documentId) {
        AiKnowledgeDocument document = documentMapper.selectById(documentId);
        if (document == null) {
            throw new ServiceException(404, "文档不存在: " + documentId);
        }
        if (!StringUtils.hasText(document.getUrl())) {
            throw new ServiceException(400, "该文档为粘贴录入，没有原始文件");
        }
        return fileStorage.download(document.getUrl());
    }

    @Override
    public Map<String, Object> storageStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("minioAvailable", fileStorage.available());
        status.put("storage", fileStorage.describe());
        status.put("supportedExtensions", documentParser.supportedExtensions());
        status.put("vectorStore", vectorStore.getClass().getSimpleName());
        status.put("reranker", reranker.describe());
        return status;
    }

    /** 切片 → 向量化 → MySQL 留痕（供粘贴录入与文件上传共用） */
    private AiKnowledgeDocument saveDocument(Long knowledgeId, String name, String content,
                                             String objectKey, String splitStrategy) {
        AiKnowledge knowledge = knowledgeMapper.selectById(knowledgeId);
        if (knowledge == null) {
            throw new ServiceException(404, "知识库不存在: " + knowledgeId);
        }
        if (!StringUtils.hasText(content)) {
            throw new ServiceException(400, "文档内容不能为空");
        }

        AiKnowledgeDocument document = new AiKnowledgeDocument();
        document.setCode("DOC_" + UUID.randomUUID().toString().substring(0, 8));
        document.setKnowledgeId(knowledgeId);
        document.setName(StringUtils.hasText(name) ? name.trim() : "未命名文档");
        document.setUrl(objectKey == null ? "" : objectKey);
        document.setContent(content);
        document.setContentLength(content.length());
        document.setTokens(content.length());
        document.setSegmentMaxTokens(DEFAULT_SEGMENT_MAX_TOKENS);
        document.setSplitStrategy(splitStrategy);
        document.setRetrievalCount(0);
        document.setStatus(0);
        document.setCreator("user");
        documentMapper.insert(document);

        List<String> chunks = splitContent(content, DEFAULT_SEGMENT_MAX_TOKENS);
        List<Document> vectorDocuments = new ArrayList<>(chunks.size());
        for (String chunk : chunks) {
            String vectorId = UUID.randomUUID().toString();
            AiKnowledgeSegment segment = new AiKnowledgeSegment();
            segment.setKnowledgeId(knowledgeId);
            segment.setDocumentId(document.getId());
            segment.setContent(chunk);
            segment.setContentLength(chunk.length());
            segment.setTokens(chunk.length());
            segment.setVectorId(vectorId);
            segment.setRetrievalCount(0);
            segment.setStatus(0);
            segment.setCreator("user");
            segmentMapper.insert(segment);

            vectorDocuments.add(Document.builder()
                    .id(vectorId)
                    .text(chunk)
                    .metadata("knowledge_id", String.valueOf(knowledgeId))
                    .metadata("document_id", String.valueOf(document.getId()))
                    .metadata("segment_id", String.valueOf(segment.getId()))
                    .build());
        }

        // 同步阻塞调用：Controller 层已切换到 boundedElastic 线程；失败时事务回滚数据库记录
        vectorStore.add(vectorDocuments);
        log.info("RAG 文档入库成功: documentId={}, knowledgeId={}, segments={}, storage={}",
                document.getId(), knowledgeId, chunks.size(), objectKey);
        return document;
    }

    @Override
    public List<AiKnowledgeDocument> listDocuments(Long knowledgeId) {
        return documentMapper.selectList(Wrappers.<AiKnowledgeDocument>lambdaQuery()
                .eq(knowledgeId != null, AiKnowledgeDocument::getKnowledgeId, knowledgeId)
                .orderByDesc(AiKnowledgeDocument::getId));
    }

    @Override
    public List<AiKnowledgeSegment> listSegments(Long documentId) {
        return segmentMapper.selectList(Wrappers.<AiKnowledgeSegment>lambdaQuery()
                .eq(AiKnowledgeSegment::getDocumentId, documentId)
                .orderByAsc(AiKnowledgeSegment::getId));
    }

    @Override
    public List<SearchHit> search(Long knowledgeId, String query, Integer topK, Double similarityThreshold) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        AiKnowledge knowledge = knowledgeId != null ? knowledgeMapper.selectById(knowledgeId) : null;
        int limit = topK != null && topK > 0 ? topK : (knowledge != null && knowledge.getTopK() != null ? knowledge.getTopK() : 4);
        double threshold = similarityThreshold != null ? similarityThreshold
                : (knowledge != null && knowledge.getSimilarityThreshold() != null
                        ? knowledge.getSimilarityThreshold() : DEFAULT_SIMILARITY_THRESHOLD);

        // 多知识库原生过滤：下推到 Qdrant payload（knowledge_id）在向量层面精确隔离，
        // 不再“多取 topK*3 再内存过滤”，避免跨库候选挤占配额导致召回不足
        SearchRequest.Builder request = SearchRequest.builder()
                .query(query)
                .topK(limit)
                .similarityThreshold(threshold);
        if (knowledgeId != null) {
            Filter.Expression filter = new FilterExpressionBuilder()
                    .eq("knowledge_id", String.valueOf(knowledgeId))
                    .build();
            request.filterExpression(filter);
        }
        List<Document> candidates = vectorStore.similaritySearch(request.build());

        List<SearchHit> hits = new ArrayList<>();
        for (Document doc : candidates) {
            if (knowledgeId != null && !Objects.equals(String.valueOf(knowledgeId),
                    doc.getMetadata().get("knowledge_id"))) {
                continue;
            }
            Long segmentId = parseLong(doc.getMetadata().get("segment_id"));
            Long documentId = parseLong(doc.getMetadata().get("document_id"));
            double score = doc.getScore() != null ? doc.getScore() : 0D;
            hits.add(new SearchHit(segmentId, documentId, doc.getText(), score, score));
        }
        // 召回后二次精排：向量库负责找得到，重排器负责排得准
        return reranker.rerank(query, hits, limit);
    }

    @Override
    public boolean deleteDocument(Long documentId) {
        AiKnowledgeDocument document = documentMapper.selectById(documentId);
        if (document == null) {
            return false;
        }
        List<AiKnowledgeSegment> segments = listSegments(documentId);
        List<String> vectorIds = segments.stream()
                .map(AiKnowledgeSegment::getVectorId)
                .filter(StringUtils::hasText)
                .toList();
        if (!vectorIds.isEmpty()) {
            vectorStore.delete(vectorIds);
        }
        transactionTemplate.executeWithoutResult(status -> {
            segmentMapper.delete(Wrappers.<AiKnowledgeSegment>lambdaQuery()
                    .eq(AiKnowledgeSegment::getDocumentId, documentId));
            documentMapper.deleteById(documentId);
        });
        if (StringUtils.hasText(document.getUrl())) {
            fileStorage.delete(document.getUrl());
        }
        return true;
    }

    /** 内存向量库重启后从 MySQL 分段重建索引 */
    @Override
    public int rebuildIndex() {
        List<AiKnowledgeSegment> segments = segmentMapper.selectList(null);
        if (segments.isEmpty()) {
            return 0;
        }
        List<Document> docs = segments.stream()
                .filter(s -> StringUtils.hasText(s.getContent()))
                .map(s -> Document.builder()
                        .id(StringUtils.hasText(s.getVectorId()) ? s.getVectorId() : UUID.randomUUID().toString())
                        .text(s.getContent())
                        .metadata("knowledge_id", String.valueOf(s.getKnowledgeId()))
                        .metadata("document_id", String.valueOf(s.getDocumentId()))
                        .metadata("segment_id", String.valueOf(s.getId()))
                        .build())
                .toList();
        vectorStore.add(docs);
        log.info("RAG 向量索引重建完成，共 {} 条分段", docs.size());
        return docs.size();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void rebuildIndexOnStartup() {
        try {
            rebuildIndex();
        } catch (Exception e) {
            log.warn("RAG 启动重建向量索引失败（Ollama 可能未启动）: {}", e.getMessage());
        }
    }

    /** 按段落优先切片，超长段落按字符硬切 */
    private List<String> splitContent(String content, int maxChars) {
        List<String> chunks = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        for (String paragraph : content.split("\\n\\s*\\n")) {
            String p = paragraph.trim();
            if (p.isEmpty()) {
                continue;
            }
            if (buffer.length() > 0 && buffer.length() + p.length() > maxChars) {
                chunks.add(buffer.toString().trim());
                buffer.setLength(0);
            }
            if (p.length() > maxChars) {
                for (int i = 0; i < p.length(); i += maxChars) {
                    chunks.add(p.substring(i, Math.min(i + maxChars, p.length())));
                }
            } else {
                if (buffer.length() > 0) {
                    buffer.append("\n\n");
                }
                buffer.append(p);
            }
        }
        if (buffer.length() > 0) {
            chunks.add(buffer.toString().trim());
        }
        return chunks;
    }

    /** 过滤文件名中的路径与危险字符，避免构造非法对象 key */
    private String sanitizeFilename(String filename) {
        String clean = filename.replace('\\', '/');
        clean = clean.substring(clean.lastIndexOf('/') + 1);
        clean = clean.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        return clean.length() > 80 ? clean.substring(clean.length() - 80) : clean;
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
