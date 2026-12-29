package com.dailybriefing;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.dailybriefing.briefing.BriefingService;
import com.dailybriefing.provider.ProviderHttp;
import com.dailybriefing.weather.*;
import java.net.URI;
import java.time.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

class ForecastCacheTest {
  private final ProviderHttp http = mock(ProviderHttp.class);
  private final Clock clock = mock(Clock.class);
  private final WeatherClient weather = new WeatherClient(
    new KmaWeatherClient(http, "https://example.invalid", "fixture", clock)
  );

  private void at(String instant) {
    when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
    when(clock.instant()).thenReturn(Instant.parse(instant));
  }

  @Test
  void concurrentBriefingAndWidgetShareOneRequest() throws Exception {
    at("2026-10-06T03:00:00Z");
    var started = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    when(http.get(eq("KMA"), any(URI.class), anyMap())).thenAnswer(call -> {
      started.countDown();
      assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
      return Fixture.json("kma-weather");
    });
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      var first = pool.submit(() -> weather.get(37.5665, 126.978));
      assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
      var second = pool.submit(() -> new BriefingService(weather, http).get(37.5665, 126.978));
      release.countDown();
      assertThat(first.get().temperature()).isEqualTo(21);
      assertThat(second.get().summaries()).isNotEmpty();
    }
    verify(http, times(1)).get(eq("KMA"), any(URI.class), anyMap());
  }

  @Test
  void retriesFailuresAndSeparatesGridReleaseAndForecastHour() throws Exception {
    at("2026-10-06T02:09:00Z");
    when(http.get(eq("KMA"), any(URI.class), anyMap()))
      .thenThrow(new IllegalStateException("offline"))
      .thenReturn(Fixture.json("kma-weather"));
    assertThatThrownBy(() -> weather.get(37.5665, 126.978)).isInstanceOf(IllegalStateException.class);
    weather.get(37.5665, 126.978);
    weather.get(37.5665, 126.978);
    weather.get(35.18, 129.07);
    at("2026-10-06T02:10:00Z");
    weather.get(37.5665, 126.978);
    at("2026-10-06T03:00:00Z");
    weather.get(37.5665, 126.978);
    verify(http, times(5)).get(eq("KMA"), any(URI.class), anyMap());
  }
}
