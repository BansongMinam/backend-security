package com.acme.procure.worker;

import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class PresentationOptions {
  /** 공급사(비인증 입력)가 바꿀 수 있는 표시 옵션. 템플릿·통화 등 조직 설정은 덮어쓸 수 없다. */
  static final Set<String> SUPPLIER_OVERRIDABLE = Set.of("locale");

  public Map<String, Object> resolve(
      Map<String, Object> defaults, Map<String, Object> preferences) {
    Map<String, Object> resolved = new LinkedHashMap<>(defaults);
    preferences.forEach(
        (key, value) -> {
          if (SUPPLIER_OVERRIDABLE.contains(key)) resolved.put(key, value);
        });
    return Collections.unmodifiableMap(resolved);
  }
}
