package com.dailybriefing.weather;

import com.dailybriefing.provider.ProviderModels;
import org.springframework.stereotype.Component;

@Component
public class WeatherClient {

  private final KmaWeatherClient client;

  public WeatherClient(KmaWeatherClient client) {
    this.client = client;
  }

  public ProviderModels.Weather get(double lat, double lon) {
    return client.get(lat, lon);
  }
}
