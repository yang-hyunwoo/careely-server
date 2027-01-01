package com.careely.support.security;

import com.careely.spring.html.HtmlSanitizer;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;

/** 약관 에디터의 본문 서식을 허용하고 실행 가능한 HTML을 제거한다. */
public final class TermBodyHtml {

    private static final Safelist EMPTY_EDITOR_MARKUP = Safelist.none().addTags("p", "div", "span", "br");

    private static final Safelist ALLOWED_HTML = Safelist.none()
            .addTags("p", "br", "div", "span", "h1", "h2", "h3", "h4", "h5", "h6",
                    "strong", "b", "em", "i", "u", "s", "strike", "mark", "sub", "sup",
                    "ul", "ol", "li", "blockquote", "pre", "code", "hr",
                    "table", "caption", "thead", "tbody", "tfoot", "tr", "th", "td", "a")
            .addAttributes("a", "href", "title")
            .addAttributes("ol", "start")
            .addAttributes("th", "colspan", "rowspan", "scope")
            .addAttributes("td", "colspan", "rowspan")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addEnforcedAttribute("a", "rel", "nofollow");

    private TermBodyHtml() {
    }

    public static boolean isEmptyEditorMarkup(String html) {
        return Jsoup.isValid(html, EMPTY_EDITOR_MARKUP)
                && !hasVisibleText(html);
    }

    public static String sanitize(String html) {
        String sanitized = HtmlSanitizer.sanitize(html, ALLOWED_HTML);
        return hasVisibleText(sanitized) ? sanitized : "";
    }

    private static boolean hasVisibleText(String html) {
        return Jsoup.parseBodyFragment(html).body().text().codePoints()
                .anyMatch(codePoint -> !Character.isWhitespace(codePoint)
                        && !Character.isSpaceChar(codePoint)
                        && Character.getType(codePoint) != Character.FORMAT);
    }
}
