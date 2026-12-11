# 성능: 대용량 데이터에서 랭킹 쿼리

## 왜 랭킹인가

랭킹(`/api/rankings/*`)은 로그인하지 않은 방문자도 보는 화면입니다. 그런데 기간 안의 **모든 학습 기록을 회원·스터디별로 합산**해야 해서 서비스에서 가장 무거운 읽기예요.
기록이 쌓일수록 느려지는 구조라, 사용자가 많아졌을 때를 가정하고 미리 측정했습니다.

## 바꾼 것

| 단계 | 내용 |
|---|---|
| ① 예전 (V12) | `study_logs JOIN members` 후 `GROUP BY m.id, m.nickname` · `started_at` 단일 인덱스 |
| ② 인덱스 | `(started_at, member_id, focus_seconds)` 커버링 인덱스 추가 (V13). 기간으로 범위를 좁힌 뒤 테이블을 읽지 않고 인덱스만으로 합산 |
| ③ 2단계 쿼리 (현재) | `study_logs` 만으로 회원별 합계 상위 20명 → 닉네임은 20건만 PK 조회 (`StudyLogRepository.rankMemberTotals`) |
| ④ 캐시 | 같은 (기간, 개수) 요청은 Caffeine 에서 60초 동안 응답 (`@Cacheable("rankings")`) |

③은 ①과 **같은 순위**를 내는지 측정 테스트 안에서 함께 검증합니다. 동점이면 둘 다 id 오름차순으로 정렬해요.

## 측정 방법

- `backend/src/test/java/com/studyon/perf/RankingBenchmarkTest.java` (`./gradlew perfTest`, Docker 필요)
- Testcontainers 로 **MySQL 8.4** 를 띄우고, `BulkSeeder` 로 데이터를 넣어요.
  - 규모: 회원 20,000 · 스터디 1,000 · 학습 기록 600,000건 (최근 60일)
  - 분포: 회원 30%가 기록의 대부분을 만드는 롱테일 분포. 시드를 고정해 매번 같은 데이터가 만들어져요.
  - JPA 대신 JDBC 배치 INSERT(`rewriteBatchedStatements=true`)를 써요.
- 주(WEEK)·월(MONTH) 기간마다 ①~④를 워밍업 2회 뒤 10회 반복하고 p50/p95 를 기록해요. 실행 계획(`EXPLAIN`)도 함께 남겨요.
- GitHub Actions **Performance** 워크플로에서 실행돼요.
  - 언제: 마이그레이션, 학습 기록 코드, 측정 코드가 바뀌어 push 될 때나 수동 실행할 때
  - 결과: 실행 화면의 Summary 와 `perf-results` 아티팩트

## 결과

<!-- PERF_RESULTS -->
> 첫 측정 결과는 Performance 워크플로를 실행한 뒤 이 자리에 채워집니다.
<!-- /PERF_RESULTS -->

## 해석할 때 주의할 점

- CI 러너는 공유 자원이라 절대값은 실행마다 조금씩 달라요. **같은 실행 안에서의 상대 비교**를 봐 주세요.
- 실제 서버(Lightsail 2GB)의 MySQL 은 버퍼 풀이 작아서 디스크를 더 읽을 수 있어요. 그래서 인덱스의 효과는 운영 환경에서 더 크게 나타날 수 있어요.
- 캐시를 쓰면 랭킹이 최대 60초 늦게 반영돼요. 랭킹 화면에서는 문제없는 지연이라 이 방식을 골랐어요.

## 직접 부하를 걸어 보기 (k6)

```bash
# 1) 대량 데이터로 로컬 서버 실행 (H2 메모리 DB: 데이터 생성에 1~2분)
cd backend && SPRING_PROFILES_ACTIVE=local,loadtest ./gradlew bootRun
#    규모 조절: --args='--loadtest.members=5000 --loadtest.study-logs=100000'

# 2) 다른 터미널에서 (k6 설치: brew install k6)
k6 run -e BASE_URL=http://localhost:8080 docs/loadtest/ranking.js
```

`docs/loadtest/ranking.js` 는 비로그인 방문자 100명이 2분 동안 랭킹·스터디 목록·접속 수 API 를 1초에 한 번씩 부르는 상황을 재현해요.
p95 300ms 미만, 실패율 1% 미만을 통과 기준으로 둬요. 로컬에서도 IP 당 분당 300회 요청 제한이 걸리니, 측정할 때는 `RATE_LIMIT_API` 를 크게 잡아 주세요.
