# Daily Briefing

출근 전에 날씨와 이동 경로를 확인하고, 오늘 일정과 관심 뉴스를 한 화면에서 볼 수 있는 개인화 대시보드입니다. 자주 쓰는 위젯만 골라 순서를 바꾸면 다음 로그인 때도 같은 구성이 열립니다.

[서비스 열기](https://www.dailybriefing-son.site) · [로컬 실행](#로컬-실행) · [설계와 운영](docs/ARCHITECTURE.md) · [문제 해결 기록](docs/TROUBLESHOOTING.md)

- **구현 범위** React 대시보드, Spring Boot API, PostgreSQL 데이터 모델, Terraform 인프라, GitHub Actions 배포, 장애 알림
- **운영 목표** 외부 API 하나가 느려져도 다른 정보를 볼 수 있고, 시연 사이에는 정적 화면만으로 서비스를 체험할 수 있게 설계했습니다.

![개인 대시보드에서 출근길과 다가오는 일정 세 건을 확인하는 화면](docs/assets/dashboard-personal.png)

가상 계정으로 로컬에서 촬영한 화면입니다. 뉴스와 외부 정보는 예시 데이터입니다. 서비스가 샘플 모드일 때는 로그인과 서버 저장이 제한됩니다. [모바일 화면](docs/assets/dashboard-personal-mobile.png) · [위젯 편집](docs/assets/editor-mobile.png)

## 핵심 설계

| 해결할 문제 | 구현과 확인 방법 |
| --- | --- |
| 배포 이후 실행 모드가 샘플로 돌아감 | Terraform과 배포 워크플로의 파일 관리 범위를 나누고 [구성 검사](scripts/check-infra.py)를 추가했습니다. |
| 같은 지역의 예보를 두 번 요청함 | 브리핑과 날씨 위젯이 진행 중인 조회까지 공유합니다. [테스트](backend/src/test/java/com/dailybriefing/ForecastCacheTest.java)에서 같은 조건의 요청 두 건이 외부 호출 한 건으로 처리되는지 확인합니다. |
| 두 기기에서 편집한 위젯이 덮어써짐 | 저장 버전이 다르면 서버가 409를 반환합니다. [브라우저 테스트](frontend/e2e/platform.spec.ts)에서 최신 구성을 불러와 다시 편집하고 저장하는 과정을 검증합니다. |

<details>
<summary>기능별 사용 방법</summary>

| 기능 | 사용자 경험 |
| --- | --- |
| 개인 대시보드 | 위젯 선택·삭제·순서 저장. 데스크톱 드래그 앤 드롭, 모바일 위/아래 이동, 키보드 조작 |
| 날씨·환율 | 기본 지역과 현재 위치 날씨, 통화별 값·변동·업데이트 시각, 데이터 출처 표시 |
| 뉴스 | IT·경제·사회·국제·스포츠별 탐색과 더 보기, 분야별 실패 격리, 원문 연결 |
| 이동 | 장소 검색·현재 위치·지도 핀 선택, 좌표 대신 주소, 제공 경로 중 최단 소요시간 1개, 즐겨찾기 |
| 개인 일정 | 월간 달력·모바일 일정 목록, 다가오는 일정 3개, 계정별 CRUD |
| 계정·설정 | 가입·로그인·온보딩, 지역·관심 뉴스·테마, 비밀번호 변경·탈퇴 |
| 오류 안내 | 원인·해결 단계·오류 코드·요청 번호, 위젯별 로딩·오류·빈 상태·재시도 |

</details>

## 클라우드 아키텍처

![브라우저에서 CloudFront, ECS, RDS까지의 요청 경로](docs/assets/architecture/cloud-architecture.png)

정적 화면은 CloudFront와 비공개 S3에서 제공합니다. 같은 도메인의 `/api/*` 요청은 ALB를 거쳐 사설 서브넷의 ECS Fargate로 전달됩니다. 앱은 RDS PostgreSQL에 연결하고 외부 데이터는 NAT Gateway를 통해 조회합니다.

ALB는 두 가용 영역을 사용합니다. 시연 비용을 줄이기 위해 앱 태스크, NAT Gateway, DB는 각각 한 가용 영역에 두었습니다. 해당 영역에 문제가 생기면 앱과 DB의 자동 전환은 지원하지 않습니다.

[서브넷·보안 그룹·인증서 상세](docs/ARCHITECTURE.md) · [구성도 원본](docs/assets/architecture/cloud-architecture.svg)

## 배포 구조

![앱 배포와 인프라 변경 절차](docs/assets/architecture/delivery-architecture.png)

| 워크플로 | 동작 |
| --- | --- |
| `verify` | Frontend 검사·테스트·빌드, Backend / PostgreSQL 통합 테스트, Docker·브라우저 검증, AIOps Mock 테스트 |
| `terraform-check` | AWS 자격증명 없이 fmt·초기화·validate·구조 검사 |
| `frontend-deploy` | main의 Frontend 변경 → 빌드 → 정적 파일 업로드 → 진입 문서 캐시 무효화 → 샘플 체험 동작 확인 |
| `backend-deploy` | main의 Backend 관련 변경 → 테스트 → amd64 이미지 → ECR. 별도 스위치 활성화 시 ECS 배포·API 동작 확인·LIVE 전환 |
| `runtime-config` | 수동 실행으로 API 검증 후 LIVE 전환, 또는 STATIC_DEMO 전환. 이미지 빌드나 ECS 재배포 없음 |

GitHub Actions는 OIDC로 임시 권한을 받고, 인프라 변경은 운영자가 Terraform 계획을 검토한 뒤 적용합니다. 백엔드는 ECR 이미지의 digest를 고정합니다. 배포 후에는 서비스가 안정 상태여도 태스크 정의가 이전 버전으로 돌아갔다면 실패로 처리합니다.

[배포 설정](docs/DEPLOYMENT.md) · [배포 스크립트](scripts/deploy-backend.py) · [롤백 감지 테스트](scripts/test-deploy-backend.py)

## 운영 중 해결한 문제

### Terraform 적용 후 LIVE 화면이 샘플로 바뀐 문제

API 상태는 정상이었지만 브라우저가 읽은 `runtime-config.json`은 초기 샘플 설정이었습니다. 배포 워크플로가 내용을 바꾼 뒤에도 Terraform이 S3 객체의 메타데이터를 갱신하면서 초기 파일을 다시 올릴 수 있었습니다.

[Terraform](infra/modules/frontend/main.tf)은 최초 생성만 맡고 이후 내용과 메타데이터는 [실행 설정 워크플로](.github/workflows/runtime-config.yml)가 관리하도록 분리했습니다. 정적 파일 배포에서도 이 파일을 제외했습니다. 대신 실행 모드와 공개 지도 키가 맞는지는 설정 배포 단계에서 확인합니다.

### 로그아웃 시 간헐적으로 발생한 403

다른 탭에서 CSRF 쿠키가 갱신되면 메모리에 저장한 이전 토큰과 일치하지 않았습니다. [요청 처리 코드](frontend/src/lib/api.ts)에서 변경 요청 직전에 토큰을 조회하고 동시에 시작한 요청만 결과를 공유하도록 바꿨습니다. [회귀 테스트](frontend/src/test/logout.test.tsx)는 쿠키가 바뀐 뒤 로그아웃이 성공하고 개인 캐시가 비워지는지 확인합니다.

### 지도 SDK가 로드된 뒤에도 지도가 열리지 않은 문제

카카오 SDK가 추가로 요청하는 지도 엔진 주소가 CSP 허용 목록에서 빠져 있었습니다. 해당 CDN을 허용하고 [지도 선택창](frontend/src/features/transit/MapPicker.tsx)에 초기화 제한 시간을 두었습니다. 스크립트가 이미 있어도 엔진 로딩이 끝나지 않으면 재시도할 수 있습니다.

[증상별 확인 절차](docs/TROUBLESHOOTING.md)

## 장애 분석과 알림

![오류 수집과 선택적 AI 분석, 반복 오류 집계 경로](docs/assets/architecture/aiops-architecture.png)

오류 코드와 예외 종류로 먼저 분류하고, AI 분석을 켜면 민감한 정보를 제거한 뒤 원인 후보와 점검 순서를 요청합니다. 예를 들어 `DATABASE_CONNECTION_ERROR`와 `JDBCConnectionException`이 함께 기록된 사례에서 모델은 연결 획득 실패 가능성을 제시하고 예외 원인, DB 연결 수, 배포 설정을 차례로 확인하도록 안내했습니다.

동일 오류가 3분 안에 10번 발생하면 10번째부터 10분 동안 묶어 요약합니다. AI 호출이 실패하거나 분석 한도를 소진하면 규칙 기반 알림을 사용합니다. 알림 자체의 일일 한도는 별도로 적용합니다.

**검증 범위** 2026년 10월 29일 합성 오류 6종을 CloudWatch에 입력해 AI 응답 처리와 SNS 게시까지 확인했습니다. 실제 메일 수신, 폭주 시 요약 발송, 운영 장애 복구는 이 시험에 포함되지 않았습니다.

[사례별 분석과 한계](docs/AIOPS_OPERATIONAL_TEST_REPORT.md) · [설정과 운영](docs/AIOPS.md)

## 비용 관리와 복원

시연을 마치면 먼저 샘플 모드로 전환하고 오류 수집을 멈춥니다. 이후 DB 최종 스냅샷을 남기고 실행 리소스를 제거합니다. 재개할 때는 스냅샷으로 DB를 복원하고 새 ALB에 맞춰 API 도메인을 갱신합니다.

| 구분 | 리소스 |
| --- | --- |
| 중단 중에도 유지 | CloudFront, S3, ECR, ACM, VPC, 보안 그룹, Terraform 상태, DB 스냅샷 |
| 재개 시 다시 생성 | NAT Gateway와 EIP, ALB, ECS, RDS, 활성화한 AIOps 리소스 |

로컬에서는 단계 전환과 저장된 계획의 삭제 범위를 검사했습니다. 실제 AWS 복원 시간과 월 절감액은 측정하지 않았습니다. [중단·재개 절차](docs/INTERVIEW_OPERATIONS.md) · [비용과 복구 확인 항목](docs/ARCHITECTURE.md#비용과-복구-확인-항목)

## 기술 스택

| 영역 | 기술 |
| --- | --- |
| Frontend | React 19 · TypeScript · Vite 7 · React Router · Tailwind CSS 4 · Radix UI · dnd-kit |
| State | TanStack Query · Zustand |
| Backend | Java 21 · Spring Boot 3.5 · Spring Security · JPA · Actuator · springdoc |
| Database | PostgreSQL 17 · Flyway V1–V8 |
| Cloud / Delivery | AWS S3 · CloudFront · ECS Fargate · ECR · ALB · RDS · NAT · ACM · SSM / Secrets Manager · CloudWatch · Terraform · GitHub Actions |
| Test | JUnit · Spring Boot Test · Testcontainers PostgreSQL · Vitest · Testing Library · Playwright |
| AIOps | Python Lambda · EventBridge · DynamoDB · SNS · OpenAI API |

[기능별 코드 안내](docs/CODE_GUIDE.md) · [외부 API와 환경 변수](docs/SETUP.md)

## 로컬 실행

필수: Docker Engine + Compose. 개별 개발은 Node.js 22.13+ / Java 21을 사용합니다.

```bash
cp .env.example .env
# .env의 DB_PASSWORD / JWT_SECRET을 로컬 전용 값으로 변경
# 외부 API 키 없이 시작하려면 DATA_MODE=DEMO 유지
docker compose up --build -d --wait
```

접속: **http://localhost:5173**. Compose는 Frontend·Spring Boot·PostgreSQL을 실행하고 Flyway가 스키마를 구성합니다. backend와 DB는 기본 설정에서 host port를 공개하지 않습니다. DEMO 정보와 별개로 계정·일정·설정은 로컬 PostgreSQL에 저장됩니다.

```bash
docker compose logs --tail=100 backend
docker compose down
```

`down`은 named volume을 유지합니다. `down -v`는 계정과 개인 데이터를 지우므로 일상 종료에 사용하지 않습니다. 로컬 `.env`·실제 tfvars·State·계획 파일은 Git에서 제외합니다.

[개별 개발 모드·환경변수·API 키 설정](docs/SETUP.md)

## 테스트

```bash
# Frontend
npm --prefix frontend ci
npm --prefix frontend run lint
npm --prefix frontend run typecheck
npm --prefix frontend test
npm --prefix frontend run build

# Backend — Docker 실행 필요. PostgreSQL을 H2로 대체하지 않음
./backend/gradlew -p backend test integrationTest bootJar

# 로컬 운영 도구 — AWS/실제 AI 호출 없음
python3 scripts/test-interview.py
python3 scripts/test-deploy-backend.py
python3 scripts/test-check-deploy-env.py
python3 scripts/test-set-runtime.py
```

CI에서는 Compose 실행, 데스크톱·모바일 Playwright 테스트, AIOps 모의 테스트도 수행합니다. 외부 API와 실제 AWS 알림 연동은 별도 검증 대상입니다. 실행 결과는 [GitHub Actions](https://github.com/Son-github/dailybriefing/actions)에서 확인할 수 있습니다.

[테스트별 결과와 검증 범위](docs/TESTING.md)

## 디렉터리 구성

```text
frontend/src/       # auth · dashboard · transit · calendar · news · profile
backend/src/        # feature 중심 API / service / persistence / provider
infra/              # 단일 Main State, 9개 서비스 모듈, ACM·면접 운영 모드
infra/bootstrap/    # State용 S3의 별도 Root
lambda/aiops/       # 선택적 장애 분류·마스킹·분석·알림
scripts/            # 배포 검사·런타임 설정·중단/재개·검증 도구
docs/               # 실행·배포·운영·검증 문서와 아키텍처 원본
```

[아키텍처 그림 원본과 아이콘 출처](docs/assets/architecture/README.md)
