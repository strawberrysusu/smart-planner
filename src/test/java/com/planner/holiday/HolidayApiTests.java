package com.planner.holiday;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class HolidayApiTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void 접속IP와_적용한_나라와_공휴일을_돌려준다() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "holiday-api-1@example.com", "휴일이");

        mvc.perform(get("/api/holidays")
                        .session(session)
                        .header(HEADER, "fetch")
                        .with(request -> {
                            request.setRemoteAddr("198.51.100.9");
                            return request;
                        })
                        .param("fromYear", "2026")
                        .param("toYear", "2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ip").value("198.51.100.9"))
                .andExpect(jsonPath("$.country").value("KR"))
                .andExpect(jsonPath("$.countryName").value("대한민국"))
                .andExpect(jsonPath("$.detected").value(false))
                .andExpect(jsonPath("$.fromYear").value(2026))
                .andExpect(jsonPath("$.toYear").value(2026))
                .andExpect(jsonPath("$.holidays['2026-01-01']").value("신정"))
                .andExpect(jsonPath("$.holidays['2026-05-01']").value("노동절"))
                .andExpect(jsonPath("$.holidays['2026-09-25']").value("추석"));
    }

    @Test
    void 기간을_생략하면_올해_한_해만_돌려준다() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "holiday-api-2@example.com", "올해");

        MvcResult result = mvc.perform(get("/api/holidays").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        Number from = JsonPath.read(body, "$.fromYear");
        Number to = JsonPath.read(body, "$.toYear");
        assertThat(from.intValue()).isEqualTo(to.intValue());
    }

    @Test
    void 거꾸로_된_기간이나_너무_긴_기간은_400으로_막는다() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "holiday-api-3@example.com", "기간");

        mvc.perform(get("/api/holidays").session(session).header(HEADER, "fetch")
                        .param("fromYear", "2027").param("toYear", "2026"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/holidays").session(session).header(HEADER, "fetch")
                        .param("fromYear", "2000").param("toYear", "2025"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 로그인하지_않으면_공휴일을_받을_수_없다() throws Exception {
        mvc.perform(get("/api/holidays")).andExpect(status().isUnauthorized());
    }
}
