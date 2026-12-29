package com.dailybriefing;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.*;
import java.util.*;

class MobilityIntegrationTest extends PlatformIntegrationTest {

  @Test
  void mobilitySearchSupportsGpsSearchMapAndValidation() throws Exception {
    mvc
      .perform(get("/api/v1/mobility/places?query=성"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$[0].name").value("성복역"));
    for (String source : List.of("GPS", "SEARCH", "MAP")) {
      var start = new HashMap<String, Object>(place("demo-seongbok"));
      start.put("source", source);
      start.remove("id");
      mvc
        .perform(
          post("/api/v1/mobility/routes")
            .with(csrf())
            .contentType("application/json")
            .content(
              json.writeValueAsString(
                Map.of("start", start, "end", place("demo-gangnam"))
              )
            )
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.routes.length()").value(1))
        .andExpect(jsonPath("$.routes[0].steps[0].type").value("WALK"))
        .andExpect(jsonPath("$.routes[0].departureTime").doesNotExist())
        .andExpect(jsonPath("$.routes[0].arrivalTime").doesNotExist());
    }
    mvc
      .perform(
        post("/api/v1/mobility/routes")
          .with(csrf())
          .contentType("application/json")
          .content(
            json.writeValueAsString(
              Map.of(
                "start",
                place("demo-gangnam"),
                "end",
                place("demo-gangnam")
              )
            )
          )
      )
      .andExpect(status().isBadRequest());
    mvc
      .perform(get("/api/v1/me/mobility/favorites"))
      .andExpect(status().isUnauthorized());
    mvc
      .perform(get("/api/v1/me/calendar/events/upcoming"))
      .andExpect(status().isUnauthorized());
  }

  @Test
  void favoritesPersistReorderAndAreOwned() throws Exception {
    var a = signup(email());
    var b = signup(email());
    String ta = token(a),
      tb = token(b);
    mvc
      .perform(
        post("/api/v1/me/mobility/favorites")
          .with(csrf())
          .header("Authorization", auth(ta))
          .contentType("application/json")
          .content(
            favoriteInput("demo-seongbok", "demo-gangnam").replace(
              "출근",
              "   "
            )
          )
      )
      .andExpect(status().isBadRequest());
    var first = personalPost(
      "/api/v1/me/mobility/favorites",
      ta,
      favoriteInput("demo-seongbok", "demo-gangnam")
    );
    var second = personalPost(
      "/api/v1/me/mobility/favorites",
      ta,
      favoriteInput("demo-gangnam", "demo-seongbok")
    );
    mvc
      .perform(
        post("/api/v1/me/mobility/favorites")
          .with(csrf())
          .header("Authorization", auth(ta))
          .contentType("application/json")
          .content(favoriteInput("demo-seongbok", "demo-gangnam"))
      )
      .andExpect(status().isConflict());
    mvc
      .perform(
        patch("/api/v1/me/mobility/favorites/" + id(second))
          .with(csrf())
          .header("Authorization", auth(ta))
          .contentType("application/json")
          .content("{\"routeName\":\"퇴근\",\"displayOrder\":0}")
      )
      .andExpect(status().isOk());
    mvc
      .perform(
        get("/api/v1/me/mobility/favorites").header("Authorization", auth(ta))
      )
      .andExpect(jsonPath("$[0].routeName").value("퇴근"))
      .andExpect(jsonPath("$[1].displayOrder").value(1));
    for (String path : List.of(id(first), id(second))) {
      mvc
        .perform(
          patch("/api/v1/me/mobility/favorites/" + path)
            .with(csrf())
            .header("Authorization", auth(tb))
            .contentType("application/json")
            .content("{\"routeName\":\"침입\",\"displayOrder\":0}")
        )
        .andExpect(status().isNotFound());
      mvc
        .perform(
          delete("/api/v1/me/mobility/favorites/" + path)
            .with(csrf())
            .header("Authorization", auth(tb))
        )
        .andExpect(status().isNotFound());
    }
    mvc
      .perform(
        get("/api/v1/me/mobility/favorites").header("Authorization", auth(tb))
      )
      .andExpect(content().json("[]"));
    mvc
      .perform(
        delete("/api/v1/me/mobility/favorites/" + id(second))
          .with(csrf())
          .header("Authorization", auth(ta))
      )
      .andExpect(status().isNoContent());
    mvc
      .perform(
        get("/api/v1/me/mobility/favorites").header("Authorization", auth(ta))
      )
      .andExpect(jsonPath("$[0].displayOrder").value(0));
    assertThat(
      jdbc.queryForObject(
        "SELECT count(*) FROM favorite_routes WHERE user_id=?",
        Long.class,
        UUID.fromString(userId(a))
      )
    ).isEqualTo(1);
  }
}
