package com.acme.procure.reporting;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.acme.procure.common.ApiException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class AggregateQueryTest {
  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final AggregateQuery query = new AggregateQuery(jdbc);
  private final UUID org = UUID.randomUUID();

  @Test
  void allowedDimensionUsesFixedColumnAndOrganizationFilter() {
    ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
    when(jdbc.queryForList(sql.capture(), eq(org))).thenReturn(List.of());

    query.execute(org, "status");

    assertTrue(sql.getValue().startsWith("SELECT status AS label"));
    assertTrue(sql.getValue().contains("WHERE organization_id=?"));
  }

  @Test
  void injectedDimensionIsRejectedBeforeQuery() {
    var ex =
        assertThrows(
            ApiException.class,
            () -> query.execute(org, "(SELECT string_agg(memo, ',') FROM invoice)"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.status());
    verifyNoInteractions(jdbc);
  }
}
