package com.dailybriefing.config;

import java.time.*;
import org.springframework.context.annotation.*;

@Configuration
public class TimeConfig {

  @Bean
  public Clock applicationClock() {
    return Clock.system(ZoneId.of("Asia/Seoul"));
  }
}
