package com.dailybriefing;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.*;
import java.util.*;

class CalendarIntegrationTest extends PlatformIntegrationTest {

  @Test
  void calendarCrudUpcomingLimitOrderAndOwnership() throws Exception {
    var a = signup(email());
    var b = signup(email());
    String ta = token(a),
      tb = token(b);
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
    personalPost(
      "/api/v1/me/calendar/events",
      ta,
      eventInput("과거 일정", today.minusDays(1), null)
    );
    personalPost(
      "/api/v1/me/calendar/events",
      ta,
      eventInput("종일", today, null)
    );
    var timed = personalPost(
      "/api/v1/me/calendar/events",
      ta,
      eventInput("오전 약속", today, "09:00")
    );
    personalPost(
      "/api/v1/me/calendar/events",
      ta,
      eventInput("다음 날", today.plusDays(1), "11:00")
    );
    personalPost(
      "/api/v1/me/calendar/events",
      ta,
      eventInput("나중 약속", today.plusDays(5), null)
    );
    mvc
      .perform(
        get("/api/v1/me/calendar/events/upcoming").header(
          "Authorization",
          auth(ta)
        )
      )
      .andExpect(jsonPath("$.length()").value(3))
      .andExpect(jsonPath("$[0].title").value("오전 약속"))
      .andExpect(jsonPath("$[0].daysUntil").value(0))
      .andExpect(jsonPath("$[1].title").value("종일"))
      .andExpect(jsonPath("$[2].daysUntil").value(1));
    var range =
      "/api/v1/me/calendar/events?from=" +
      today.minusDays(1) +
      "&to=" +
      today.plusDays(10);
    mvc
      .perform(get(range).header("Authorization", auth(ta)))
      .andExpect(jsonPath("$.length()").value(5));
    mvc
      .perform(get(range).header("Authorization", auth(tb)))
      .andExpect(content().json("[]"));
    mvc
      .perform(
        patch("/api/v1/me/calendar/events/" + id(timed))
          .with(csrf())
          .header("Authorization", auth(tb))
          .contentType("application/json")
          .content(eventInput("침입", today, null))
      )
      .andExpect(status().isNotFound());
    mvc
      .perform(
        delete("/api/v1/me/calendar/events/" + id(timed))
          .with(csrf())
          .header("Authorization", auth(tb))
      )
      .andExpect(status().isNotFound());
    mvc
      .perform(
        patch("/api/v1/me/calendar/events/" + id(timed))
          .with(csrf())
          .header("Authorization", auth(ta))
          .contentType("application/json")
          .content(eventInput("수정된 약속", today.plusDays(2), "10:00"))
      )
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.daysUntil").value(2));
    mvc
      .perform(
        delete("/api/v1/me/calendar/events/" + id(timed))
          .with(csrf())
          .header("Authorization", auth(ta))
      )
      .andExpect(status().isNoContent());
    assertThat(
      jdbc.queryForObject(
        "SELECT count(*) FROM calendar_events WHERE user_id=?",
        Long.class,
        UUID.fromString(userId(a))
      )
    ).isEqualTo(4);
    mvc
      .perform(
        get("/api/v1/me/calendar/events?from=2026-01-01&to=2028-01-01").header(
          "Authorization",
          auth(ta)
        )
      )
      .andExpect(status().isBadRequest());
  }

  @Test
  void bulkCleanupKeepsExactTwoYearBoundary() throws Exception {
    var a = signup(email());
    var uid = UUID.fromString(userId(a));
    for (String date : List.of(
      "2026-09-30",
      "2026-10-04",
      "2026-10-05",
      "2027-10-05",
      "2028-10-10"
    ))
      jdbc.update(
        "INSERT INTO calendar_events(id,user_id,title,event_date,created_at,updated_at) VALUES(?,?,?,?::date,now(),now())",
        UUID.randomUUID(),
        uid,
        "보관 경계 테스트",
        date
      );
    var fixed = java.time.Clock.fixed(
      java.time.Instant.parse("2028-10-04T18:00:00Z"),
      java.time.ZoneId.of("Asia/Seoul")
    );
    // 서울 시각 03:00 기준으로 정리 대상 확인
    new org.springframework.transaction.support.TransactionTemplate(
      transactionManager
    ).execute(status ->
      new com.dailybriefing.calendar.CalendarCleanupService(
        events,
        fixed
      ).clean()
    );
    assertThat(
      jdbc.queryForList(
        "SELECT event_date::text FROM calendar_events WHERE user_id=? ORDER BY event_date",
        String.class,
        uid
      )
    ).containsExactly("2026-10-05", "2027-10-05", "2028-10-10");
  }
}
