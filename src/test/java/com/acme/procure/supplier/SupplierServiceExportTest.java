package com.acme.procure.supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.acme.procure.audit.AuditService;
import com.acme.procure.security.Actor;
import java.util.*;
import org.junit.jupiter.api.Test;

class SupplierServiceExportTest {
  private final SupplierRepository repository = mock(SupplierRepository.class);
  private final SupplierService service =
      new SupplierService(repository, mock(AuditService.class));
  private final Actor reader =
      new Actor(UUID.randomUUID(), UUID.randomUUID(), "reader@example.test", "READER");

  private Map<String, Object> supplier(String name) {
    return Map.of(
        "id", "s-1", "name", name, "contact_email", "sales@example.test",
        "category", "OFFICE", "status", "ACTIVE");
  }

  @Test
  void exportKeepsNormalSupplierName() {
    when(repository.list(reader.organizationId())).thenReturn(List.of(supplier("온유 사무용품")));
    assertTrue(service.export(reader).contains("\"온유 사무용품\""));
  }

  @Test
  void exportNeutralizesFormulaInSupplierName() {
    when(repository.list(reader.organizationId())).thenReturn(List.of(supplier("=1+2")));
    String csv = service.export(reader);
    assertTrue(csv.contains("\"'=1+2\""));
    assertFalse(csv.contains(",\"=1+2\""));
  }
}
