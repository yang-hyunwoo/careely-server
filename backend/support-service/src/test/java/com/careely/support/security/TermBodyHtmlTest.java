package com.careely.support.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 약관 본문 정제 시 보존할 서식과 허용하지 않는 요소를 검증한다. */
class TermBodyHtmlTest {

    @Test
    void preservesTermsFormattingAndSafeLinks() {
        String html = """
                <h2>이용약관</h2><p><strong>필수</strong><u>밑줄</u><mark>강조</mark></p>
                <ol start="2"><li>항목</li></ol><table><tr><td colspan="2">표</td></tr></table>
                <a href="https://example.com">안내</a><a href="mailto:help@example.com">문의</a>
                """;

        assertThat(TermBodyHtml.sanitize(html))
                .contains("<h2>이용약관</h2>", "<strong>필수</strong>", "<u>밑줄</u>", "<mark>강조</mark>",
                        "<ol start=\"2\">", "<td colspan=\"2\">표</td>",
                        "href=\"https://example.com\"", "href=\"mailto:help@example.com\"");
    }

    @Test
    void stripsExecutableElementsUnsafeUrlsAndAttributes() {
        String html = """
                <p onclick="ignored()" style="color:red">약관</p>
                <script>ignored()</script><iframe src="https://example.com"></iframe>
                <img src="https://example.com/image.png">
                <a href="javascript:ignored()">링크</a><a href="data:text/plain,ignored">다른 링크</a>
                """;

        assertThat(TermBodyHtml.sanitize(html)).contains("<p>약관</p>", "링크")
                .doesNotContain("onclick", "style=", "<script", "<iframe", "<img", "javascript:", "data:", "ignored");
    }

    @Test
    void normalizesMarkupWithoutVisibleTextToEmpty() {
        assertThat(TermBodyHtml.sanitize("<p>&nbsp;<br></p><script>ignored()</script>")).isEmpty();
    }
}
