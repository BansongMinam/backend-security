package com.acme.procure.worker;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CaptionRendererTest {
  private final CaptionRenderer renderer = new CaptionRenderer();
  private final Map<String, Object> variables =
      Map.of("supplier", "온유 사무용품", "total", new BigDecimal("180000"), "currency", "KRW");

  @Test
  void rendersOrganizationTemplate() {
    assertEquals(
        "온유 사무용품: 180000 KRW",
        renderer.render("#{#supplier}: #{#total} #{#currency}", variables));
  }

  @Test
  void rendersNormalizedPlaceholderSyntax() {
    assertEquals(
        "온유 사무용품: 180000 KRW", renderer.render("${supplier}: ${total} ${currency}", variables));
  }

  @Test
  void expressionIsNotEvaluated() {
    assertEquals("#{7 * 6}", renderer.render("#{7 * 6}", variables));
    assertEquals("#{#total * 2}", renderer.render("#{#total * 2}", variables));
  }

  @Test
  void unknownVariableBecomesEmpty() {
    assertEquals("[]", renderer.render("[#{#missing}]", variables));
  }
}
