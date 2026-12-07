package com.acme.procure.reporting;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.acme.procure.common.ApiException;
import com.acme.procure.security.Actor;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ReportExportServiceTest {
  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final ReportRepository definitions = mock(ReportRepository.class);
  private final ReportExportService exports =
      new ReportExportService(definitions, new AggregateQuery(jdbc));
  private final Actor analyst =
      new Actor(UUID.randomUUID(), UUID.randomUUID(), "analyst@example.test", "ANALYST");
  private final UUID reportId = UUID.randomUUID();

  @Test
  void exportsStoredReportForOwnOrganization() {
    when(definitions.get(analyst.organizationId(), reportId)).thenReturn(Map.of());
    when(definitions.dimension(any())).thenReturn("department");
    when(jdbc.queryForList(anyString(), eq(analyst.organizationId())))
        .thenReturn(
            List.of(Map.<String, Object>of("label", "Engineering", "amount", new BigDecimal("8500"))));

    assertEquals(
        "label,amount\r\n\"Engineering\",\"8500\"\r\n", exports.export(analyst, reportId));
  }

  @Test
  void storedMaliciousDimensionIsNotExecuted() {
    when(definitions.get(analyst.organizationId(), reportId)).thenReturn(Map.of());
    when(definitions.dimension(any())).thenReturn("(SELECT string_agg(memo, ',') FROM invoice)");

    assertThrows(ApiException.class, () -> exports.export(analyst, reportId));
    verifyNoInteractions(jdbc);
  }
}
