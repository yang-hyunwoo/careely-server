package com.careely.support.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

    @ParameterizedTest
    @ValueSource(strings = {"center", "right", "justify"})
    void preservesOnlyApprovedAlignmentAndGeneratesSafeTextStyle(String alignment) {
        String html = """
                <p data-align="%1$s" style="color:red">약관</p>
                <h1 data-align="%1$s">제목</h1><h2 data-align="%1$s">제목</h2>
                <h3 data-align="%1$s">제목</h3><h4 data-align="%1$s">제목</h4>
                <h5 data-align="%1$s">제목</h5><h6 data-align="%1$s">제목</h6>
                """.formatted(alignment);
        String sanitized = TermBodyHtml.sanitize(html);
        String attributes = " data-align=\"" + alignment + "\" style=\"text-align: " + alignment + "\"";
        assertThat(sanitized).contains("<p" + attributes + ">약관").doesNotContain("color:red");
        for (int heading = 1; heading <= 6; heading++) {
            assertThat(sanitized).contains("<h" + heading + attributes + ">제목");
        }
        assertThat(TermBodyHtml.sanitize(sanitized)).isEqualTo(sanitized);
    }

    @Test
    void stripsArbitraryAlignmentsAndDoesNotIntroduceImagesOrVideo() {
        String html = """
                <p data-align="left">약관</p>
                <h2 data-align="center; color:red" style="text-align: center">제목</h2>
                <span data-align="right">본문</span>
                <iframe src="https://www.youtube-nocookie.com/embed/Ab12_cd-Ef3" data-align="right"></iframe>
                <img src="https://example.com/image.png">
                """;
        assertThat(TermBodyHtml.sanitize(html)).contains("<p>약관</p>", "<h2>제목</h2>", "<span>본문</span>")
                .doesNotContain("data-align", "style", "<iframe", "<img");
    }

    @Test
    void normalizesMarkupWithoutVisibleTextToEmpty() {
        assertThat(TermBodyHtml.sanitize("<p>&nbsp;<br></p><script>ignored()</script>")).isEmpty();
        assertThat(TermBodyHtml.isEmptyEditorMarkup("<p data-align=\"center\"><br></p>")).isTrue();
    }
}
