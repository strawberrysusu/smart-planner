package com.planner;

import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
// 테스트하는 동안에는 MySQL 대신 메모리 속 DB(H2)를 쓴다
@AutoConfigureTestDatabase
class SmartPlannerApplicationTests {

    @Test
    void contextLoads() {
    }

}
