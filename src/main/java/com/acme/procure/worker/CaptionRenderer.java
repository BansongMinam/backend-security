package com.acme.procure.worker;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 표시 문구 템플릿의 자리표시자만 치환한다. 템플릿을 식(SpEL)으로 평가하지 않는다.
 *
 * <p>지원 형식: {@code #{#name}}(기존 데이터), {@code ${name}}(V3 정규화 형식). 그 밖의 텍스트는 그대로 둔다.
 */
@Component
public class CaptionRenderer {
  private static final Pattern PLACEHOLDER =
      Pattern.compile("(?:#\\{#|\\$\\{)([A-Za-z][A-Za-z0-9]*)\\}");

  public String render(String template, Map<String, Object> variables) {
    Matcher matcher = PLACEHOLDER.matcher(template);
    StringBuilder out = new StringBuilder();
    while (matcher.find()) {
      Object value = variables.get(matcher.group(1));
      matcher.appendReplacement(
          out, Matcher.quoteReplacement(value == null ? "" : String.valueOf(value)));
    }
    matcher.appendTail(out);
    return out.toString();
  }
}
