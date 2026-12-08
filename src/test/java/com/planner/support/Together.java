package com.planner.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// 테스트에서 여러 일을 "거의 같은 순간에" 시작하는 도우미.
// 일마다 스레드를 하나씩 주고, 모두 출발선(CountDownLatch)에서 기다리게 한 뒤 한꺼번에 출발시킨다.
// 일이 던진 예외는 실패로 치지 않고 결과 자리에 그대로 담아 돌려준다 (규칙에 걸려 막힌 것도 결과이기 때문이다)
public final class Together {

    private Together() {
    }

    public static List<Object> run(List<Callable<Object>> jobs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (Callable<Object> job : jobs) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    return job.call();
                } catch (Exception e) {
                    return e;
                }
            }));
        }
        start.countDown();
        List<Object> results = new ArrayList<>();
        try {
            for (Future<Object> future : futures) {
                results.add(future.get());
            }
        } finally {
            pool.shutdown();
        }
        return results;
    }

}
