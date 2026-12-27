package io.github.v4runsharma.shared;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Writes error responses from places the exception handler cannot reach, such as filters. */
@Component
public class ProblemWriter {

  private final JsonMapper json = JsonMapper.builder()
      .addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class)
      .build();

  public void write(HttpServletResponse response, ErrorCode code) throws IOException {
    ProblemDetail detail = ProblemDetail.forStatusAndDetail(code.status(), code.message());
    detail.setProperty("code", code.name());
    response.setStatus(code.status().value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.getOutputStream().write(json.writeValueAsBytes(detail));
  }

}
