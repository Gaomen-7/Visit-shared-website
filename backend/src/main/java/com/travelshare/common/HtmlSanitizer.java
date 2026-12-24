package com.travelshare.common;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/**
 * 富文本清洗：白名单过滤 XSS + 抽取纯文本副本（GDD FR-ART-01 / §6.2 content_text）。
 *
 * <p>入库前先 {@link #sanitize(String)} 过滤危险标签与事件属性，再 {@link #extractPlainText(String)}
 * 抽出纯文本写入 article.content_text，供关键词搜索使用（搜正文标签名不应误中）。
 */
public final class HtmlSanitizer {

    /**
     * 仅用于协议校验的虚拟基址：把 {@code /uploads/...} 这类相对路径解析成 http 以便通过白名单协议检查，
     * 配合 {@code preserveRelativeLinks(true)} 输出仍保留原相对路径，不改变存储形态。
     */
    private static final String BASE_URI = "http://localhost";

    private static final Safelist SAFELIST = buildSafelist();

    private HtmlSanitizer() {
    }

    private static Safelist buildSafelist() {
        return new Safelist()
                .addTags("p", "br", "h1", "h2", "h3", "h4", "h5", "h6",
                        "ul", "ol", "li", "blockquote",
                        "strong", "em", "u", "s", "span",
                        "a", "img", "table", "tr", "td", "th")
                .addAttributes("img", "src", "alt")
                .addAttributes("a", "href")
                .addProtocols("img", "src", "http", "https")
                .addProtocols("a", "href", "http", "https")
                .preserveRelativeLinks(true);
    }

    /**
     * 白名单过滤富文本。未列入白名单的标签（script / iframe 等）与其内容一并丢弃，
     * 未列入白名单的属性（onerror / onclick / style 等）一并丢弃。null 或空串返回空串。
     */
    public static String sanitize(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        return Jsoup.clean(html, BASE_URI, SAFELIST);
    }

    /**
     * 抽取纯文本：{@code <span class="x">hello</span>} 只留 {@code hello}，不含任何标签名与属性。
     * null 输入返回空串。
     */
    public static String extractPlainText(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        return Jsoup.parse(html).text();
    }
}