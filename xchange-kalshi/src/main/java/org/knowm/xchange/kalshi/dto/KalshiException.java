package org.knowm.xchange.kalshi.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import si.mazi.rescu.HttpStatusExceptionSupport;

/**
 * Error response returned by the Kalshi API, of the form {@code {"error": {"code": "...",
 * "message": "...", "details": "..."}}}.
 */
@Getter
public class KalshiException extends HttpStatusExceptionSupport {

  private final String code;
  private final String details;

  @JsonCreator
  public KalshiException(@JsonProperty("error") KalshiError error) {
    super(error == null ? "Unknown Kalshi error" : error.getCode() + ": " + error.getMessage());
    this.code = error == null ? null : error.getCode();
    this.details = error == null ? null : error.getDetails();
  }

  @Getter
  public static class KalshiError {

    private final String code;
    private final String message;
    private final String details;

    @JsonCreator
    public KalshiError(
        @JsonProperty("code") String code,
        @JsonProperty("message") String message,
        @JsonProperty("details") String details) {
      this.code = code;
      this.message = message;
      this.details = details;
    }
  }
}
