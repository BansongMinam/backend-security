package com.acme.procure.worker;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.acme.procure.common.JsonCodec;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;

class QuoteDocumentAssemblerTest {
  private final UUID org = UUID.randomUUID();
  private final PresentationProfile profiles = mock(PresentationProfile.class);
  private final QuoteDocumentAssembler assembler =
      new QuoteDocumentAssembler(
          profiles,
          new PresentationOptions(),
          new CaptionRenderer(),
          new JsonCodec(new ObjectMapper()));

  QuoteDocumentAssemblerTest() {
    when(profiles.load(org))
        .thenReturn(
            Map.of(
                "currency", "KRW",
                "locale", "ko-KR",
                "totalCaption", "#{#supplier}: #{#total} #{#currency}"));
  }

  private Map<String, Object> quote(String preferencesJson) {
    return Map.of(
        "organization_id", org,
        "supplier_name", "온유 사무용품",
        "total", new BigDecimal("180000"),
        "preferences", preferencesJson);
  }

  @Test
  void normalQuoteUsesOrganizationCaption() {
    assertEquals("온유 사무용품: 180000 KRW", assembler.assemble(quote("{\"locale\":\"ko-KR\"}")));
  }

  @Test
  void supplierPreferencesCannotReplaceTemplateOrCurrency() {
    String caption =
        assembler.assemble(quote("{\"totalCaption\":\"#{7 * 6}\",\"currency\":\"USD\"}"));
    assertEquals("온유 사무용품: 180000 KRW", caption);
  }
}
