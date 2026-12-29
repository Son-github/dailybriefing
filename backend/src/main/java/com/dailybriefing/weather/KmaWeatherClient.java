package com.dailybriefing.weather;

import com.dailybriefing.common.ApiException;
import com.dailybriefing.provider.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class KmaWeatherClient {

  private final ProviderHttp http;
  private final String url, key;
  private final Clock clock;
  private record ForecastKey(KmaWeatherMapper.Grid grid, LocalDateTime base, LocalDateTime hour) {}

  // 같은 발표분도 정각이 지나면 화면에 표시할 예보 시각이 달라진다.
  private final Map<ForecastKey, CompletableFuture<ProviderModels.Weather>> forecasts =
    new LinkedHashMap<>(128, 0.75f, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<ForecastKey, CompletableFuture<ProviderModels.Weather>> entry) {
        return size() > 256;
      }
    };

  public KmaWeatherClient(
    ProviderHttp http,
    @Value("${app.weather-url}") String url,
    @Value("${app.weather-key}") String key,
    Clock clock
  ) {
    this.http = http;
    this.url = url;
    this.key = key;
    this.clock = clock;
  }

  public ProviderModels.Weather get(double lat, double lon) {
    if (http.demo()) return new ProviderModels.Weather(
      21,
      20.0,
      24.0,
      16.0,
      "맑음",
      52,
      10,
      http.meta("샘플 날씨")
    );
    if (lat < 33 || lat > 39 || lon < 124 || lon > 132) throw new ApiException(
      400,
      "WEATHER_REGION",
      "기상청 날씨는 대한민국 지역에서 제공해요."
    );
    ProviderHttp.requireKey(key);
    if (
      java.util.regex.Pattern.compile("%[0-9a-fA-F]{2}").matcher(key).find()
    ) throw new ApiException(
      503,
      "KMA_KEY_ENCODING",
      "기상청 인증키는 Decoding 값을 입력해 주세요."
    );
    if (
      "apihub.kma.go.kr".equals(java.net.URI.create(url).getHost())
    ) throw new ApiException(
      503,
      "KMA_ENDPOINT_MISMATCH",
      "현재 설정은 공공데이터포털 serviceKey 방식이에요."
    );
    var now = LocalDateTime.now(clock);
    var base = KmaWeatherMapper.base(now);
    var grid = KmaWeatherMapper.grid(lat, lon);
    var forecastKey = new ForecastKey(grid, base, now.truncatedTo(ChronoUnit.HOURS));
    var pending = new CompletableFuture<ProviderModels.Weather>();
    CompletableFuture<ProviderModels.Weather> existing;
    // 조회 중인 요청도 공유하되 다른 격자의 HTTP 호출은 막지 않는다.
    synchronized (forecasts) {
      existing = forecasts.putIfAbsent(forecastKey, pending);
    }
    if (existing != null) {
      try {
        return existing.join();
      } catch (CompletionException e) {
        if (e.getCause() instanceof RuntimeException cause) throw cause;
        throw e;
      }
    }
    try {
      var weather = fetch(grid, base, now);
      pending.complete(weather);
      return weather;
    } catch (RuntimeException | Error e) {
      synchronized (forecasts) {
        forecasts.remove(forecastKey, pending);
      }
      pending.completeExceptionally(e);
      throw e;
    }
  }

  private ProviderModels.Weather fetch(
    KmaWeatherMapper.Grid grid, LocalDateTime base, LocalDateTime now
  ) {
    var uri = UriComponentsBuilder.fromUriString(url + "/getVilageFcst")
      .queryParam("serviceKey", "{key}")
      .queryParam("dataType", "JSON")
      .queryParam("numOfRows", 1000)
      .queryParam("pageNo", 1)
      .queryParam("base_date", base.format(DateTimeFormatter.BASIC_ISO_DATE))
      .queryParam("base_time", base.format(DateTimeFormatter.ofPattern("HHmm")))
      .queryParam("nx", grid.nx())
      .queryParam("ny", grid.ny())
      .encode()
      .buildAndExpand(key)
      .toUri();
    // 인증키는 URI를 만들 때 한 번만 인코딩
    var response = http.get("KMA", uri, Map.of()).path("response");
    if (
      response.path("header").path("resultCode").asText().equals("03")
    ) throw new ApiException(
      503,
      "WEATHER_UNAVAILABLE",
      "선택한 지역과 시각의 예보가 아직 없어요."
    );
    ProviderHttp.checkPublicData(response);
    var raw = response.path("body").path("items").path("item");
    var items = ProviderHttp.decode(raw, KmaForecastItem[].class);
    return KmaWeatherMapper.map(
      Arrays.asList(items),
      now,
      new ProviderModels.Meta(
        "기상청 단기예보",
        "LIVE",
        base.atZone(clock.getZone()).toInstant()
      )
    );
  }
}
