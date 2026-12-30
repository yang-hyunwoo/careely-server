package com.careely.core.trace;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 요청 상관관계에 사용할 헤더 이름과 식별자 형식을 정의한다.
 */
public final class RequestIds {

    public static final String HEADER = "X-Request-ID";
    public static final String MDC_KEY = "requestId";

    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    private RequestIds() {
    }

    public static String resolve(List<String> values) {
        if (values.size() == 1 && VALID_ID.matcher(values.getFirst()).matches()) {
            return values.getFirst();
        }
        return UUID.randomUUID().toString();
    }
}
