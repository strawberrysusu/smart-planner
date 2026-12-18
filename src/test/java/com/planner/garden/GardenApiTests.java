package com.planner.garden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.planner.config.TimeConfig;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GardenApiTests {
    @Autowired MockMvc mvc;

    ResultActions send(MockHttpSession session, String body) throws Exception {
        return mvc.perform(post("/api/garden").session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void concurrentClaimsAndPurchasesAreAppliedOnce() throws Exception {
        var session = TestAccounts.signUpAndLogin(mvc,"garden-a@example.com","이끼");
        var device = TestAccounts.login(mvc, "garden-a@example.com");
        var other = TestAccounts.signUpAndLogin(mvc,"garden-b@example.com","새싹");
        var date = LocalDate.now(TimeConfig.ZONE).minusDays(1);
        String init = """
            {"kind":"init","limit":10,"initial":{"next":"%s","low":3,"high":7,"dew":0,
            "owned":["fern","dish","twine","mushroom"],"current":{"month":"%s","milestones":[0,7,14]}}}
            """.formatted(date,date.toString().substring(0,7));
        mvc.perform(post("/api/garden").session(session).contentType(MediaType.APPLICATION_JSON).content(init))
                .andExpect(status().isForbidden());
        send(session,init).andExpect(status().isOk());
        String claim = """
            {"kind":"settle","revision":1,"from":"%s","loads":[5]}
            """.formatted(date);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var gate = new CyclicBarrier(2);
            var first = pool.submit(() -> {
                gate.await(10,TimeUnit.SECONDS);
                return send(session,claim).andReturn().getResponse().getStatus();
            });
            var second = pool.submit(() -> {
                gate.await(10,TimeUnit.SECONDS);
                return send(device,claim).andReturn().getResponse().getStatus();
            });
            assertEquals(List.of(200,409),List.of(first.get(),second.get()).stream().sorted().toList());
        } finally {
            pool.shutdownNow();
        }
        send(session,init).andExpect(jsonPath("$.garden.dew").value(10));
        send(session,claim.replace(":1,",":2,")).andExpect(status().isBadRequest());
        send(session,claim.replace(":1,",":2,").replace(date.toString(),date.plusDays(1).toString()))
                .andExpect(status().isBadRequest());
        String buy = """
            {"kind":"buy","item":"bow","revision":2}
            """;
        send(session,buy).andExpect(status().isOk()).andExpect(jsonPath("$.garden.dew").value(0));
        send(session,buy).andExpect(status().isConflict());
        send(session,buy.replace("2","3")).andExpect(status().isBadRequest());
        send(device, """
            {"kind":"wear","item":"bow","revision":3}
            """).andExpect(status().isOk());
        mvc.perform(get("/api/garden").session(session))
                .andExpect(jsonPath("$.garden.owned[4]").value("bow"))
                .andExpect(jsonPath("$.garden.current.look.knot").value("bow"))
                .andExpect(jsonPath("$.garden.next").value(date.plusDays(1).toString()));
        mvc.perform(get("/api/garden").session(other)).andExpect(jsonPath("$.revision").value(0));
    }

    @Test
    void monthEndIsArchivedOnceAndSurvivesReopening() throws Exception {
        var session = TestAccounts.signUpAndLogin(mvc, "garden-c@example.com", "나무");
        String init = """
            {"kind":"init","limit":10,"initial":{"next":"2024-02-29","low":3,"high":7,"dew":5,
            "owned":["fern","dish","twine","mushroom"],"current":{"month":"2024-02","milestones":[0,7,14],
            "look":{"base":"dish"},"earned":5,"over":1,"days":[{"date":"2024-02-28","load":9,
            "limit":10,"low":3,"high":7,"zone":"over","reward":5}]}}}
            """;
        send(session, init.replace(":5,", ":50,")).andExpect(status().isBadRequest());
        send(session, init).andExpect(status().isOk());
        send(session, """
            {"kind":"settle","revision":1,"from":"2024-02-29","loads":[3]}
            """).andExpect(status().isOk());
        send(session, init).andExpect(jsonPath("$.garden.dew").value(15))
                .andExpect(jsonPath("$.garden.shelf.length()").value(1))
                .andExpect(jsonPath("$.garden.shelf[0].look.base").value("dish"))
                .andExpect(jsonPath("$.garden.shelf[0].earned").value(15))
                .andExpect(jsonPath("$.garden.current.month").value("2024-03"));
    }
}
