package io.github.v4runsharma.shared;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

  private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FailingController())
      .setControllerAdvice(new ApiExceptionHandler())
      .build();

  @Test
  void mapsBrokenBusinessRules() throws Exception {
    mvc.perform(get("/domain"))
        .andExpect(status().is(422))
        .andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
  }

  @Test
  void tellsClientsToRetryAfterALockTimeout() throws Exception {
    mvc.perform(get("/locked"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(header().string("Retry-After", "1"))
        .andExpect(jsonPath("$.code").value("BUSY"));
  }

  @Test
  void hidesTheDetailsOfUnexpectedErrors() throws Exception {
    mvc.perform(get("/broken"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail").value("Something went wrong."));
  }

  @Test
  void addsACodeToInvalidRequests() throws Exception {
    mvc.perform(get("/number").param("value", "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @RestController
  static class FailingController {

    @GetMapping("/domain")
    void domain() {
      throw new DomainException(ErrorCode.CURRENCY_MISMATCH);
    }

    @GetMapping("/locked")
    void locked() {
      throw new CannotAcquireLockException("row is locked");
    }

    @GetMapping("/broken")
    void broken() {
      throw new IllegalStateException("secret detail");
    }

    @GetMapping("/number")
    void number(@RequestParam int value) {
    }

  }

}
