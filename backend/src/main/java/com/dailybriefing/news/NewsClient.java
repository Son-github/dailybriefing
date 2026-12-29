package com.dailybriefing.news;

import org.springframework.stereotype.Component;

// 뉴스 검색 결과는 화면 표시 전용. AI 분석·학습 입력에서 제외
@Component
public class NewsClient {

  private final NaverNewsClient client;

  public NewsClient(NaverNewsClient client) {
    this.client = client;
  }

  public NewsModels.Page get(NewsCategory category, int start, int display) {
    return client.get(category, start, display);
  }
}
