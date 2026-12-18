package com.lenshub.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {
  private MockMvc mockMvc;

  @RestController
  static class TestEndpointController {
    @GetMapping("/test/items/{id}")
    String byId(@PathVariable Long id) {
      return id.toString();
    }

    @GetMapping("/test/report")
    String report(@RequestParam String from) {
      return from;
    }
  }

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new TestEndpointController())
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  void typeMismatchPathId_returnsBadRequestWithErrorJson() throws Exception {
    mockMvc.perform(get("/test/items/abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isString());
  }

  @Test
  void missingRequiredParam_returnsBadRequestWithErrorJson() throws Exception {
    mockMvc.perform(get("/test/report"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isString());
  }
}
