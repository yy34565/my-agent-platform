package com.example.myagent.service;

/**
 * 文档解析抽象：把 PDF / DOCX / TXT 等二进制文件抽取为纯文本。
 */
public interface DocumentParser {

    boolean supports(String filename);

    String parse(String filename, byte[] content);

    String supportedExtensions();
}
