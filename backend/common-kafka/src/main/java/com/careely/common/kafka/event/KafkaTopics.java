package com.careely.common.kafka.event;

/** 여러 서비스가 발행 또는 구독하는 Kafka 토픽 이름을 정의합니다. */
public final class KafkaTopics {

    public static final String MEMBER_PROFILE_CREATION_REQUESTED = "member-profile-creation-requested";

    private KafkaTopics() {
    }
}
