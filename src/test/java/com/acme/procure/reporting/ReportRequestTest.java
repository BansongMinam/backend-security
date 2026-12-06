package com.acme.procure.reporting;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class ReportRequestTest {
  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  @Test
  void defaultDimensionsAreAccepted() {
    assertTrue(validator.validate(new ReportRequest("부서별 합계", "department")).isEmpty());
    assertTrue(validator.validate(new ReportRequest("상태별 합계", "status")).isEmpty());
  }

  @Test
  void sqlInDimensionIsRejectedAtSave() {
    assertFalse(
        validator
            .validate(new ReportRequest("x", "(SELECT string_agg(memo, ',') FROM invoice)"))
            .isEmpty());
  }
}
