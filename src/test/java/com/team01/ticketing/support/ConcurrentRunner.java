package com.team01.ticketing.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

// 동시성 테스트 공통: 입력마다 작업을 한 번에 출발시키고, 실패한 작업의 예외를 모아 돌려줌
public final class ConcurrentRunner {

    private ConcurrentRunner() {
    }

    public static <T> List<Exception> runAtOnce(List<T> inputs, Consumer<T> task) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(inputs.size());
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(inputs.size());
        List<Exception> failures = Collections.synchronizedList(new ArrayList<>());

        for (T input : inputs) {
            executor.submit(() -> {
                try {
                    start.await();
                    task.accept(input);
                } catch (Exception e) {
                    failures.add(e);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();
        return failures;
    }
}
