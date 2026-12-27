package com.example.myagent.service;

import com.example.myagent.domain.AiKnowledge;
import com.example.myagent.domain.AiKnowledgeDocument;
import com.example.myagent.domain.AiKnowledgeSegment;

import java.util.List;
import java.util.Map;

/**
 * RAG 知识库服务：文档入库（切片 + 向量化）、相似度检索、索引重建
 */
public interface RagService {

    AiKnowledge createKnowledge(String name, String description);

    List<AiKnowledge> listKnowledge();

    AiKnowledgeDocument addDocument(Long knowledgeId, String name, String content);

    /** 上传真实文件：原件存 S3 对象存储，Tika 解析正文后切片入库 */
    AiKnowledgeDocument uploadDocument(Long knowledgeId, String name, String filename, byte[] content);

    /** 读取知识库文档原件 */
    byte[] downloadOriginal(Long documentId);

    /** 存储与解析链路状态 */
    Map<String, Object> storageStatus();

    List<AiKnowledgeDocument> listDocuments(Long knowledgeId);

    List<AiKnowledgeSegment> listSegments(Long documentId);

    List<SearchHit> search(Long knowledgeId, String query, Integer topK, Double similarityThreshold);

    boolean deleteDocument(Long documentId);

    int rebuildIndex();

    /** score 为向量库相似度分，rerankScore 为召回后重排分（未启用重排时与 score 相同） */
    record SearchHit(Long segmentId, Long documentId, String content, double score, double rerankScore) {
    }
}
