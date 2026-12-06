package com.acme.procure.document;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.acme.procure.common.ApiException;
import com.acme.procure.security.Actor;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class DocumentServiceTest {
  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final DocumentService service = new DocumentService(new DocumentRepository(jdbc));
  private final UUID hanul = UUID.randomUUID();
  private final UUID mirae = UUID.randomUUID();

  DocumentServiceTest() {
    when(jdbc.queryForList(contains("organization_id=?"), eq(hanul), eq(7L)))
        .thenReturn(List.of(Map.<String, Object>of("title", "내부 메모", "body", "본문")));
  }

  private Actor reader(UUID org) {
    return new Actor(UUID.randomUUID(), org, "reader@example.test", "READER");
  }

  @Test
  void ownOrganizationDocumentPreview() {
    assertEquals("내부 메모\n\n본문", service.preview(reader(hanul), 7L));
  }

  @Test
  void otherOrganizationDocumentPreviewIsNotFound() {
    var ex = assertThrows(ApiException.class, () -> service.preview(reader(mirae), 7L));
    assertEquals(HttpStatus.NOT_FOUND, ex.status());
  }
}
