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
GitHub Actions (ubuntu-latest), MySQL 8.4 컨테이너 기준이에요. 데이터는 회원 20,000 · 스터디 1,000 · 학습 기록 600,000건(최근 60일)이고, JDBC 배치로 24.4초 만에 넣었어요. 각 방식을 10회 반복했고 워밍업 2회는 뺐어요. ([실행 기록](https://github.com/Neatd/studyon/actions/runs/49042196772))

| 방식 | 주간 랭킹 p50 / p95 (기록 7만 건) | 월간 랭킹 p50 / p95 (기록 30만 건) |
|---|---:|---:|
| ① 예전 쿼리 · 단일 인덱스 (V12) | 153.4 / 164.6 ms | 385.6 / 391.6 ms |
| ② 예전 쿼리 · 커버링 인덱스 | 80.8 / 85.8 ms | 349.2 / 413.7 ms |
| ③ **2단계 쿼리 · 커버링 인덱스 (현재)** | **23.1 / 37.8 ms** | **67.4 / 80.1 ms** |
| ④ 현재 + 60초 캐시 적중 | 0.1 ms 미만 | 0.1 ms 미만 |

**주간 랭킹은 6.6배, 월간 랭킹은 5.7배** 빨라졌어요(p50 기준). 바꾼 쿼리는 예전 쿼리와 순위가 같다는 것도 테스트로 확인했어요.

### 실행 계획으로 본 원인

| 상황 | `study_logs` 접근 방식 | 해석 |
|---|---|---|
| V12 · 월간 | `type=ALL` (59만 행 전체 스캔) | 기간이 넓으면 옵티마이저가 단일 인덱스를 포기하고 테이블 전체를 읽는다. |
| V13 · 예전 쿼리 | `range` + `Using index` | 커버링 인덱스로 테이블을 읽지 않는다. 주간은 절반으로 줄었지만, 월간은 30만 행을 `members` 와 조인한 뒤 GROUP BY 하는 비용이 그대로 남는다. |
| V13 · 2단계 쿼리 | `range` + `Using index`, 조인 없음 | 인덱스만으로 회원별 합계를 낸 뒤 상위 20명만 PK 로 닉네임을 찾는다. **개선의 대부분은 조인을 없앤 데서 나왔다.** |

배운 점은 이래요. **인덱스만 추가해서는 월간 랭킹이 10%밖에 빨라지지 않았어요.** 실행 계획을 보고 "무엇을 덜 하게 할지"를 바꾼 쿼리 구조 변경이 결정적이었어요.

남은 과제도 있어요. 여전히 `Using temporary; Using filesort`(합계를 내기 위한 임시 테이블과 정렬)가 남아 있어서 기록이 수백만 건이 되면 다시 느려질 수 있어요. 그때는 날짜별 회원 합계를 미리 쌓아 두는 집계 테이블이 다음 단계예요.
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

## 로그인 사용자 여정 부하 테스트

랭킹은 비로그인 방문자 기준이었어요. 실제 부하의 대부분은 **로그인한 학습자**가 만들고, 게임·분석 기능은
요청할 때마다 기록을 모아 계산하는 구조라(장부 없이 계산, [ARCHITECTURE.md](ARCHITECTURE.md#43-게임--분석-장부-없이-계산))
이 부분이 버티는지 따로 확인해요.

| 항목 | 값 |
|---|---|
| 스크립트 | `docs/loadtest/user-journey.js` |
| 실행 | GitHub Actions **Load test** 워크플로 (수동 실행 또는 스크립트가 바뀌면) |
| DB | MySQL 8.4, 회원 2만 · 학습 기록 60만 건을 먼저 넣음 |
| 서버 제한 | CPU 2개(`taskset`), 힙 525MB — 운영(Lightsail 2GB, 컨테이너 700MB)과 비슷하게 |
| 사용자 | 가상 사용자 최대 100명, 4분 30초 (1분 50명 → 2분 100명 → 1분 유지 → 감소) |
| 한 바퀴 | 대시보드 6개 API 동시 → 1~3초 → 집중 기록 저장 → 1~3초 → 리그·분석·랭킹 → 2~5초 |
| 통과 기준 | 실패율 1% 미만, 읽기 p95 300ms, 쓰기 p95 500ms, 분석·내 게임 p95 800ms, 리그 p95 500ms |

결과 표는 실행 화면의 Summary 와 `loadtest-results` 아티팩트(원본 JSON, 서버 로그)에 남아요.

<!-- LOADTEST_RESULTS -->
첫 측정 결과는 워크플로가 돈 뒤 여기에 기록해요.
<!-- /LOADTEST_RESULTS -->

로컬에서 직접 돌릴 때:

```bash
cd backend && RATE_LIMIT_AUTH=100000 RATE_LIMIT_API=100000 SPRING_PROFILES_ACTIVE=local,loadtest ./gradlew bootRun
k6 run -e BASE_URL=http://localhost:8080 -e PEAK_VUS=50 docs/loadtest/user-journey.js
```
