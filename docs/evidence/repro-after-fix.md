# 재현 기록: 수정 후 (main, 수정 커밋 적용)

- 일시: 2026-12-07 08:36 ~ 08:37 (KST)
- 환경: 수정 전 기록과 같은 localhost 인스턴스와 DB (앱만 수정 코드로 다시 실행)
- 요청 파일: `requests/repro.http` (수정 전과 같은 요청)
- 응답 헤더는 생략하고 상태 코드와 본문만 남겼습니다.

## PFV-2026-001
같은 견적 접수(`preferences.totalCaption = "#{7 * 6}"`) 후 영수증 조회:

```
GET /api/portal/receipts/d59fa869-0e89-4637-86bc-8bc474f63738
HTTP/1.1 200
{"id":"d59fa869-0e89-4637-86bc-8bc474f63738","state":"READY","total":1000.00,"caption":"재현 공급사: 1000.00 KRW"}
```
결과: 공급사의 `totalCaption`은 무시되고 조직 템플릿이 쓰였으며, 식은 평가되지 않았습니다. 정상 견적 문구 생성도 유지됩니다. **수정 확인.**

## PFV-2026-002
실행 재현을 하지 않았으므로 수정 후 요청도 보내지 않았습니다. `AggregateQueryTest`, `ReportExportServiceTest`, `ReportRequestTest`로만 확인했습니다.

## PFV-2026-003
```
GET /api/documents/9/preview   (하늘 테크 READER)
HTTP/1.1 404
{"error":"Resource not found"}
```
결과: 다른 조직 문서 미리보기가 상세 조회와 같이 404입니다. **수정 확인.**

## PFV-2026-004
```
GET /api/suppliers/export.csv
HTTP/1.1 200
id,name,contact_email,category,status
"6fe50bdd-c778-4724-90b5-214d1e557a3e","'=1+2","poc@example.test","OFFICE","ACTIVE"
"9a29a7e8-13f8-4501-9f96-b2ff06f5db0e","'=1+2","poc@example.test","OFFICE","ACTIVE"
"d257b767-0015-4bd9-a6f1-3a77df1625b3","'=1+2","poc@example.test","OFFICE","ACTIVE"
"3c4258d8-457b-4786-9e80-484cf3cec979","'=1+2","poc@example.test","OFFICE","ACTIVE"
"e14e7ba2-f569-36e2-893c-aa29f520ee6b","Supply Partner 1","sales1@hanul.example","HARDWARE","ACTIVE"
...
```
결과: 수식 시작 문자 앞에 작은따옴표가 붙고, 일반 거래처 행은 그대로입니다. **수정 확인.** (이번 실행 중 등록 요청이 한 번 더 실행되어 본인이 만든 거래처가 총 4건이 되었습니다.)

## PFV-2026-005
```
GET /api/support/bundle   (MANAGER)
HTTP/1.1 200
{"service":"procureflow","javaVersion":"26.0.2.1","databaseVersion":"17.12","driver":"42.7.11"}
```
결과: `databaseUrl`과 `workingDirectory`가 빠지고 버전 정보만 반환됩니다. **수정 확인.**
