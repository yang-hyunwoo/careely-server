package com.careely.member.config;

import com.careely.member.messaging.InvalidMemberProfileEventException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedRuntimeException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

/**
 * 처리할 수 없는 이벤트를 격리하며 격리 발행까지 성공해야 소비 위치를 전진시킨다.
 */
@Configuration(proxyBeanMethods = false)
public class MemberKafkaConfig {

    @Bean
    DefaultErrorHandler memberKafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        var recoverer = new DeadLetterPublishingRecoverer(
            kafkaTemplate,
            (record, exception) -> new TopicPartition(record.topic() + ".DLT", -1)
        );
        recoverer.setFailIfSendResultIsError(true);

        var errorHandler = new DefaultErrorHandler(recoverer, new FixedBackOff(1_000L, 2L));
        errorHandler.addNotRetryableExceptions(InvalidMemberProfileEventException.class, JacksonException.class);
        errorHandler.setBackOffFunction((record, exception) -> isRetryableDatabaseFailure(exception)
            ? new FixedBackOff(1_000L, FixedBackOff.UNLIMITED_ATTEMPTS)
            : null);
        return errorHandler;
    }

    private boolean isRetryableDatabaseFailure(Exception exception) {
        return exception instanceof NestedRuntimeException failure
            && (failure.contains(CannotCreateTransactionException.class)
                || failure.contains(DataAccessResourceFailureException.class)
                || failure.contains(TransientDataAccessException.class));
    }
}
