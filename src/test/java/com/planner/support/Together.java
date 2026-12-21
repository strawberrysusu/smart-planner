// ====================================================================================
// 이 파일 한눈에 보기: Together.java
// ====================================================================================
// [한마디로]
// 테스트에서 여러 일을 "거의 같은 순간에" 시작하게 해 주는 도우미예요.
// 식당으로 치면, 가짜 손님 네 명을 문 앞에 줄 세워 두었다가 호루라기 소리와 함께 한꺼번에
// 들어가게 하는 진행 요원이에요.
//
// [왜 필요한가요]
// 같은 이메일로 두 사람이 동시에 가입하면 어떻게 되는지는, 한 명씩 차례로 보내서는 알 수 없어요.
// 이 도우미가 없으면 "동시에 부딪히는 경우"를 테스트로 확인할 방법이 없어요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트에서만 쓰여요. 지금은 auth 폴더의 SignupConflictTests 가
// 같은 이메일 가입 네 건을 동시에 보낼 때 써요.
//
// [앞뒤로 이어지는 파일]
// SignupConflictTests 같은 테스트 → 이 파일의 run 메서드 → 받아 온 일들을 각자 실행
//
// [이 파일에 나오는 낯선 말]
// - 스레드: 한 프로그램 안에서 동시에 일하는 일꾼 한 명이에요. 일꾼이 여럿이면 일이 겹쳐서 돌아가요.
// - CountDownLatch: "출발선"이에요. 숫자 1 에서 시작해서, 0 이 되면 기다리던 일꾼이 모두 출발해요.
// - Callable: 일을 하고 결과를 돌려주는 작은 일감이에요. 문제가 생기면 예외를 던질 수도 있어요.
// - Future: "일이 끝나면 결과를 받을 수 있는 영수증"이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.support 폴더(패키지)에 있어요.
// 여러 테스트가 함께 가져다 쓰는 도우미들을 모아 둔 곳이에요.
package com.planner.support;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요. 모두 자바 기본 도구예요.
// - Callable: 결과를 돌려주는 일감
// - CountDownLatch: 모두 모아 놓고 한꺼번에 출발시키는 출발선
// - ExecutorService, Executors: 일꾼들을 모아 둔 팀(일꾼 풀)과 그 팀을 만드는 도구
// - Future: 나중에 결과를 받을 수 있는 영수증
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
// final 과 private 생성자는 TestAccounts 와 같아요. 객체를 만들지 않고 static 메서드만 쓰는 도구 모음이에요.
public final class Together {

    private Together() {
    }

    // ------------------------------------------------------------------------------
    // run: 일들을 한꺼번에 출발시키기
    // ------------------------------------------------------------------------------
    // [하는 일] 받은 일감들을 각자 일꾼에게 맡기고, 모두 출발선에 선 뒤 동시에 시작시켜요.
    // 모든 일이 끝나면 결과를 받은 순서대로 모아서 돌려줘요.
    // [언제 불리나요] 동시에 부딪히는 상황을 만들어야 하는 테스트가 불러요.
    // [받는 것] jobs = 일감들의 목록. 일감 하나가 "가입 요청 한 건 보내기" 같은 일이에요.
    // [돌려주는 것] 일감마다 하나씩, 일감의 결과예요. 일이 예외를 던졌다면 그 예외가 결과 자리에
    // 그대로 들어 있어요. 그래서 테스트가 "몇 건은 성공, 몇 건은 막힘"을 확인할 수 있어요.
    // [예로 따라가 보기] 같은 이메일 가입 일감 4개를 넘기면
    //   1) 일꾼 4명이 만들어지고, 각자 출발선 앞에서 기다려요.
    //   2) 4명이 모두 자리를 잡으면 출발선을 열어서 거의 같은 순간에 시작해요.
    //   3) 4건의 결과를 순서대로 모아서 돌려줘요.
    // throws Exception 은 "중간에 문제가 생기면 예외를 밖으로 던진다"는 뜻이에요.
    public static List<Object> run(List<Callable<Object>> jobs) throws Exception {
        // 1단계. 일감 수만큼 일꾼을 만들어요. 일꾼이 일감보다 적으면 일부가 차례를 기다려서 동시에
        // 시작되지 않기 때문이에요.
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        // 출발선이에요. 숫자 1 로 만들어서, countDown 을 한 번 부르면 열려요.
        CountDownLatch start = new CountDownLatch(1);
        // 각 일감의 결과 영수증을 모아 둘 목록이에요.
        List<Future<Object>> futures = new ArrayList<>();
        // 2단계. 일감마다 일꾼에게 맡겨요.
        for (Callable<Object> job : jobs) {
            // (문법) () -> { ... } 는 이름 없이 짧게 쓴 메서드(람다)예요. 일꾼이 할 일을 그대로 적어 둔 거예요.
            futures.add(pool.submit(() -> {
                // 출발선이 열릴 때까지 기다려요. 일꾼마다 준비되는 시각이 달라서, 이렇게 기다려야
                // 모두가 거의 같은 순간에 출발해요.
                start.await();
                // 일을 하다가 예외가 나도 실패로 치지 않고 그 예외를 결과로 돌려줘요.
                // 막혔다는 것도 테스트가 확인할 결과이기 때문이에요.
                try {
                    return job.call();
                } catch (Exception e) {
                    return e;
                }
            }));
        }
        // 3단계. 출발선을 열어요. 기다리던 일꾼들이 한꺼번에 일을 시작해요.
        start.countDown();
        // 4단계. 영수증을 하나씩 열어서 결과를 순서대로 모아요.
        List<Object> results = new ArrayList<>();
        try {
            for (Future<Object> future : futures) {
                // get() 은 "이 일이 끝날 때까지 기다렸다가 결과를 달라"는 뜻이에요.
                results.add(future.get());
            }
        } finally {
            // (문법) finally 는 위에서 잘 끝나든 문제가 생기든 꼭 실행되는 칸이에요.
            // 일꾼 팀을 해산해서 테스트가 끝난 뒤에도 일꾼이 남아 있지 않게 해요.
            pool.shutdown();
        }
        return results;
    }

}
