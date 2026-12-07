package com.acme.procure.worker;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PresentationOptionsTest {
  private final PresentationOptions options = new PresentationOptions();
  private final Map<String, Object> defaults =
      Map.of("currency", "KRW", "locale", "ko-KR", "totalCaption", "#{#supplier}");

  @Test
  void supplierMayChangeLocale() {
    assertEquals("en-US", options.resolve(defaults, Map.of("locale", "en-US")).get("locale"));
  }

  @Test
  void supplierCannotOverrideOrganizationSettings() {
    var resolved =
        options.resolve(defaults, Map.of("totalCaption", "#{7 * 6}", "currency", "USD", "x", "y"));
    assertEquals("#{#supplier}", resolved.get("totalCaption"));
    assertEquals("KRW", resolved.get("currency"));
    assertFalse(resolved.containsKey("x"));
  }
}
