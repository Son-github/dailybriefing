package com.dailybriefing.provider;

import java.util.Map;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** CloudFront 경유 상태 확인용. 내부 헬스 체크 결과는 비공개. */
@RestController
public class AvailabilityController {

  private final HealthEndpoint health;

  public AvailabilityController(HealthEndpoint health) {
    this.health = health;
  }

  @GetMapping("/api/v1/health")
  public ResponseEntity<Map<String, String>> get() {
    boolean up = Status.UP.equals(health.health().getStatus());
    return ResponseEntity.status(up ? 200 : 503)
      .cacheControl(CacheControl.noStore())
      .body(Map.of("status", up ? "UP" : "DOWN"));
  }
}
