package com.dailybriefing.calendar;

import java.time.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalendarCleanupService {

  private final CalendarEventRepository repository;
  private final Clock clock;

  public CalendarCleanupService(
    CalendarEventRepository repository,
    Clock clock
  ) {
    this.repository = repository;
    this.clock = clock;
  }

  // 기준일 당일 일정은 보존
  @Transactional
  public int clean() {
    return repository.deleteBefore(cutoff(LocalDate.now(clock)));
  }

  public static LocalDate cutoff(LocalDate today) {
    return today.minusYears(2);
  }
}
