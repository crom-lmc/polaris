package com.laimengchao.sso.ai.module.ai.support;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 中文/英文关键词切分与正文切片（轻量 RAG，不引入向量库）。 */
@Component
public class TextSupport {

    private static final Pattern CJK_WORD = Pattern.compile("[\\u4e00-\\u9fa5]{2,4}|[a-zA-Z0-9_]{2,}");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern BLANKS = Pattern.compile("[ \\t\\r\\f]+");
    /** 口语指令与虚词，避免「帮我/根据/生成」这类词把无关资料召回。 */
    private static final Set<String> STOP_WORDS = Set.of(
            "帮我", "请帮", "请问", "一下", "根据", "生成", "草稿", "填写", "需要",
            "哪些", "什么", "怎么", "如何", "是否", "可以", "这个", "那个", "我们",
            "你们", "给我", "我要", "我想", "麻烦", "谢谢", "你好", "您好", "关于",
            "以及", "或者", "但是", "因为", "所以", "并按", "带入", "自行", "提交",
            "成请", "假单", "单草", "成草", "天事", "的事",
            "是什么", "是什", "有哪", "有哪些", "什么内容"
    );

    /** 企业常用同义词/缩写：命中任一别名时扩展整组，改善口语提问召回。 */
    private static final List<List<String>> SYNONYM_GROUPS = List.of(
            List.of("年假", "年休假", "带薪年假", "休假", "假期"),
            List.of("报销", "费用报销", "报销单"),
            List.of("请假", "请假单", "休假"),
            List.of("加班", "加班单", "加班申请"),
            List.of("补卡", "补打卡", "漏打卡", "考勤补卡"),
            List.of("转正", "转正申请", "试用期转正"),
            List.of("会议室", "会议室预约", "会议室预定", "预定会议室"),
            List.of("采购", "采购申请", "申购", "采购计划"),
            List.of("合同", "合同台账", "采购合同", "销售合同"),
            List.of("付款", "付款申请", "付款计划"),
            List.of("资产", "固定资产", "资产卡片"),
            List.of("报废", "报废处置", "资产报废"),
            List.of("工单", "服务工单", "报修", "服务台"),
            List.of("社保", "社会保险"),
            List.of("公积金", "住房公积金"),
            List.of("工资", "薪资", "薪酬"),
            List.of("人事", "人力资源"),
            List.of("审批", "审批流程", "审批单"),
            List.of("出差", "出差申请", "差旅"),
            List.of("离职", "离职申请", "离职手续"),
            List.of("入职", "入职手续", "新员工"),
            List.of("员工手册", "行为规范", "管理制度")
    );

    /** 从文本提取去重的检索词（中文 2~4 字滑窗 + 英文数字词）。 */
    public Set<String> keywords(String text) {
        Set<String> out = new HashSet<>();
        if (text == null || text.isBlank()) {
            return out;
        }
        Matcher m = CJK_WORD.matcher(text);
        while (m.find()) {
            String token = m.group();
            if (token.matches("[\\u4e00-\\u9fa5]+")) {
                int len = token.length();
                for (int i = 0; i < len; i++) {
                    if (i + 2 <= len) out.add(token.substring(i, i + 2));
                    if (i + 3 <= len) out.add(token.substring(i, i + 3));
                    if (i + 4 <= len) out.add(token.substring(i, i + 4));
                }
            } else {
                // 跳过短数字（如「12」「26」），保留 19xx/20xx 年份用于区分同期资料
                if (!token.matches("\\d+") || token.matches("(19|20)\\d{2}")) {
                    out.add(token.toLowerCase(Locale.ROOT));
                }
            }
        }
        out.removeAll(STOP_WORDS);
        return out;
    }

    /** 在基础关键词上按同义词/缩写词典扩展，命中任一组别名时补入整组检索词。 */
    public Set<String> expandKeywords(String text, Set<String> base) {
        Set<String> out = new HashSet<>(base);
        if (text == null || text.isBlank()) {
            return out;
        }
        String q = text.toLowerCase(Locale.ROOT);
        for (List<String> group : SYNONYM_GROUPS) {
            for (String alias : group) {
                if (q.contains(alias.toLowerCase(Locale.ROOT))) {
                    out.addAll(group);
                    break;
                }
            }
        }
        out.removeAll(STOP_WORDS);
        return out;
    }

    /** 正文清理：去 HTML 标签、压缩空白，防止切片污染提示词。 */
    public String clean(String html) {
        if (html == null) {
            return "";
        }
        String s = HTML_TAG.matcher(html).replaceAll(" ");
        s = BLANKS.matcher(s).replaceAll(" ");
        return s.replace('　', ' ').replace("\n\n", "\n").trim();
    }

    /** 按字数切片，保留按页/章节语义的位置标签。 */
    public List<String> split(String content, int maxChars) {
        List<String> out = new ArrayList<>();
        if (content == null || content.isBlank()) {
            return out;
        }
        String text = clean(content);
        int size = Math.max(200, maxChars);
        for (int start = 0; start < text.length(); start += size) {
            int end = Math.min(text.length(), start + size);
            String part = text.substring(start, end).trim();
            if (!part.isEmpty()) {
                out.add(part);
            }
        }
        return out;
    }

    /** 关键词命中打分：标题权重 3 倍，正文命中按词数累加。 */
    public int score(Set<String> keywords, String title, String content) {
        if (keywords.isEmpty()) {
            return 0;
        }
        String t = title == null ? "" : title.toLowerCase(Locale.ROOT);
        String c = content == null ? "" : content.toLowerCase(Locale.ROOT);
        int score = 0;
        for (String kw : keywords) {
            String k = kw.toLowerCase(Locale.ROOT);
            if (t.contains(k)) score += 3;
            if (c.contains(k)) score += 1;
        }
        return score;
    }
}
