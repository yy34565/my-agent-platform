package com.example.myagent.websearch.dto;

import lombok.Data;

import java.util.List;

/**
 * 联网搜索响应 DTO（消息表中以 JSON 形式保存网页列表）
 */
@Data
public class AiWebSearchResponse {

    private Long total;
    private List<WebPage> lists;

    @Data
    public static class WebPage {
        private String name;
        private String icon;
        private String title;
        private String url;
        private String snippet;
        private String summary;
    }
}
