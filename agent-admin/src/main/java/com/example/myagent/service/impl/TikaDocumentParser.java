package com.example.myagent.service.impl;

import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.service.DocumentParser;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.Set;

/**
 * 基于 Apache Tika 的通用文档解析器：
 * 依赖 tika-parsers-standard-package 自动识别 PDF / DOCX / XLSX / HTML / TXT 等格式。
 */
@Component
public class TikaDocumentParser implements DocumentParser {

    private static final Set<String> EXTENSIONS = Set.of(
            "txt", "md", "markdown", "pdf", "doc", "docx", "rtf", "html", "htm", "csv", "json", "xml"
    );
    private static final int MAX_TEXT_CHARS = 2_000_000;

    private final Tika tika = new Tika();

    @Override
    public boolean supports(String filename) {
        return extensionOf(filename) != null && EXTENSIONS.contains(extensionOf(filename));
    }

    @Override
    public String parse(String filename, byte[] content) {
        if (!supports(filename)) {
            throw new ServiceException(400, "不支持的文件类型: " + filename
                    + "，支持 " + supportedExtensions());
        }
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        try {
            String text = tika.parseToString(new ByteArrayInputStream(content), metadata, MAX_TEXT_CHARS);
            if (text == null || text.isBlank()) {
                throw new ServiceException(400, "未能从文件中解析出文本内容（可能是扫描版 PDF 或加密文件）: " + filename);
            }
            return text.trim();
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new ServiceException(500, "文档解析失败: " + filename + "，原因: " + e.getMessage());
        }
    }

    @Override
    public String supportedExtensions() {
        return ".pdf, .docx, .doc, .txt, .md, .rtf, .html, .csv, .json, .xml";
    }

    private String extensionOf(String filename) {
        if (filename == null) {
            return null;
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 || dot == filename.length() - 1
                ? null : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
