package com.example.myagent.service;

import com.example.myagent.domain.AiKnowledge;
import com.example.myagent.domain.AiKnowledgeDocument;
import com.example.myagent.domain.AiKnowledgeSegment;

import java.util.List;

/**
 * RAG 知识库服务：文档入库（切片 + 向量化）、相似度检索、索引重建
 */
public interface RagService {

    AiKnowledge createKnowledge(String name, String description);

    List<AiKnowledge> listKnowledge();

    AiKnowledgeDocument addDocument(Long knowledgeId, String name, String content);

    List<AiKnowledgeDocument> listDocuments(Long knowledgeId);

    List<AiKnowledgeSegment> listSegments(Long documentId);

    List<SearchHit> search(Long knowledgeId, String query, Integer topK, Double similarityThreshold);

    boolean deleteDocument(Long documentId);

    int rebuildIndex();

    record SearchHit(Long segmentId, Long documentId, String content, double score) {
    }
}
