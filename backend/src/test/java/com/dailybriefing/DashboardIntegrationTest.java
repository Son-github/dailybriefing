package com.dailybriefing;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import java.util.*;

class DashboardIntegrationTest extends PlatformIntegrationTest {

  @Test
  void fullPersonalizedLifecycle() throws Exception {
    String email = email();
    var registration = signup(email);
    String t = token(registration);
    assertThat(registration.getResponse().getHeader("Set-Cookie")).contains(
      "HttpOnly",
      "SameSite=Lax",
      "Path=/api/v1/auth"
    );
    mvc
      .perform(get("/api/v1/users/me").header("Authorization", auth(t)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.email").value(email));
    var d = mvc
      .perform(get("/api/v1/dashboard").header("Authorization", auth(t)))
      .andExpect(status().isOk())
      .andReturn();
    ObjectNode view = (ObjectNode) json.readTree(
      d.getResponse().getContentAsString()
    );
    var widgets = (com.fasterxml.jackson.databind.node.ArrayNode) view.get(
      "widgets"
    );
    widgets.removeAll();
    for (String type : List.of("weather", "exchange", "news"))
      widgets.add(
        json.valueToTree(
          Map.of(
            "id",
            UUID.randomUUID(),
            "type",
            type,
            "enabled",
            true,
            "order",
            widgets.size(),
            "size",
            "MEDIUM",
            "settings",
            Map.of()
          )
        )
      );
    widgets.remove(0);
    var first = widgets.remove(0);
    widgets.add(first);
    for (int i = 0; i < widgets.size(); i++) ((ObjectNode) widgets.get(i)).put(
      "order",
      i
    );
    widgets.add(
      json.valueToTree(
        Map.of(
          "id",
          UUID.randomUUID(),
          "type",
          "weather",
          "enabled",
          true,
          "order",
          2,
          "size",
          "MEDIUM",
          "settings",
          Map.of()
        )
      )
    );
    var updated = mvc
      .perform(
        put("/api/v1/dashboard")
          .with(csrf())
          .header("Authorization", auth(t))
          .contentType("application/json")
          .content(view.toString())
      )
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.widgets[0].type").value("news"))
      .andExpect(jsonPath("$.widgets[2].type").value("weather"))
      .andReturn();
    assertThat(
      json
        .readTree(updated.getResponse().getContentAsString())
        .path("version")
        .asLong()
    ).isGreaterThan(view.path("version").asLong());
    mvc
      .perform(
        put("/api/v1/dashboard")
          .with(csrf())
          .header("Authorization", auth(t))
          .contentType("application/json")
          .content(view.toString())
      )
      .andExpect(status().isConflict());
    mvc
      .perform(get("/api/v1/dashboard").header("Authorization", auth(t)))
      .andExpect(jsonPath("$.widgets[0].type").value("news"));
    mvc
      .perform(
        put("/api/v1/users/me")
          .with(csrf())
          .header("Authorization", auth(t))
          .contentType("application/json")
          .content(
            "{\"nickname\":\"수정\",\"locationName\":\"부산\",\"latitude\":35.17,\"longitude\":129.07,\"theme\":\"DARK\",\"onboarded\":true,\"categories\":[\"technology\"],\"keywords\":[\"AI\"]}"
          )
      )
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.locationName").value("부산"));
    var login = mvc
      .perform(
        post("/api/v1/auth/login")
          .with(csrf())
          .contentType("application/json")
          .content(
            json.writeValueAsString(
              Map.of("email", email, "password", "test-password-123")
            )
          )
      )
      .andExpect(status().isOk())
      .andReturn();
    var refreshed = mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(login)))
      )
      .andExpect(status().isOk())
      .andReturn();
    assertThat(cookie(refreshed)).isNotEqualTo(cookie(login));
    mvc
      .perform(
        post("/api/v1/auth/logout")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(refreshed)))
      )
      .andExpect(status().isNoContent());
    mvc
      .perform(
        get("/api/v1/users/me").header("Authorization", auth(token(refreshed)))
      )
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        post("/api/v1/auth/refresh")
          .with(csrf())
          .cookie(new Cookie("refresh_token", cookie(refreshed)))
      )
      .andExpect(status().isUnauthorized());
  }
}
