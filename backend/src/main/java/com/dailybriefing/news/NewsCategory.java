package com.dailybriefing.news;

import com.dailybriefing.common.ApiException;

// 네이버 뉴스 검색은 카테고리 필터가 없어 검색어로 구분
public enum NewsCategory {
  IT("IT"),
  ECONOMY("경제"),
  SOCIETY("사회"),
  WORLD("국제"),
  SPORTS("스포츠");

  private final String query;

  NewsCategory(String query) {
    this.query = query;
  }

  public String query() {
    return query;
  }

  public static NewsCategory parse(String value) {
    try {
      return valueOf(value);
    } catch (RuntimeException e) {
      throw new ApiException(
        400,
        "CATEGORY_INVALID",
        "지원하는 뉴스 카테고리를 선택해 주세요."
      );
    }
  }
}
