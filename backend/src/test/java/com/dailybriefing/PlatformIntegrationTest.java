package com.dailybriefing;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

@Import(PlatformIntegrationTest.Database.class)
@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class PlatformIntegrationTest {

  @TestConfiguration(proxyBeanMethods = false)
  static class Database {
    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
      return new PostgreSQLContainer<>("postgres:17-alpine");
    }
  }

  @Autowired
  MockMvc mvc;

  @Autowired
  ObjectMapper json;

  @Autowired
  org.springframework.jdbc.core.JdbcTemplate jdbc;

  @Autowired
  com.dailybriefing.calendar.CalendarEventRepository events;

  @Autowired
  org.springframework.transaction.PlatformTransactionManager transactionManager;

  String email() {
    return UUID.randomUUID() + "@example.com";
  }

  MvcResult signup(String email) throws Exception {
    return mvc
      .perform(
        post("/api/v1/auth/signup")
          .with(csrf())
          .contentType("application/json")
          .content(
            json.writeValueAsString(
              Map.of(
                "email",
                email,
                "password",
                "test-password-123",
                "nickname",
                "테스터"
              )
            )
          )
      )
      .andExpect(status().isCreated())
      .andReturn();
  }

  String token(MvcResult r) throws Exception {
    return json
      .readTree(r.getResponse().getContentAsString())
      .path("accessToken")
      .asText();
  }

  String cookie(MvcResult r) {
    return r
      .getResponse()
      .getHeader("Set-Cookie")
      .split(";")[0]
      .split("=", 2)[1];
  }

  String auth(String t) {
    return "Bearer " + t;
  }

  String responseText(MvcResult result) throws Exception {
    return result.getResponse().getContentAsString();
  }

  String id(MvcResult result) throws Exception {
    return json.readTree(responseText(result)).path("id").asText();
  }

  String userId(MvcResult result) throws Exception {
    return json.readTree(responseText(result)).path("user").path("id").asText();
  }

  MvcResult personalPost(String path, String token, String data)
    throws Exception {
    return mvc
      .perform(
        post(path)
          .with(csrf())
          .header("Authorization", auth(token))
          .contentType("application/json")
          .content(data)
      )
      .andExpect(status().isCreated())
      .andReturn();
  }

  Map<String, Object> place(String id) {
    boolean from = id.equals("demo-seongbok");
    return Map.of(
      "id",
      id,
      "name",
      from ? "성복역" : "강남역",
      "address",
      "샘플 주소",
      "latitude",
      from ? 37.313 : 37.498,
      "longitude",
      from ? 127.080 : 127.028,
      "source",
      "SEARCH"
    );
  }

  String favoriteInput(String from, String to) throws Exception {
    return json.writeValueAsString(
      Map.of("routeName", "출근", "start", place(from), "end", place(to))
    );
  }

  String eventInput(String title, java.time.LocalDate date, String time)
    throws Exception {
    var out = new LinkedHashMap<String, Object>();
    out.put("title", title);
    out.put("eventDate", date.toString());
    out.put("eventTime", time);
    out.put("description", "개인 메모");
    out.put("location", "서울");
    return json.writeValueAsString(out);
  }
}
