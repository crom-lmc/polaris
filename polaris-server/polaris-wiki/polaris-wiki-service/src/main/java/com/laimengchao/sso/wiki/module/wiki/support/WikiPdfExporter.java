package com.laimengchao.sso.wiki.module.wiki.support;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 富文本/Markdown 正文下载：套 A4 版式后渲染 PDF，内置黑体避免中文乱码。
 * 不依赖浏览器打印；Markdown 在后端做轻量转换，与前端预览口径保持常用语法一致。
 */
@Slf4j
@Component
public class WikiPdfExporter {

    private static final String FONT_PATH = "fonts/simhei.ttf";
    private static final String FONT_NAME = "SimHei";
    private static final Pattern BLOCKED_TAG = Pattern.compile(
            "<(script|style|iframe|object|embed|link|meta|form|input|button)\\b[^>]*>.*?</\\1>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ON_ATTR = Pattern.compile(
            "\\son[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern JS_URL = Pattern.compile(
            "(href|src)\\s*=\\s*(\"javascript:[^\"]*\"|'javascript:[^']*')", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final Pattern UL_ITEM = Pattern.compile("^[-*]\\s+(.*)$");
    private static final Pattern OL_ITEM = Pattern.compile("^\\d+\\.\\s+(.*)$");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\(([^\\)]+)\\)");

    private static volatile File fontFile;

    public byte[] export(String title, String contentType, String rawContent) {
        String body = "MARKDOWN".equalsIgnoreCase(contentType)
                ? markdownToHtml(rawContent) : sanitizeHtml(rawContent);
        String html = wrap(title, body);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(html, null);
            builder.useFont(fontFile(), FONT_NAME);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (Exception e) {
            log.warn("知识正文转 PDF 失败 title={}：{}", title, e.getMessage());
            throw new IllegalStateException("正文转 PDF 失败，请稍后重试", e);
        }
    }

    /** 字体随 jar 发布，首次使用时释放到临时文件供 openhtmltopdf 嵌入。 */
    private File fontFile() throws Exception {
        File cached = fontFile;
        if (cached != null && cached.exists()) return cached;
        synchronized (WikiPdfExporter.class) {
            if (fontFile == null || !fontFile.exists()) {
                File tmp = File.createTempFile("wiki-pdf-font-", ".ttf");
                try (InputStream in = new ClassPathResource(FONT_PATH).getInputStream()) {
                    Files.copy(in, tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                tmp.deleteOnExit();
                fontFile = tmp;
            }
            return fontFile;
        }
    }

    private String wrap(String title, String body) {
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"/><style>"
                + "@page { size: A4; margin: 18mm 16mm; }"
                + "html,body { font-family: SimHei, sans-serif; font-size: 11pt; line-height: 1.7; color: #1f2329; }"
                + "h1 { font-size: 20pt; text-align: center; margin: 0 0 8px; }"
                + "h2 { font-size: 16pt; margin: 18px 0 8px; } h3 { font-size: 14pt; margin: 14px 0 6px; }"
                + "h4,h5,h6 { font-size: 12pt; margin: 12px 0 6px; }"
                + "p { margin: 6px 0; } blockquote { border-left: 3px solid #ccc; padding-left: 10px; color: #555; }"
                + "pre { background: #f5f6f8; padding: 8px 10px; white-space: pre-wrap; word-break: break-all; }"
                + "code { font-family: monospace; }"
                + "table { border-collapse: collapse; width: 100%; margin: 8px 0; }"
                + "th,td { border: 1px solid #d0d3d8; padding: 4px 8px; vertical-align: top; }"
                + "img { max-width: 100%; } a { color: #2f54eb; text-decoration: none; }"
                + ".wiki-pdf-meta { color: #777; font-size: 9pt; text-align: center; border-bottom: 1px solid #ddd;"
                + " padding-bottom: 8px; margin-bottom: 14px; }"
                + "</style></head><body><h1>" + esc(title) + "</h1>"
                + "<div class=\"wiki-pdf-meta\">北极星卷 · 知识库</div>"
                + (body == null ? "" : body) + "</body></html>";
    }

    /** 富文本清洗：仅保留展示标签，去掉脚本/事件与 javascript: 链接。 */
    private String sanitizeHtml(String html) {
        if (html == null || html.isBlank()) return "";
        String s = BLOCKED_TAG.matcher(html).replaceAll("");
        s = ON_ATTR.matcher(s).replaceAll("");
        return JS_URL.matcher(s).replaceAll("");
    }

    private String markdownToHtml(String md) {
        if (md == null || md.isBlank()) return "";
        StringBuilder out = new StringBuilder();
        String listType = null;
        boolean inCode = false;
        for (String line : md.replace("\r\n", "\n").split("\n")) {
            if (line.startsWith("```")) {
                if (inCode) { out.append("</pre>"); inCode = false; }
                else { closeList(out, listType); listType = null; out.append("<pre>"); inCode = true; }
                continue;
            }
            if (inCode) { out.append(esc(line)).append('\n'); continue; }
            String t = line.trim();
            if (t.isEmpty()) { closeList(out, listType); listType = null; continue; }
            Matcher h = HEADING.matcher(t);
            if (h.matches()) {
                closeList(out, listType); listType = null;
                int level = Math.min(h.group(1).length() + 1, 6);
                out.append("<h").append(level).append('>').append(inline(h.group(2)))
                        .append("</h").append(level).append('>');
                continue;
            }
            if (t.startsWith("> ")) {
                closeList(out, listType); listType = null;
                out.append("<blockquote>").append(inline(t.substring(2))).append("</blockquote>");
                continue;
            }
            Matcher ul = UL_ITEM.matcher(t);
            if (ul.matches()) {
                if (!"ul".equals(listType)) { closeList(out, listType); out.append("<ul>"); listType = "ul"; }
                out.append("<li>").append(inline(ul.group(1))).append("</li>");
                continue;
            }
            Matcher ol = OL_ITEM.matcher(t);
            if (ol.matches()) {
                if (!"ol".equals(listType)) { closeList(out, listType); out.append("<ol>"); listType = "ol"; }
                out.append("<li>").append(inline(ol.group(1))).append("</li>");
                continue;
            }
            closeList(out, listType); listType = null;
            out.append("<p>").append(inline(t)).append("</p>");
        }
        if (inCode) out.append("</pre>");
        closeList(out, listType);
        return out.toString();
    }

    private void closeList(StringBuilder out, String listType) {
        if (listType != null) out.append("</").append(listType).append('>');
    }

    private String inline(String src) {
        String s = esc(src)
                .replaceAll("`([^`]+)`", "<code>$1</code>")
                .replaceAll("\\*\\*([^*]+)\\*\\*", "<strong>$1</strong>")
                .replaceAll("(?<!\\*)\\*([^*]+)\\*(?!\\*)", "<em>$1</em>");
        Matcher m = LINK.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String url = m.group(2);
            if (!url.matches("(?i)^(https?://|/|#).*")) {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1)));
                continue;
            }
            m.appendReplacement(sb, "<a href=\"" + Matcher.quoteReplacement(url) + "\">"
                    + Matcher.quoteReplacement(m.group(1)) + "</a>");
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String esc(String s) {
        return (s == null ? "" : s)
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
