package com.careely.spring.html;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

/**
 * 서비스가 지정한 허용 목록에 따라 HTML 본문 조각을 정제한다.
 */
public final class HtmlSanitizer {

    private HtmlSanitizer() {
    }

    public static String sanitize(String html, Safelist safelist) {
        return Jsoup.clean(html, "", safelist, new Document.OutputSettings().prettyPrint(false));
    }
}
