package com.example.myagent.service;

import java.util.List;

/**
 * 召回后重排器（Reranker）。
 * 向量检索负责“找得到”（高召回），重排负责“排得准”（高精确率）。
 * 接口化后可在不改变 RagServiceImpl 的前提下替换为 Cross-Encoder（如 bge-reranker-v2-m3）
 * 或云端 Rerank API。
 */
public interface DocumentReranker {

    /** 对向量召回的候选片段重排，返回不超过 limit 条的有序结果 */
    List<RagService.SearchHit> rerank(String query, List<RagService.SearchHit> candidates, int limit);

    /** 供 /api/rag/storage/status 展示当前重排策略 */
    String describe();
}
