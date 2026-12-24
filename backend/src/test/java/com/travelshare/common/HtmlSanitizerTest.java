package com.travelshare.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * HtmlSanitizer 纯单元测试：不启动 Spring，不连库。
 */
class HtmlSanitizerTest {

    @Test
    void scriptIframeAndEventHandlersAreStripped() {
        String dirty = "<p onclick=\"steal()\">正文</p><script>alert(1)</script>"
                + "<iframe src=\"https://evil.example/x\"></iframe>"
                + "<img src=\"/uploads/202612/a.png\" onerror=\"alert(2)\" alt=\"图\">";

        String clean = HtmlSanitizer.sanitize(dirty);

        assertThat(clean)
                .doesNotContainIgnoringCase("script")
                .doesNotContainIgnoringCase("iframe")
                .doesNotContainIgnoringCase("onerror")
                .doesNotContainIgnoringCase("onclick")
                .contains("<p>正文</p>")
                .contains("src=\"/uploads/202612/a.png\"")
                .contains("alt=\"图\"");
    }

    @Test
    void javascriptAndDataUrlsAreRemoved() {
        String dirty = "<a href=\"javascript:alert(1)\">点我</a>"
                + "<img src=\"javascript:alert(2)\">"
                + "<img src=\"data:image/png;base64,AAAA\">";

        String clean = HtmlSanitizer.sanitize(dirty);

        assertThat(clean)
                .doesNotContainIgnoringCase("javascript:")
                .doesNotContainIgnoringCase("data:")
                .contains("点我");
    }

    @Test
    void safeFormattingTagsAndHttpLinksAreKept() {
        String html = "<h2>标题</h2><p><strong>粗</strong><em>斜</em><u>下</u><s>删</s></p>"
                + "<ul><li>一</li></ul><blockquote>引</blockquote>"
                + "<a href=\"https://example.com/a\" title=\"x\">链接</a>"
                + "<table><tr><td>格</td></tr></table>";

        String clean = HtmlSanitizer.sanitize(html);

        assertThat(clean).contains("<h2>标题</h2>", "<strong>粗</strong>", "<em>斜</em>", "<u>下</u>", "<s>删</s>",
                "<ul>", "<li>一</li>", "<blockquote>", "引",
                "href=\"https://example.com/a\"", "<table>", "<td>格</td>");
        assertThat(clean).doesNotContain("title=");
    }

    @Test
    void plainTextExtractionDropsTagNamesAndAttributes() {
        assertThat(HtmlSanitizer.extractPlainText("<span class=\"x\">hello</span>")).isEqualTo("hello");
        assertThat(HtmlSanitizer.extractPlainText("<p>第一段</p><p>第二段</p>")).isEqualTo("第一段 第二段");
        assertThat(HtmlSanitizer.extractPlainText(null)).isEmpty();
        assertThat(HtmlSanitizer.extractPlainText("")).isEmpty();
    }

    @Test
    void nullOrEmptyHtmlSanitizesToEmptyString() {
        assertThat(HtmlSanitizer.sanitize(null)).isEmpty();
        assertThat(HtmlSanitizer.sanitize("")).isEmpty();
    }
}