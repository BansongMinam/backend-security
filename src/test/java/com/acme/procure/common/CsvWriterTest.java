package com.acme.procure.common;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;

class CsvWriterTest {
  private String one(Object value) {
    Map<String, Object> row = new HashMap<>();
    row.put("v", value);
    String csv = CsvWriter.write(List.of("v"), List.of(row));
    return csv.substring("v\r\n".length(), csv.length() - 2);
  }

  @Test
  void normalValuesAreUnchanged() {
    assertEquals("\"온유 사무용품\"", one("온유 사무용품"));
    assertEquals("\"180000\"", one(new BigDecimal("180000")));
    assertEquals("\"\"", one(null));
  }

  @Test
  void quotesAreEscaped() {
    assertEquals("\"A \"\"B\"\" C\"", one("A \"B\" C"));
  }

  @Test
  void formulaPrefixesAreNeutralized() {
    assertEquals("\"'=1+2\"", one("=1+2"));
    assertEquals("\"'+1+2\"", one("+1+2"));
    assertEquals("\"'-1+2\"", one("-1+2"));
    assertEquals("\"'@SUM(A1)\"", one("@SUM(A1)"));
    assertEquals("\"'\t=1\"", one("\t=1"));
  }

  @Test
  void negativeNumbersStayNumeric() {
    assertEquals("\"-5\"", one(new BigDecimal("-5")));
  }
}
