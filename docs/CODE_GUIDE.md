# 기능별 코드 안내

프론트엔드 경로는 [frontend/src](../frontend/src), 백엔드 경로는 [com/dailybriefing](../backend/src/main/java/com/dailybriefing) 기준입니다.

## 로그인과 계정 전환

[main.tsx](../frontend/src/main.tsx)에서 세션을 복구한 뒤 화면을 엽니다. 서버 데이터는 TanStack Query가 관리하고 로그인 상태와 테마는 Zustand에 둡니다.

- [lib/api.ts](../frontend/src/lib/api.ts)에서 여러 요청이 동시에 401을 받으면 하나의 토큰 갱신 요청을 공유합니다. 로그아웃 전에 시작한 갱신이 늦게 끝나도 이전 세션을 복구하지 않습니다.
- [AuthService](../backend/src/main/java/com/dailybriefing/auth/AuthService.java)는 가입 트랜잭션 안에서 기본 설정과 대시보드를 만듭니다. 갱신 토큰 원문은 쿠키에만 두고 DB에는 해시를 저장합니다.
- 탈퇴 시 비밀번호를 확인한 뒤 사용자 행을 삭제합니다. 연관 데이터는 PostgreSQL의 외래 키에 설정한 `ON DELETE CASCADE`로 정리합니다. [계정 통합 테스트](../backend/src/test/java/com/dailybriefing/AccountIntegrationTest.java)에서 같은 이메일로 다시 가입했을 때 이전 데이터가 남는지도 확인합니다.

## 대시보드 편집

[registry.ts](../frontend/src/features/dashboard/registry.ts)에 위젯별 컴포넌트, 제목, 크기를 모았습니다. 화면과 편집창이 같은 목록을 참조합니다. 새 위젯을 추가할 때는 프론트엔드의 `WidgetType`과 서버의 허용 목록도 함께 확인합니다.

[DashboardEditor](../frontend/src/features/dashboard/DashboardEditor.tsx)는 편집을 시작한 시점의 버전과 초안을 보관합니다. 저장 전에 다른 기기에서 구성이 바뀌면 [DashboardService](../backend/src/main/java/com/dailybriefing/dashboard/DashboardService.java)가 409를 반환합니다. 이때 최신 구성을 불러오면 초안이 사라진다는 안내를 먼저 표시합니다. 사용자가 불러오기를 선택한 뒤에만 초안과 버전을 교체합니다.

위젯 행만 바뀌어도 충돌을 감지할 수 있도록 대시보드의 수정 시각을 함께 갱신합니다. 위젯의 순서와 크기는 컬럼으로, 위젯별 추가 설정은 JSONB로 저장합니다. 비회원의 편집 결과는 해당 브라우저에만 남습니다.

## 날씨와 브리핑

[BriefingService](../backend/src/main/java/com/dailybriefing/briefing/BriefingService.java)는 기온과 강수 확률을 기준으로 안내 문구를 고릅니다. 날씨를 조회하지 못해도 나머지 위젯은 독립적으로 동작합니다.

[KmaWeatherClient](../backend/src/main/java/com/dailybriefing/weather/KmaWeatherClient.java)는 기상청 격자, 발표 시각, 표시할 시간대를 기준으로 조회 결과를 공유합니다. 발표 시각이 같아도 정각이 지나면 선택할 예보가 달라질 수 있어 시간대도 포함합니다.

- 같은 조건의 요청이 동시에 들어오면 먼저 시작한 요청의 결과를 기다립니다. 네트워크 응답을 기다리는 동안 다른 격자 조회는 진행할 수 있습니다.
- 실패한 요청은 바로 제거해 다음 요청에서 다시 시도합니다. 최근에 사용한 항목을 프로세스당 최대 256개 보관합니다. 여러 ECS 태스크 사이에는 공유되지 않습니다.
- [회귀 테스트](../backend/src/test/java/com/dailybriefing/ForecastCacheTest.java)는 동일 조건의 호출 횟수, 실패 후 재시도, 격자·발표 시각·정각 경계를 확인합니다.

## 이동과 즐겨찾기

장소 검색, GPS, 지도 선택은 모두 같은 `Place` 형식으로 변환됩니다. [MapPicker](../frontend/src/features/transit/MapPicker.tsx)는 지도를 이동하는 즉시 이전 주소 요청을 취소하고 요청 번호를 갱신합니다. 늦게 도착한 응답이 새 좌표의 주소를 덮어쓰지 않도록 하기 위해서입니다.

경로는 소요 시간을 초 단위로 비교하고 동률이면 환승 횟수와 거리 순으로 선택합니다. 즐겨찾기에는 출발지와 도착지를 저장합니다. 다시 열면 현재 경로를 조회합니다. 순서 변경과 탈퇴가 겹치는 경우 같은 사용자 행을 잠급니다.

[지도 선택 테스트](../frontend/e2e/map-picker.spec.ts)에서는 모의 SDK를 사용합니다. 실기기의 위치 권한, 도메인 등록, 지도 엔진 로딩은 별도 확인이 필요합니다.

## 일정

[CalendarPage](../frontend/src/features/calendar/CalendarPage.tsx)는 공휴일과 개인 일정을 따로 조회합니다. 공휴일 공급자에 장애가 있어도 개인 일정을 볼 수 있습니다. 일정 저장과 삭제가 끝나면 월별 목록과 대시보드의 다가오는 일정을 함께 갱신합니다.

서울 자정을 UTC로 변환하면 날짜가 하루 앞당겨질 수 있어 날짜는 `YYYY-MM-DD`로 전송합니다. 다가오는 일정은 오늘부터 최대 세 건이며 당일에 이미 지난 약속도 포함합니다. 정리 작업은 보관 기준일 이전의 일정만 지웁니다. [일정 통합 테스트](../backend/src/test/java/com/dailybriefing/CalendarIntegrationTest.java)에서 기준일과 사용자별 접근 범위를 확인합니다.

## 뉴스와 환율

[NewsService](../backend/src/main/java/com/dailybriefing/news/NewsService.java)는 다섯 분야를 병렬로 조회하고 분야별로 8초의 제한 시간을 둡니다. 한 분야가 실패해도 나머지 결과는 유지합니다. 뉴스 화면은 첫 다섯 건을 대시보드와 공유하고 더 보기를 눌렀을 때만 다음 결과를 요청합니다. 네이버 뉴스는 화면 표시용이며 장애 분석 입력에는 포함하지 않습니다.

환율은 한국수출입은행 응답에서 쉼표를 제거한 뒤 금액을 `BigDecimal`로 변환합니다. 엔화는 100엔 기준을 유지합니다.

## 오류 처리와 설정

[ProviderHttp](../backend/src/main/java/com/dailybriefing/provider/ProviderHttp.java)에서 외부 요청의 시간 제한과 오류 변환을 처리합니다. [errors.ts](../frontend/src/lib/errors.ts)는 오류 코드와 요청 번호를 바탕으로 점검 방법을 보여 줍니다. 저장 요청은 자동으로 재실행하지 않습니다.

[환경 변수 설정](SETUP.md) · [DB 변경과 검증](TESTING.md) · [배포 후 문제 해결](TROUBLESHOOTING.md)
