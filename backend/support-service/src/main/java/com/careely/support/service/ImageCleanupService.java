package com.careely.support.service;

import com.careely.support.domain.FileDetail;
import com.careely.support.domain.ImageCleanupTask;
import com.careely.support.repository.ImageCleanupTaskRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 업로드 실패나 프로세스 종료로 남은 R2 객체를 다시 정리한다. */
@Service
@RequiredArgsConstructor
public class ImageCleanupService {

    private static final Logger log = LoggerFactory.getLogger(ImageCleanupService.class);
    private static final Duration UPLOAD_WINDOW = Duration.ofMinutes(15);
    private static final Duration RETRY_DELAY = Duration.ofMinutes(1);

    private final ImageCleanupTaskRepository tasks;
    private final ImageObjectStorage storage;

    List<ImageCleanupTask> reserveUploads(List<FileDetail> images) {
        Instant retryAt = Instant.now().plus(UPLOAD_WINDOW);
        return tasks.saveAllAndFlush(images.stream().map(image -> new ImageCleanupTask(image, retryAt)).toList());
    }

    void releaseSuccessfulUploads(List<ImageCleanupTask> uploads) {
        var ids = uploads.stream().map(ImageCleanupTask::getId).toList();
        if (tasks.releaseUnclaimed(ids) != ids.size()) {
            throw new IllegalStateException("이미지 업로드 중 정리 예약이 만료되었습니다.");
        }
    }

    void cleanFailedUploads(List<ImageCleanupTask> uploads) {
        for (var task : uploads) {
            try {
                if (tasks.claimFailedUpload(task.getId(), Instant.now().plus(RETRY_DELAY)) == 1) {
                    deleteObject(task);
                }
            } catch (RuntimeException failure) {
                recordFailure(task, failure);
            }
        }
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void retryPending() {
        Instant now = Instant.now();
        for (var task : tasks.findTop20ByRetryAtLessThanEqualOrderByRetryAtAscIdAsc(now)) {
            try {
                if (tasks.claimDue(task.getId(), now, Instant.now().plus(RETRY_DELAY)) == 1) {
                    deleteObject(task);
                }
            } catch (RuntimeException failure) {
                recordFailure(task, failure);
            }
        }
    }

    private void deleteObject(ImageCleanupTask task) {
        storage.delete(task.getObjectKey(), task.getVisibility());
        tasks.removeCompleted(task.getId());
    }

    private void recordFailure(ImageCleanupTask task, RuntimeException failure) {
        log.warn("R2 이미지 정리 예약을 재시도합니다. taskId={} type={}",
                task.getId(), failure.getClass().getSimpleName());
    }
}
