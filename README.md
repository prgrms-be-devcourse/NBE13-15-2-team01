# 티켓 예매 시스템 (Ticketing)

공연 정보를 조회하고, 회차와 좌석을 선택해 예매·취소할 수 있는 REST API 서버입니다.
NBE13-15 2차 팀 프로젝트 (team01)
자리있조

## 프로젝트 소개

- 회원가입·로그인과 JWT 인증(access 15분, refresh 7일)을 지원합니다.
- 공연 목록과 상세 정보를 조회하고, 관리자는 KOPIS 공연 정보를 가져오거나 공연·회차를 직접 등록·수정·삭제합니다.
- 회차(날짜·시간)별 좌석을 확인하고 예매합니다.
- 같은 좌석의 중복 예매를 DB 제약으로 막습니다.
- 한 회원은 한 회차당 최대 3매까지 예매할 수 있습니다.
- 예매는 PENDING으로 시작하며, 15분 안에 모의 결제를 하면 CONFIRMED가 되고 넘기면 자동 취소됩니다.
- 예매 내역 조회와 취소, 공연 찜을 지원합니다.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 4.1.2 |
| Build | Gradle |
| DB | MySQL 8 (Docker) |
| ORM | Spring Data JPA (Hibernate) |
| Security | Spring Security (BCrypt), JWT (jjwt 0.13.0) |
| Cache·락 | Redis (선택, 기본 꺼짐): 좌석 캐시, 회원 락, 좌석 문지기 |
| 외부 연동 | KOPIS 공연 API |
| API 문서 | springdoc-openapi 3.2.0 (Swagger UI) |

## 시작하기

### 1. 사전 준비

- JDK 21
- Docker

### 2. MySQL 실행

```
docker run -d --name ticketing-db -p 3306:3306 -e MYSQL_ROOT_PASSWORD=<root 비밀번호> -e MYSQL_DATABASE=ticketing mysql:8
```

이미 컨테이너가 있다면 아래 명령으로 시작합니다.

```
docker start ticketing-db
```

### 3. DB 계정 생성

컨테이너에 접속합니다.

```
docker exec -it ticketing-db mysql -uroot -p
```

아래 SQL을 실행합니다. (`docs/sql/mysql-setup.sql`의 `%` 계정 부분과 같습니다)

```sql
CREATE DATABASE IF NOT EXISTS ticketing;
CREATE DATABASE IF NOT EXISTS ticketing_test;
CREATE USER IF NOT EXISTS 'ticketing'@'%' IDENTIFIED BY 'ticketing1234';
GRANT ALL PRIVILEGES ON ticketing.* TO 'ticketing'@'%';
GRANT ALL PRIVILEGES ON ticketing_test.* TO 'ticketing'@'%';
FLUSH PRIVILEGES;
```

`ticketing_test`는 `./gradlew test`가 쓰는 테스트 전용 DB입니다. 이 DB에 권한이 없으면 테스트가 한꺼번에 실패합니다.

계정 호스트는 반드시 `%`여야 합니다. `localhost`로 만들면 Docker 환경에서 접속이 거부됩니다.

### 4. 환경 변수

프로젝트 루트에 `.env`를 만들어 값을 지정합니다. `.env.example`을 복사해서 시작하세요. `.env`는 Git에 올리지 않습니다.

| 변수 | 필수 | 설명 |
|---|---|---|
| `JWT_SECRET` | 필수 | JWT 서명 키. 기본값이 없어 설정하지 않으면 앱이 실행되지 않습니다. 32byte 이상 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | 선택 | 기본값은 위에서 만든 `ticketing` / `ticketing1234` 계정입니다. |
| `KOPIS_SERVICE_KEY` | 선택 | KOPIS 가져오기(관리자)에 필요한 인증키. 발급받은 키를 각자 `.env`에 넣습니다. |
| `REDIS_ENABLED` | 선택 | `true`일 때만 Redis 캐시를 사용합니다. 기본값은 `false`입니다. |
| `REDIS_HOST`, `REDIS_PORT` | 선택 | Redis 접속 정보 (기본 `localhost:6379`) |

KOPIS 키는 코드에 넣거나 저장소에 올리지 않습니다.

### 5. 애플리케이션 실행

```
./gradlew bootRun
```

Windows에서는 `gradlew.bat bootRun` 또는 IntelliJ에서 `TicketingApplication`을 실행합니다.

테이블은 앱 실행 시 `schema.sql`로 자동 생성됩니다.

### 6. 샘플 데이터 (선택)

docs/sql/seed-data.sql을 실행하면 샘플 계정, 공연, 회차, 좌석이 들어갑니다. 

앱 실행 시 자동으로 들어가지 않으므로, 앱을 한 번 실행해 테이블을 만든 뒤 직접 실행합니다.

```
docker exec -i ticketing-db mysql -uticketing -pticketing1234 ticketing < docs/sql/seed-data.sql
```

| 계정 | 역할 |
|---|---|
| admin@ticketing.com | ADMIN |
| user1@ticketing.com | USER |
| user2@ticketing.com | USER |


### 7. 확인

-화면: http://localhost:8080/

-Swagger UI: http://localhost:8080/swagger-ui.html

-OpenAPI JSON: http://localhost:8080/v3/api-docs/v1


-Swagger에서 인증이 필요한 API는 로그인 응답의 accessToken을 Authorize에 넣고 호출합니다.

-로그인 상태(refresh 토큰)는 서버 메모리에 저장되므로, 서버를 재시작하면 다시 로그인해야 합니다.

## 데이터베이스

| 테이블 | 설명 |
|---|---|
| member | 회원 (email 유니크, role: USER / ADMIN) |
| performance | 공연 정보 (KOPIS 공연 ID 기준) |
| schedule | 공연 회차 (OPEN / CLOSED) |
| seat | 회차별 좌석 (회차 내 좌석명 유니크) |
| reservation | 예매 (PENDING / CONFIRMED / CANCELED) |
| reservation_seat | 예매에 포함된 좌석 (1행 = 1좌석) |
| payment | 결제 내역 (예매당 1건, 모의 결제) |
| wish | 회원의 공연 찜 |

### 중복 예매 방지

`reservation_seat.active_seat_id`에 유니크 제약을 둡니다.
진행 중인 예매(PENDING, CONFIRMED)에는 `seat_id` 값을, 취소되면 `NULL`을 저장하므로 같은 좌석에 활성 예매가 둘 이상 생길 수 없습니다.

### 예매·결제 규칙

- 예매는 회차 시작 1개월 전 0시부터 시작 전까지 가능합니다.
- 결제 기한은 예매 후 15분이며, 정각 15분도 만료로 처리합니다. 만료된 예매는 스케줄러(1분 주기)가 취소합니다.
- 결제와 취소는 예매 행에 비관적 락을 걸어 동시에 처리되지 않게 합니다.
- 예매 이력이 있는 회차는 시작 시각 변경과 삭제가 막힙니다(409). 회차가 있는 공연도 삭제할 수 없습니다.

### schema.sql 규칙

- 앱 실행 시마다 실행되므로 `IF NOT EXISTS`를 사용합니다.
- 엔티티를 추가하거나 수정하면 `schema.sql`도 같은 PR에서 수정합니다.
- 이미 생성된 테이블의 컬럼 변경은 반영되지 않습니다. 로컬에서 해당 테이블을 삭제한 뒤 다시 실행하세요.
- 외래키 때문에 삭제 순서는 `payment`, `reservation_seat`, `reservation`, `wish`, `seat`, `schedule`, `performance`, `member`입니다.

## 테스트

```
./gradlew test
```

테스트는 `test` 프로필로 실행되며 별도 DB(`ticketing_test`)를 사용하므로 개발 데이터와 섞이지 않습니다. 현재 182개이며, 만료 경계(14분 59초와 15분 정각), 동시 예매, 회차 삭제 제한, 토큰 만료 경계를 포함합니다. 시간은 `Clock`으로 주입해 고정합니다.

## 에러 응답 형식

모든 예외는 아래 형식으로 응답합니다.

```json
{
  "code": "SEAT_ALREADY_RESERVED",
  "message": "이미 예매된 좌석입니다.",
  "fieldErrors": {}
}
```

| 상태 코드 | 의미 | 예시 |
|---|---|---|
| 400 | 잘못된 요청 | VALIDATION_ERROR |
| 401 | 인증 실패 | LOGIN_FAILED |
| 403 | 권한 없음 | NOT_RESERVATION_OWNER |
| 404 | 대상 없음 | PERFORMANCE_NOT_FOUND |
| 409 | 상태 충돌 | SEAT_ALREADY_RESERVED, TICKET_LIMIT_EXCEEDED |
| 500 | 서버 오류 | INTERNAL_ERROR |

### 새 예외 추가 방법

1. `error` 패키지에 `ErrorCode`안에 해당 코드를 추가합니다. 추가하지 않으면 500으로 응답됩니다.
2. 직접 던지는 에러는 `BusinessException`으로 던집니다.

## 프로젝트 구조

```
src/main/java/com/team01/ticketing
├── global        Security, JWT, Swagger, 캐시 등 공통 설정
├── error         ErrorCode, 예외 클래스, exceptionhandler
├── member        회원·인증
├── performance   공연
├── schedule      회차
├── seat          좌석
├── reservation   예매
├── payment       결제
├── wish          찜
└── kopis         KOPIS 공연 정보 가져오기
```

패키지 구성은 개발 진행에 따라 달라질 수 있습니다.

## 협업 규칙

### 브랜치

- `main`: 최종본
- `dev`: 개발 통합 브랜치
- `<<작업명>/ main>`: 기능 개발 (예: `infra/main`)

`dev` 브랜치가 존재하므로 `dev/...` 형태의 브랜치 이름은 사용할 수 없습니다.

### PR

- `<자신의 작업공간>` 브랜치에서 `dev`로 PR을 보냅니다.
- 최소 1명의 리뷰를 받은 뒤 머지합니다.

### API 규칙

- 경로는 `/api/v1/...` 형태로 통일합니다.
- 공연·회차 등록·수정·삭제와 KOPIS 가져오기는 ADMIN만 호출할 수 있습니다.
- 컨트롤러에 `@Tag`, `@Operation`을 붙여 Swagger 문서를 작성합니다.
- Pageable 파라미터에는 `@ParameterObject`를 붙입니다.

### 공통 규칙

공유 설정 파일(build.gradle, application.yml, schema.sql)은 직접 수정하지 말고 요청
엔티티 추가·수정 시 schema.sql도 같은 PR에서 수정
이미 있는 테이블의 구조 변경은 반영되지 않음 → 로컬에서 해당 테이블 삭제 후 재실행

## 팀원

| 이름 | 담당 |
|---|---|
| 이지원 | 회원/인증 |
| 이제섭 | 공연/회차 |
| 김지호 | 좌석/예매 |
| 맹주석 | 공통/인프라, 결제, 발표자료 |
