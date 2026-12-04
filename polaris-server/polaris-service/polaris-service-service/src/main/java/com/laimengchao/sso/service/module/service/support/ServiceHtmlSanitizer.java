package com.laimengchao.sso.service.module.service.support;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 服务台富文本后端白名单清洗。
 *
 * <p>前端 utils/html.ts 已有一层清洗，但直接调 API 可以绕过；description / NOTE 落库前再清洗一次，
 * 防止 <script>、onerror、javascript: 等 payload 进入库后在通知/导出/其它端渲染时触发存储型 XSS。
 * 不引入第三方依赖，按白名单保留 wangEditor 常用标签，只放行 img 的 src 与 a 的 href。
 */
public final class ServiceHtmlSanitizer {

    private static final Set<String> ALLOWED_TAGS = Set.of(
            "p", "br", "strong", "b", "em", "i", "u", "s", "span", "div",
            "ul", "ol", "li", "blockquote", "code", "pre",
            "h1", "h2", "h3", "h4", "h5", "h6", "img", "a");

    private static final Pattern SCRIPT_BLOCK = Pattern.compile("(?is)<script\\b[^>]*>.*?</script\\s*>");
    private static final Pattern STYLE_BLOCK = Pattern.compile("(?is)<style\\b[^>]*>.*?</style\\s*>");
    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern TAG = Pattern.compile("(?is)<(/?)([a-z0-9]+)([^>]*)>");
    private static final Pattern ON_ATTR = Pattern.compile(
            "(?is)\\bon[a-z]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)");
    private static final Pattern SRC_ATTR = Pattern.compile(
            "(?is)\\bsrc\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final Pattern HREF_ATTR = Pattern.compile(
            "(?is)\\bhref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");

    private ServiceHtmlSanitizer() {
    }

    public static String clean(String html) {
        if (html == null || html.isBlank()) return "";
        String value = SCRIPT_BLOCK.matcher(html).replaceAll("");
        value = STYLE_BLOCK.matcher(value).replaceAll("");
        value = COMMENT.matcher(value).replaceAll("");
        Matcher tags = TAG.matcher(value);
        StringBuffer out = new StringBuffer();
        while (tags.find()) {
            String tag = tags.group(2).toLowerCase(Locale.ROOT);
            if (!ALLOWED_TAGS.contains(tag)) {
                tags.appendReplacement(out, "");
                continue;
            }
            if (!tags.group(1).isEmpty()) {
                tags.appendReplacement(out, Matcher.quoteReplacement("</" + tag + ">"));
                continue;
            }
            tags.appendReplacement(out, Matcher.quoteReplacement("<" + tag + safeAttrs(tag, tags.group(3)) + ">"));
        }
        tags.appendTail(out);
        return out.toString();
    }

    private static String safeAttrs(String tag, String attrs) {
        if (attrs == null || attrs.isBlank()) return "";
        String cleaned = ON_ATTR.matcher(attrs).replaceAll("");
        if ("img".equals(tag)) {
            String src = extract(SRC_ATTR, cleaned);
            return safeUrl(src, true) ? " src=\"" + escapeAttr(src) + "\"" : "";
        }
        if ("a".equals(tag)) {
            String href = extract(HREF_ATTR, cleaned);
            return safeUrl(href, false) ? " href=\"" + escapeAttr(href) + "\"" : "";
        }
        return "";
    }

    private static String extract(Pattern pattern, String value) {
        Matcher m = pattern.matcher(value);
        if (!m.find()) return "";
        for (int i = 1; i <= 3; i++) {
            if (m.group(i) != null) return m.group(i).trim();
        }
        return "";
    }

    private static boolean safeUrl(String url, boolean allowDataImage) {
        if (url == null || url.isBlank()) return false;
        String lower = url.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("/")) return true;
        return allowDataImage && lower.startsWith("data:image/");
    }

    private static String escapeAttr(String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;")
                .replace("<", "&lt;").replace(">", "&gt;");
    }
}
