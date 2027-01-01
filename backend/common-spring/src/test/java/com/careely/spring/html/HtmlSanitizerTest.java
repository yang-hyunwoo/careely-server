package com.careely.spring.html;

import static org.assertj.core.api.Assertions.assertThat;

import org.jsoup.safety.Safelist;
import org.junit.jupiter.api.Test;

/**
 * 허용된 서식과 링크만 정제 결과에 남는지 확인한다.
 */
class HtmlSanitizerTest {

    @Test
    void preservesAllowedFormattingAndRemovesUnsafeMarkup() {
        Safelist safelist = new Safelist()
            .addTags("p", "strong", "a")
            .addAttributes("a", "href")
            .addProtocols("a", "href", "https");
        String html = "<p onclick=\"blocked()\"><strong>약관</strong>"
            + "<a href=\"https://example.com\">문서</a>"
            + "<a href=\"javascript:void(0)\">링크</a><script>blocked()</script></p>";

        assertThat(HtmlSanitizer.sanitize(html, safelist))
            .isEqualTo("<p><strong>약관</strong><a href=\"https://example.com\">문서</a><a>링크</a></p>");
    }

    @Test
    void appliesTheCallersAllowlist() {
        String html = "<p><strong>약관</strong></p>";

        assertThat(HtmlSanitizer.sanitize(html, new Safelist().addTags("p"))).isEqualTo("<p>약관</p>");
    }
}
