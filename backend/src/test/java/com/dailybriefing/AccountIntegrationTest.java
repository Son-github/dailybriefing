package com.dailybriefing;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import java.util.*;

class AccountIntegrationTest extends PlatformIntegrationTest {

  @Test
  void replayRevokesFamilyWithoutRollback() throws Exception {
    var r = signup(email());
    var rotated = mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(r)))
      )
      .andExpect(status().isOk())
      .andReturn();
    mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(r)))
      )
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        get("/api/v1/users/me").header("Authorization", auth(token(rotated)))
      )
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(rotated)))
      )
      .andExpect(status().isUnauthorized());
  }

  @Test
  void guestAccessValidationCsrfAndIsolation() throws Exception {
    mvc.perform(get("/api/v1/dashboard")).andExpect(status().isOk());
    mvc
      .perform(get("/api/v1/users/me"))
      .andExpect(status().isUnauthorized())
      .andExpect(jsonPath("$.requestId").isNotEmpty());
    mvc
      .perform(
        post("/api/v1/auth/login").contentType("application/json").content("{}")
      )
      .andExpect(status().isForbidden());
    mvc
      .perform(get("/api/v1/weather"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.meta.mode").value("DEMO"));
    mvc
      .perform(get("/api/v1/news"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.items[0].title").isNotEmpty());
    mvc
      .perform(get("/api/v1/news/sections"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.it.items.length()").value(5))
      .andExpect(jsonPath("$.economy.items.length()").value(5))
      .andExpect(jsonPath("$.society.items.length()").value(5))
      .andExpect(jsonPath("$.world.items.length()").value(5))
      .andExpect(jsonPath("$.sports.items.length()").value(5))
      .andExpect(jsonPath("$.it.category").value("IT"))
      .andExpect(jsonPath("$.it.nextStart").value(6));
    mvc
      .perform(get("/api/v1/weather?latitude=999"))
      .andExpect(status().isBadRequest());
    mvc
      .perform(get("/api/v1/news?category=SPORTS&start=6&display=10"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.items.length()").value(10))
      .andExpect(jsonPath("$.items[0].id").value("demo-SPORTS-5"))
      .andExpect(jsonPath("$.nextStart").value(16));
    for (var path : List.of(
      "/api/v1/news?category=ABC",
      "/api/v1/news?start=0",
      "/api/v1/news?start=1001",
      "/api/v1/news?display=101",
      "/api/v1/news?display=0"
    ))
      mvc.perform(get(path)).andExpect(status().isBadRequest());
    var a = signup(email());
    var b = signup(email());
    mvc
      .perform(
        get("/api/v1/me/mobility/favorites").header(
          "Authorization",
          auth(token(b))
        )
      )
      .andExpect(content().json("[]"));
  }

  @Test
  void passwordChangeRevokesSessionsAndDeleteCascades() throws Exception {
    var r = signup(email());
    String t = token(r);
    mvc
      .perform(
        put("/api/v1/users/me/password")
          .with(csrf())
          .header("Authorization", auth(t))
          .contentType("application/json")
          .content(
            "{\"currentPassword\":\"test-password-123\",\"newPassword\":\"changed-password-123\"}"
          )
      )
      .andExpect(status().isNoContent());
    mvc
      .perform(get("/api/v1/users/me").header("Authorization", auth(t)))
      .andExpect(status().isUnauthorized());
    String email = json
      .readTree(r.getResponse().getContentAsString())
      .path("user")
      .path("email")
      .asText();
    var login = mvc
      .perform(
        post("/api/v1/auth/login")
          .with(csrf())
          .contentType("application/json")
          .content(
            json.writeValueAsString(
              Map.of("email", email, "password", "changed-password-123")
            )
          )
      )
      .andExpect(status().isOk())
      .andReturn();
    mvc
      .perform(
        delete("/api/v1/users/me")
          .with(csrf())
          .header("Authorization", auth(token(login)))
          .contentType("application/json")
          .content("{\"password\":\"changed-password-123\"}")
      )
      .andExpect(status().isNoContent());
    mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(login)))
      )
      .andExpect(status().isUnauthorized());
  }

  @Test
  void deletingAccountErasesAllPersonalRowsAndAllowsFreshSignup()
    throws Exception {
    String address = email();
    var a = signup(address);
    var uid = UUID.fromString(userId(a));
    String t = token(a);
    var dashboardId = jdbc.queryForObject(
      "SELECT id FROM dashboards WHERE user_id=?",
      UUID.class,
      uid
    );
    personalPost(
      "/api/v1/me/mobility/favorites",
      t,
      favoriteInput("demo-seongbok", "demo-gangnam")
    );
    personalPost(
      "/api/v1/me/calendar/events",
      t,
      eventInput(
        "탈퇴시 삭제",
        java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).plusDays(1),
        null
      )
    );
    mvc
      .perform(
        delete("/api/v1/users/me")
          .with(csrf())
          .header("Authorization", auth(t))
          .contentType("application/json")
          .content("{\"password\":\"wrong-password\"}")
      )
      .andExpect(status().isBadRequest());
    mvc
      .perform(
        delete("/api/v1/users/me")
          .with(csrf())
          .header("Authorization", auth(t))
          .contentType("application/json")
          .content("{\"password\":\"test-password-123\"}")
      )
      .andExpect(status().isNoContent())
      .andExpect(
        header().string(
          "Set-Cookie",
          org.hamcrest.Matchers.containsString("Max-Age=0")
        )
      );
    for (String table : List.of(
      "user_preferences",
      "news_preferences",
      "dashboards",
      "refresh_sessions",
      "calendar_events",
      "favorite_routes"
    ))
      assertThat(
        jdbc.queryForObject(
          "SELECT count(*) FROM " + table + " WHERE user_id=?",
          Long.class,
          uid
        )
      )
        .as(table)
        .isZero();
    assertThat(
      jdbc.queryForObject(
        "SELECT count(*) FROM users WHERE id=?",
        Long.class,
        uid
      )
    ).isZero();
    assertThat(
      jdbc.queryForObject(
        "SELECT count(*) FROM dashboard_widgets WHERE dashboard_id=?",
        Long.class,
        dashboardId
      )
    ).isZero();
    mvc
      .perform(get("/api/v1/users/me").header("Authorization", auth(t)))
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(a)))
      )
      .andExpect(status().isUnauthorized());
    var fresh = signup(address);
    assertThat(userId(fresh)).isNotEqualTo(userId(a));
    mvc
      .perform(
        get("/api/v1/me/mobility/favorites").header(
          "Authorization",
          auth(token(fresh))
        )
      )
      .andExpect(content().json("[]"));
    mvc
      .perform(
        get("/api/v1/me/calendar/events/upcoming").header(
          "Authorization",
          auth(token(fresh))
        )
      )
      .andExpect(content().json("[]"));
    assertThat(
      jdbc.queryForObject(
        "SELECT count(*) FROM information_schema.tables WHERE table_name IN ('watchlists','watchlist_items')",
        Long.class
      )
    ).isZero();
  }
}
