package com.acme.procure.reporting;

import com.acme.procure.common.ApiException;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AggregateQuery {
  /** 보고서 차원 → 고정 SQL 컬럼. 사용자 입력은 SQL 문자열에 들어가지 않는다. */
  private static final Map<String, String> COLUMNS =
      Map.of("department", "department", "status", "status");

  private final JdbcTemplate jdbc;

  public AggregateQuery(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Map<String, Object>> execute(UUID organizationId, String dimension) {
    String column = COLUMNS.get(dimension);
    if (column == null) throw ApiException.invalid("Unsupported report dimension");
    String statement =
        "SELECT "
            + column
            + " AS label, SUM(total) AS amount FROM invoice WHERE organization_id=? GROUP BY 1"
            + " ORDER BY 1";
    return jdbc.queryForList(statement, organizationId);
  }
}
