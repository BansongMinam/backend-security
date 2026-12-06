# ProcureFlow 보안 검토 보고서

- 대상: ProcureFlow (원본 커밋 `ea69249` 기준)
- 범위: localhost 실습 인스턴스, 합성 데이터, 본인이 만든 레코드
- 결과: 목표 취약점 5건 수정, 호출 경로별 회귀 테스트 추가, `./mvnw verify` 통과
- 재현 기록: [수정 전](evidence/repro-before-fix.md) · [수정 후](evidence/repro-after-fix.md) · 요청 파일 [`requests/repro.http`](../requests/repro.http)

## 요약

| ID | 제목 | CWE | CVSS 3.1 | 등급 | 재현 상태 |
|---|---|---|---:|---|---|
| PFV-2026-001 | 공개 견적 표시 옵션을 통한 SpEL 템플릿 주입 | CWE-917 | 9.8 | Critical | 재현됨, 수정 확인 |
| PFV-2026-002 | 저장된 보고서 차원을 통한 2차 SQL 주입 | CWE-89 | 8.1 | High | 실행 재현 안 함 (정적 경로 + mock 테스트) |
| PFV-2026-003 | 문서 미리보기의 조직 경계 누락 | CWE-639 | 6.5 | Medium | 재현됨, 수정 확인 |
| PFV-2026-004 | CSV 내보내기 수식 주입 | CWE-1236 | 3.5 | Low | 재현됨 (CSV 출력까지), 수정 확인 |
| PFV-2026-005 | 지원 번들의 내부 시스템 정보 노출 | CWE-497 | 2.7 | Low | 재현됨, 수정 확인 |

---

## PFV-2026-001 공개 견적 표시 옵션을 통한 SpEL 템플릿 주입

- **CWE**: CWE-917 (Expression Language Injection). 원인으로 CWE-915 (외부 입력이 내부 설정 키를 덮어씀)이 함께 있습니다.
- **CVSS 3.1**: 9.8 Critical, `AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H`
  - PR:N: `/api/portal/**`은 로그인 없이 열려 있습니다.
  - UI:N: 사용자 상호작용 없이 예약 작업이 약 2초 안에 처리합니다.
  - C/I/A:H: `StandardEvaluationContext`는 타입 참조(`T(...)`)와 임의 메서드 호출을 허용하므로 앱 프로세스 권한의 코드 실행으로 이어질 수 있습니다. 이 부분은 코드로 판단했고, 과제 규칙에 따라 계산식 이외의 실행은 시도하지 않았습니다.

### 호출 경로
1. `portal/PortalController.submit` (`POST /api/portal/rfqs/{code}/quotes`, 인증 없음)
2. `portal/QuoteRequest.preferences`: 키와 값의 길이만 검사합니다. 키 이름은 제한이 없습니다.
3. `portal/PortalService.submit` → `QuoteRepository.submit`: `preferences`를 그대로 `supplier_quote.preferences`(jsonb)에 저장합니다.
4. `worker/QuoteDocumentWorker.run` (`@Scheduled`): `QuoteRepository.claim()`으로 PENDING 견적을 가져옵니다.
5. `worker/QuoteDocumentAssembler.assemble` → `PresentationOptions.resolve`: 조직 프로필 위에 `putAll(preferences)`를 해서 **공급사가 보낸 `totalCaption`이 조직 템플릿을 덮어씁니다.**
6. `worker/CaptionRenderer.render`: 덮인 문자열을 `SpelExpressionParser` + `StandardEvaluationContext`로 평가합니다.
7. `QuoteRepository.complete` → `quote_document.caption`에 결과 저장 → `GET /api/portal/receipts/{id}`로 공격자가 결과를 읽습니다.

### 공격 전제
- 역할, 조직, 로그인 모두 필요 없습니다. 공개 공고 코드(`GET /api/portal/rfqs`로 확인 가능)만 있으면 됩니다.
- 입력 지점(공개 포털)과 실행 지점(예약 작업)이 비동기로 분리되어 있어 요청 처리 코드만 보면 드러나지 않습니다.
- V4 마이그레이션이 표시 템플릿을 SpEL 형식(`#{#...}`)으로 되돌린 것도 이 경로가 유지된 배경입니다.

### 최소 재현 (부작용 없는 계산식만 사용)
```http
POST http://127.0.0.1:18080/api/portal/rfqs/hanul-office-2026/quotes
Content-Type: application/json

{"supplierName":"재현 공급사","contactEmail":"poc@example.test","total":1000,"preferences":{"totalCaption":"#{7 * 6}"}}
```
약 3초 뒤 응답의 `receipt`로 `GET /api/portal/receipts/{receipt}`를 조회합니다.
- 수정 전 실제 결과: `"caption":"42"`. 공급사 입력이 식으로 평가되었습니다.
- 수정 후 실제 결과: `"caption":"재현 공급사: 1000.00 KRW"`. 조직 템플릿이 쓰였고 식은 평가되지 않았습니다.

### 수정
조치를 두 겹으로 했습니다.
1. 공급사 표시 옵션은 허용 키(`locale`)만 반영합니다. 템플릿과 통화는 조직 설정만 사용합니다.
2. 렌더러에서 식 평가를 없애고 이름 자리표시자만 치환합니다. 기존 데이터 형식 `#{#name}`과 V3 형식 `${name}`을 모두 지원하므로 데이터 마이그레이션이 필요 없습니다.

```diff
--- a/src/main/java/com/acme/procure/worker/PresentationOptions.java
+++ b/src/main/java/com/acme/procure/worker/PresentationOptions.java
 public class PresentationOptions {
+  /** 공급사(비인증 입력)가 바꿀 수 있는 표시 옵션. 템플릿·통화 등 조직 설정은 덮어쓸 수 없다. */
+  static final Set<String> SUPPLIER_OVERRIDABLE = Set.of("locale");
+
   public Map<String, Object> resolve(
       Map<String, Object> defaults, Map<String, Object> preferences) {
     Map<String, Object> resolved = new LinkedHashMap<>(defaults);
-    resolved.putAll(preferences);
+    preferences.forEach(
+        (key, value) -> {
+          if (SUPPLIER_OVERRIDABLE.contains(key)) resolved.put(key, value);
+        });
     return Collections.unmodifiableMap(resolved);
   }
```
```diff
--- a/src/main/java/com/acme/procure/worker/CaptionRenderer.java
+++ b/src/main/java/com/acme/procure/worker/CaptionRenderer.java
-import org.springframework.expression.common.TemplateParserContext;
-import org.springframework.expression.spel.standard.SpelExpressionParser;
-import org.springframework.expression.spel.support.StandardEvaluationContext;
+import java.util.regex.Matcher;
+import java.util.regex.Pattern;
 ...
 public class CaptionRenderer {
-  private final SpelExpressionParser expressions = new SpelExpressionParser();
+  private static final Pattern PLACEHOLDER =
+      Pattern.compile("(?:#\\{#|\\$\\{)([A-Za-z][A-Za-z0-9]*)\\}");

   public String render(String template, Map<String, Object> variables) {
-    StandardEvaluationContext context = new StandardEvaluationContext();
-    variables.forEach(context::setVariable);
-    return expressions
-        .parseExpression(template, new TemplateParserContext())
-        .getValue(context, String.class);
+    Matcher matcher = PLACEHOLDER.matcher(template);
+    StringBuilder out = new StringBuilder();
+    while (matcher.find()) {
+      Object value = variables.get(matcher.group(1));
+      matcher.appendReplacement(
+          out, Matcher.quoteReplacement(value == null ? "" : String.valueOf(value)));
+    }
+    matcher.appendTail(out);
+    return out.toString();
   }
```

### 회귀 테스트
- `worker/CaptionRendererTest`: 조직 템플릿 정상 치환, `${}` 형식 치환, `#{7 * 6}`·`#{#total * 2}`가 평가되지 않음
- `worker/PresentationOptionsTest`: `locale`은 반영, `totalCaption`·`currency`·알 수 없는 키는 무시
- `worker/QuoteDocumentAssemblerTest`: 정상 견적 문구 생성, 악성 `preferences`가 있어도 조직 문구 유지

---

## PFV-2026-002 저장된 보고서 차원을 통한 2차 SQL 주입

- **CWE**: CWE-89 (SQL Injection), 저장 후 재사용되는 2차(second-order) 형태
- **CVSS 3.1**: 8.1 High, `AV:N/AC:L/PR:L/UI:N/S:U/C:H/I:H/A:N`
  - PR:L: ANALYST 또는 MANAGER 역할이 필요합니다.
  - C:H: 조회 조건(`organization_id=?`)은 바깥 쿼리에만 걸려 있어 하위 쿼리로 다른 조직을 포함한 모든 테이블을 읽을 수 있습니다.
  - I:H: 업무 쿼리와 Flyway가 같은 DB 역할(테이블 소유자)을 쓰고, 차원 값 길이가 1500자까지 허용되어 데이터 변경 구문을 덧붙일 여지가 있습니다.
  - **C와 I는 모두 정적 분석으로 판단한 값입니다.** 과제 규칙에 따라 실제로 실행하지 않았으므로 이 점수는 미검증 추정입니다.

### 호출 경로
1. `reporting/ReportController.create` (`POST /api/reports`) → `ReportRequest.dimension`: 길이(1500자)만 검사합니다.
2. `reporting/ReportRepository.save`: `options` jsonb에 `dimension`을 그대로 저장합니다.
3. 미리보기 경로 `ReportController.preview`는 `DimensionCatalog.forPreview`로 허용 목록을 거쳐 안전합니다.
4. **내보내기 경로** `ReportController.export` (`GET /api/reports/{id}/export.csv`) → `ReportExportService.export` → `ReportRepository.dimension`: 저장된 값을 **검증 없이** 꺼냅니다.
5. `reporting/AggregateQuery.execute`: `"SELECT " + dimension + " AS label ..."`처럼 SQL 문자열에 직접 이어 붙여 실행합니다.
6. 결과가 CSV로 공격자에게 반환됩니다.

### 공격 전제
- 자기 조직의 ANALYST 또는 MANAGER 계정이 있어야 합니다.
- 저장(보고서 생성)과 실행(내보내기)이 분리되어 있고, 미리보기는 안전하므로 미리보기만 시험하면 드러나지 않습니다.

### 최소 재현
과제 규칙(SQL 항목은 정적 호출 경로나 mock 기반 단위 테스트 우선)에 따라 **실제 요청은 보내지 않았습니다.** 위 호출 경로와 아래 단위 테스트로 증명합니다.
- `AggregateQueryTest`: mock `JdbcTemplate`으로, 주입 문자열 `(SELECT string_agg(memo, ',') FROM invoice)`가 들어오면 수정 후 코드는 쿼리를 실행하기 전에 400으로 거부하는지 확인합니다.
- `ReportExportServiceTest`: 이미 DB에 저장된 악성 차원 값이 내보내기 경로에서 DB 호출 없이 거부되는지 확인합니다.
- 기대 보안 동작: 저장 단계에서 `400 Invalid request`. 이미 저장된 비정상 정의는 내보내기에서 `400 Unsupported report dimension`이고 SQL은 실행되지 않습니다.

### 수정
1. 입력 단계: `dimension`을 `department|status`로 제한합니다.
2. 실행 단계(실제 방어선): 차원 이름을 고정 컬럼으로 매핑하고, 매핑에 없으면 쿼리 전에 거부합니다. 사용자 문자열은 SQL에 들어가지 않습니다.

```diff
--- a/src/main/java/com/acme/procure/reporting/ReportRequest.java
+++ b/src/main/java/com/acme/procure/reporting/ReportRequest.java
 public record ReportRequest(
-    @NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 1500) String dimension) {}
+    @NotBlank @Size(max = 100) String name,
+    @NotBlank @Pattern(regexp = "department|status") String dimension) {}
```
```diff
--- a/src/main/java/com/acme/procure/reporting/AggregateQuery.java
+++ b/src/main/java/com/acme/procure/reporting/AggregateQuery.java
+import com.acme.procure.common.ApiException;
 ...
 public class AggregateQuery {
+  /** 보고서 차원 → 고정 SQL 컬럼. 사용자 입력은 SQL 문자열에 들어가지 않는다. */
+  private static final Map<String, String> COLUMNS =
+      Map.of("department", "department", "status", "status");
 ...
   public List<Map<String, Object>> execute(UUID organizationId, String dimension) {
+    String column = COLUMNS.get(dimension);
+    if (column == null) throw ApiException.invalid("Unsupported report dimension");
     String statement =
         "SELECT "
-            + dimension
+            + column
             + " AS label, SUM(total) AS amount FROM invoice WHERE organization_id=? GROUP BY 1"
```

### 회귀 테스트
- `reporting/AggregateQueryTest`: 허용 차원은 고정 컬럼과 조직 조건으로 실행, 주입 문자열은 쿼리 전에 400
- `reporting/ReportExportServiceTest`: 정상 보고서 CSV 내보내기, 저장된 악성 차원은 DB 호출 없이 거부
- `reporting/ReportRequestTest`: `department`·`status`만 저장 허용

---

## PFV-2026-003 문서 미리보기의 조직 경계 누락

- **CWE**: CWE-639 (Authorization Bypass Through User-Controlled Key)
- **CVSS 3.1**: 6.5 Medium, `AV:N/AC:L/PR:L/UI:N/S:U/C:H/I:N/A:N`
  - PR:L: 아무 역할(READER 포함)이나 로그인만 하면 됩니다.
  - C:H: 문서 번호가 순차 정수(`bigint identity`)라 추측이 쉽고, 모든 조직의 내부 문서 제목과 본문 전체를 읽을 수 있습니다.

### 호출 경로
1. `document/DocumentController.preview` (`GET /api/documents/{id}/preview`): `Actor.current()`를 넘기지 않습니다.
2. `document/DocumentService.preview(long id)`: 조직 정보 없이 저장소를 부릅니다.
3. `document/DocumentRepository.rendition(long id)`: `WHERE id=? AND archived=false`로 조직 조건 없이 조회합니다.

같은 Controller의 상세 조회(`get`)는 `organization_id=? AND id=?`로 막혀 있어, 미리보기만 경계가 빠졌습니다. 아키텍처 문서의 불변 조건 2("업무 자원의 접근 범위는 현재 사용자의 조직")를 위반합니다.

### 공격 전제
- 어느 조직이든 로그인한 사용자 1명. 특별한 역할은 필요 없습니다.

### 최소 재현
합성 데이터에서 하늘 테크 문서는 1~8번, 미래 스튜디오 문서는 9~16번입니다. 하늘 테크 READER로 로그인한 뒤:
```http
GET http://127.0.0.1:18080/api/documents/9
GET http://127.0.0.1:18080/api/documents/9/preview
```
- 수정 전 실제 결과: 상세는 `404`, 미리보기는 `200`과 함께 `mirae 내부 구매 메모 1` 본문이 반환되었습니다.
- 수정 후 실제 결과: 미리보기도 `404`입니다.

### 수정
```diff
--- a/src/main/java/com/acme/procure/document/DocumentController.java
+++ b/src/main/java/com/acme/procure/document/DocumentController.java
   public String preview(@PathVariable long id) {
-    return service.preview(id);
+    return service.preview(Actor.current(), id);
   }
--- a/src/main/java/com/acme/procure/document/DocumentService.java
+++ b/src/main/java/com/acme/procure/document/DocumentService.java
-  public String preview(long id) {
-    var row = repository.rendition(id);
+  public String preview(Actor actor, long id) {
+    var row = repository.rendition(actor.organizationId(), id);
--- a/src/main/java/com/acme/procure/document/DocumentRepository.java
+++ b/src/main/java/com/acme/procure/document/DocumentRepository.java
-  public Map<String, Object> rendition(long id) {
+  public Map<String, Object> rendition(UUID org, long id) {
     return jdbc
-        .queryForList("SELECT title,body FROM document WHERE id=? AND archived=false", id)
+        .queryForList(
+            "SELECT title,body FROM document WHERE organization_id=? AND id=? AND archived=false",
+            org,
+            id)
```

### 회귀 테스트
- `document/DocumentServiceTest`: 자기 조직 문서 미리보기 정상, 다른 조직 문서는 404

---

## PFV-2026-004 CSV 내보내기 수식 주입

- **CWE**: CWE-1236 (Improper Neutralization of Formula Elements in a CSV File)
- **CVSS 3.1**: 3.5 Low, `AV:N/AC:L/PR:L/UI:R/S:U/C:N/I:L/A:N`
  - PR:L: 거래처 이름을 저장하려면 ANALYST 이상이 필요합니다.
  - UI:R: 다른 사용자가 CSV를 내려받아 스프레드시트로 열어야 합니다.
  - I:L: 열람자 화면에서 수식이 실행되어 값이 바뀌어 보이거나 링크가 만들어집니다. 외부 통신 수식은 스프레드시트 경고에 막히는 경우가 많아 C는 N으로 봤습니다.

### 호출 경로
1. `supplier/SupplierController.create` (`POST /api/suppliers`) → `SupplierRepository.create`: `name`, `category`를 그대로 저장합니다.
2. `supplier/SupplierController.export` (`GET /api/suppliers/export.csv`) → `SupplierService.export`
3. `common/CsvWriter.write` → `cell`: 큰따옴표 이스케이프만 하고 `=`, `+`, `-`, `@`, 탭, CR로 시작하는 값을 그대로 씁니다.
4. 보고서 내보내기(`ReportExportService`)도 같은 `CsvWriter`를 씁니다.

### 공격 전제
- 같은 조직의 ANALYST/BUYER/MANAGER가 값을 저장하고, 다른 구성원이 CSV를 스프레드시트로 여는 상호작용이 필요합니다.

### 최소 재현
```http
POST http://127.0.0.1:18080/api/suppliers
Authorization: Bearer {{analystToken}}
Content-Type: application/json

{"name":"=1+2","contactEmail":"poc@example.test","category":"OFFICE"}

GET http://127.0.0.1:18080/api/suppliers/export.csv
Authorization: Bearer {{readerToken}}
```
- 수정 전 실제 결과: CSV에 `"=1+2"`가 그대로 출력되었습니다.
- 수정 후 실제 결과: `"'=1+2"`로 출력되고, 일반 거래처 행은 그대로입니다.
- 확인 범위: CSV 출력까지만 확인했습니다. **스프레드시트에서 실제로 열어 수식이 실행되는지는 확인하지 않았습니다.**
- 재현 중 등록 요청이 여러 번 실행되어 본인이 만든 `=1+2` 거래처가 총 4건 생겼습니다.

### 수정
숫자가 아닌 값이 수식 시작 문자로 시작하면 작은따옴표를 붙여 텍스트로 고정합니다. 숫자 칸(음수 포함)은 그대로 둡니다.
```diff
--- a/src/main/java/com/acme/procure/common/CsvWriter.java
+++ b/src/main/java/com/acme/procure/common/CsvWriter.java
   private static String cell(Object value) {
-    return "\"" + String.valueOf(value == null ? "" : value).replace("\"", "\"\"") + "\"";
+    String text = value == null ? "" : String.valueOf(value);
+    // 스프레드시트가 수식으로 해석하는 시작 문자는 작은따옴표를 붙여 텍스트로 고정한다.
+    if (!(value instanceof Number) && !text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0)
+      text = "'" + text;
+    return "\"" + text.replace("\"", "\"\"") + "\"";
   }
```

### 회귀 테스트
- `common/CsvWriterTest`: 일반 값·숫자·null 유지, 큰따옴표 이스케이프, `= + - @ 탭` 무력화, 음수 숫자 유지
- `supplier/SupplierServiceExportTest`: 거래처 CSV 경로에서 일반 이름 유지, 수식 이름 무력화

---

## PFV-2026-005 지원 번들의 내부 시스템 정보 노출

- **CWE**: CWE-497 (Exposure of Sensitive System Information to an Unauthorized Control Sphere)
- **CVSS 3.1**: 2.7 Low, `AV:N/AC:L/PR:H/UI:N/S:U/C:L/I:N/A:N`
  - PR:H: MANAGER만 호출할 수 있습니다.
  - C:L: 업무 데이터가 아니라 DB 접속 주소(호스트·포트·DB 이름)와 서버 작업 디렉터리 경로가 나갑니다. 다른 취약점과 결합할 때 공격 준비에 쓰이는 정보입니다.

### 호출 경로
1. `operations/SupportController.bundle` (`GET /api/support/bundle`, MANAGER)
2. `DataSource.getConnection().getMetaData().getURL()` → `databaseUrl`
3. `System.getProperty("user.dir")` → `workingDirectory`
4. JSON 응답으로 그대로 반환

### 공격 전제
- MANAGER 계정 탈취 또는 내부자. 조직 관리자도 서버 인프라 정보까지 볼 업무상 필요는 없습니다.

### 최소 재현
```http
GET http://127.0.0.1:18080/api/support/bundle
Authorization: Bearer {{managerToken}}
```
- 수정 전 실제 결과: `"databaseUrl":"jdbc:postgresql://127.0.0.1:55438/procureflow"`, `"workingDirectory":"/Users/<user>/.../backend-security"`가 포함되었습니다.
- 수정 후 실제 결과: `service`, `javaVersion`, `databaseVersion`, `driver`만 반환됩니다.

### 수정
```diff
--- a/src/main/java/com/acme/procure/operations/SupportController.java
+++ b/src/main/java/com/acme/procure/operations/SupportController.java
       return Map.of(
           "service", "procureflow",
           "javaVersion", System.getProperty("java.version"),
-          "workingDirectory", System.getProperty("user.dir"),
-          "databaseUrl", metadata.getURL(),
           "databaseVersion", metadata.getDatabaseProductVersion(),
           "driver", metadata.getDriverVersion());
```

### 회귀 테스트
- `operations/SupportControllerTest`: 서비스 이름과 DB 버전은 반환, 접속 URL·작업 디렉터리는 반환하지 않음

---

## 검증

- `./mvnw verify`: **BUILD SUCCESS**, 테스트 27개 통과 (Failures 0, Errors 0). 2026-12-07 08:12 KST, 로컬 macOS에서 실행.
- 재현: 수정 전 코드(`ea69249`)와 수정 후 코드로 같은 요청(`requests/repro.http`)을 보내 비교했습니다. 결과는 `docs/evidence/`에 있습니다.
- 정상 업무 흐름: 로그인, 역할 검사, 구매 승인, 청구 정산 코드는 수정하지 않았고 기존 `PurchasePolicyTest`도 그대로 통과합니다. 공개 견적은 수정 후에도 정상 문구로 READY가 되는 것을 실제 요청으로 확인했습니다. 보고서(`department`/`status`)와 거래처 CSV 정상 동작은 단위 테스트로 확인했습니다.
- 모든 재현은 localhost와 합성 데이터, 본인이 만든 레코드, 계산식(`7 * 6`, `=1+2`)으로만 했습니다.

## 부록: 추가 결함

목표 5건 외에 별도로 확인한 추가 결함은 없습니다.
- 지원 번들의 `javaVersion`, `databaseVersion`, `driver`는 진단 목적이라 남겼습니다. 버전 정보도 숨겨야 하는지는 운영 정책에 따라 판단이 필요합니다 (미결정).

## AI 사용 기록

- 사용 도구: Claude (Anthropic)

### 중요한 요청과 결과
| 요청 | AI 결과 |
|---|---|
| 어떤 파일부터 봐야 하는지 | 과제 힌트(내보내기, 저장 후 재사용, 예약 작업)를 근거로 읽는 순서를 제안했습니다. |
| 취약점 위치를 알려 달라 | 코드 전체를 읽고 후보 5곳(portal→worker, reporting, document preview, CsvWriter, SupportController)을 짚었습니다. |
| 위치를 하나씩 따라가며 설명해 달라 | 각 호출 경로를 한 화면에 모아 설명했습니다. |
| 수정, 테스트, 보고서를 채워 달라 | 수정 코드 9개 파일, 회귀 테스트 10개 파일, 이 보고서 초안을 작성했습니다. |
| 재현 방법 | `requests/repro.http`를 만들고 수정 전·후 비교 절차를 안내했습니다. 요청은 본인이 직접 실행했습니다. |

### AI의 추측과 실제가 달랐던 지점
- **재현 결과를 확인하기 전에 확인한 것처럼 적었습니다.** 첫 보고서 초안은 "수정 전 caption이 42"처럼 코드를 보고 예상한 결과를 실제 결과처럼 적었습니다. 이후 직접 재현해서 실제 결과로 바꿨습니다. 수정 전 결과는 예상과 같았습니다.
- **수정 후 문구를 틀리게 예상했습니다.** AI는 `"재현 공급사: 1000 KRW"`를 예상했지만, 실제로는 DB 금액이 `numeric(16,2)`라 `"재현 공급사: 1000.00 KRW"`였습니다.
- **`./mvnw verify`를 실행하기 전에 실행했다고 적었습니다.** AI 작업 환경에서는 Maven 저장소에 접속할 수 없어 실행하지 못했는데, 초안에는 본인이 실행했다고 적혀 있었습니다. 이후 실제로 실행해 결과를 기록했습니다.
- **기록 원칙을 처음에 반영하지 않았습니다.** AI는 처음에 수정 커밋을 main에 바로 쌓았습니다. 안내의 "이슈 하나당 PR 하나" 원칙을 확인한 뒤 나누기로 했습니다.

### 본인이 한 일
- 로컬 실행 환경(Docker DB + `./mvnw spring-boot:run`)을 띄웠습니다.
- IntelliJ에서 각 호출 경로를 따라가며 설명을 듣고 이해했습니다.
- `./mvnw verify`와 수정 전·후 재현 요청을 직접 실행했습니다.
