package com.dailybriefing.news;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class NewsExecutorConfig {

  @Bean("newsExecutor")
  public ThreadPoolTaskExecutor newsExecutor() {
    var executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(5);
    executor.setMaxPoolSize(5);
    executor.setQueueCapacity(25);
    executor.setThreadNamePrefix("news-provider-");
    executor.setWaitForTasksToCompleteOnShutdown(false);
    return executor;
  }
}
