#!/usr/bin/env python3
"""JFR CPU 샘플을 "어디에 CPU 를 쓰나"로 묶어 마크다운 표로 낸다 (처리 한계 측정 Summary 용).

입력: jfr print --events jdk.ExecutionSample --stack-depth 96 <file.jfr> 의 출력 (표준 입력)
- 영역별: 샘플마다 스택 위(가장 안쪽)에서부터 내려가며, JDK 내부(java.*·jdk.*·sun.*)는 건너뛰고
  처음 만나는 라이브러리/우리 코드의 영역에 1 을 준다 ("이 영역 코드가 직접 쓴 CPU")
- API 별: 요청 처리 스레드(http-nio-*)의 샘플에서 컨트롤러 메서드를 찾아 그 요청 전체가 쓴 CPU 를 센다
"""
import re
import sys
from collections import Counter

AREAS = [
    ("org.hibernate.", "Hibernate (JPA)"),
    ("com.mysql.", "MySQL 드라이버"),
    ("com.zaxxer.hikari.", "커넥션 풀 (Hikari)"),
    ("com.fasterxml.jackson.", "JSON 변환 (Jackson)"),
    ("tools.jackson.", "JSON 변환 (Jackson)"),
    ("org.springframework.security.", "Spring Security"),
    ("com.nimbusds.", "JWT 검증 (Nimbus)"),
    ("io.micrometer.", "지표 (Micrometer)"),
    ("ch.qos.logback.", "로그 (Logback)"),
    ("org.slf4j.", "로그 (Logback)"),
    ("org.apache.catalina.", "Tomcat"),
    ("org.apache.coyote.", "Tomcat"),
    ("org.apache.tomcat.", "Tomcat"),
    ("org.springframework.web.", "Spring MVC"),
    ("org.springframework.transaction.", "트랜잭션 (Spring)"),
    ("org.springframework.orm.", "트랜잭션 (Spring)"),
    ("org.springframework.data.", "Spring Data"),
    ("org.springframework.aop.", "AOP·프록시 (Spring)"),
    ("org.springframework.cache.", "캐시"),
    ("com.github.benmanes.caffeine.", "캐시"),
    ("org.springframework.", "Spring (기타)"),
    ("com.studyon.", "우리 코드 (com.studyon)"),
]
JDK = ("java.", "jdk.", "sun.", "javax.", "jakarta.")
CONTROLLER = re.compile(r"^(com\.studyon\.[\w.]*Controller)(?:\$\$[\w$]*)?\.(\w+)\(")  # 스프링 프록시 이름도


def area_of(frame):
    for prefix, name in AREAS:
        if frame.startswith(prefix):
            return name
    return None if frame.startswith(JDK) else "기타 라이브러리"


def main():
    areas, endpoints = Counter(), Counter()
    total = http_total = 0
    thread, frames, in_stack = "", [], False
    for raw in sys.stdin:
        line = raw.strip()
        if line.startswith("sampledThread"):
            thread = line
        elif line.startswith("stackTrace = ["):
            frames, in_stack = [], True
        elif in_stack and line == "]":
            in_stack = False
            total += 1
            areas[next((a for a in map(area_of, frames) if a), "JDK 만 (GC·JIT 보조 등)")] += 1
            if "http-nio" in thread:
                http_total += 1
                found = next((m for m in map(CONTROLLER.match, frames) if m), None)
                if found:
                    endpoints[f"{found.group(1).rsplit('.', 1)[1]}.{found.group(2)}"] += 1
        elif in_stack and line and line != "...":
            frames.append(line)
    if total == 0:
        print("CPU 샘플이 없어요.")
        return
    out = [f"CPU 샘플 {total:,}개 (요청 처리 스레드 {http_total:,}개)", "", "| 영역 | 샘플 | 비율 |", "|---|---:|---:|"]
    out += [f"| {name} | {n:,} | {n * 100 / total:.1f}% |" for name, n in areas.most_common(14)]
    if endpoints:
        out += ["", "요청 처리 스레드 기준, API 별 (그 요청 전체가 쓴 CPU)", "", "| API | 샘플 | 비율 |", "|---|---:|---:|"]
        out += [f"| `{name}` | {n:,} | {n * 100 / max(http_total, 1):.1f}% |" for name, n in endpoints.most_common(12)]
    print("\n".join(out))


if __name__ == "__main__":
    main()
