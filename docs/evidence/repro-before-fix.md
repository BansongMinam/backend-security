# 재현 기록: 수정 전 (커밋 ea69249)

- 일시: 2026-12-07 08:22 ~ 08:23 (KST)
- 환경: localhost:18080 (`./mvnw spring-boot:run`), PostgreSQL 17.12 (docker compose `db`), 합성 데이터
- 요청 파일: `requests/repro.http` (블록마다 한 번씩 실행)
- 응답 헤더는 생략하고 상태 코드와 본문만 남겼습니다.

## PFV-2026-001
견적 접수 (`POST /api/portal/rfqs/hanul-office-2026/quotes`, 인증 없음, `preferences.totalCaption = "#{7 * 6}"`) 후 영수증 조회:

```
GET /api/portal/receipts/ecf95798-2e3d-4276-95e7-fa1e3bb19349
HTTP/1.1 200
{"id":"ecf95798-2e3d-4276-95e7-fa1e3bb19349","state":"READY","total":1000.00,"caption":"42"}
```
결과: 공급사가 보낸 문자열이 SpEL로 평가되어 `42`가 저장되었습니다. **재현됨.**

## PFV-2026-002
과제 규칙(SQL 항목은 정적 호출 경로·mock 테스트 우선)에 따라 요청을 보내지 않았습니다. **정적 분석과 단위 테스트로만 확인, 실행 재현은 하지 않음.**

## PFV-2026-003
하늘 테크 READER 토큰으로 미래 스튜디오 문서(id 9) 조회:

```
GET /api/documents/9
HTTP/1.1 404
{"error":"Resource not found"}

GET /api/documents/9/preview
HTTP/1.1 200
mirae 내부 구매 메모 1

mirae 팀의 내부 일정 및 사무용품 검토 메모 1. 교육용 합성 데이터.
```
결과: 상세는 막히지만 미리보기로 다른 조직 문서 본문이 반환되었습니다. **재현됨.**

## PFV-2026-004
ANALYST가 이름 `=1+2` 거래처 등록 후 READER가 CSV 내보내기:

```
GET /api/suppliers/export.csv
HTTP/1.1 200
id,name,contact_email,category,status
"6fe50bdd-c778-4724-90b5-214d1e557a3e","=1+2","poc@example.test","OFFICE","ACTIVE"
"d257b767-0015-4bd9-a6f1-3a77df1625b3","=1+2","poc@example.test","OFFICE","ACTIVE"
"3c4258d8-457b-4786-9e80-484cf3cec979","=1+2","poc@example.test","OFFICE","ACTIVE"
...
```
결과: 수식 시작 문자가 무력화되지 않고 그대로 나갔습니다. **재현됨.** (재현 시도 중 등록 요청이 세 번 실행되어 본인이 만든 거래처 3건이 생겼습니다.)
스프레드시트에서 실제로 열어 수식 실행을 확인하지는 않았습니다.

## PFV-2026-005
MANAGER 토큰으로 지원 번들 조회:

```
GET /api/support/bundle
HTTP/1.1 200
{"driver":"42.7.11","databaseVersion":"17.12",
 "workingDirectory":"/Users/<user>/Desktop/cording/javaProjects/backend-security",
 "databaseUrl":"jdbc:postgresql://127.0.0.1:55438/procureflow",
 "service":"procureflow","javaVersion":"26.0.2.1"}
```
결과: DB 접속 URL과 서버 작업 디렉터리가 응답에 포함되었습니다. **재현됨.**
