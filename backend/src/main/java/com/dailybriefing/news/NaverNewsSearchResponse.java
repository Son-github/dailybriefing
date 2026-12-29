package com.dailybriefing.news;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record NaverNewsSearchResponse(
  int total,
  int start,
  int display,
  List<NaverNewsResponse> items
) {}
