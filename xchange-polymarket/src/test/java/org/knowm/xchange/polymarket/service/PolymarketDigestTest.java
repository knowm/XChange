package org.knowm.xchange.polymarket.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Fixture tests for the L2 HMAC construction. Expected values were computed with Polymarket's
 * reference algorithm (HMAC-SHA256 over {@code timestamp + method + path + body} — the query string
 * is NOT part of the signed message — URL-safe base64 secret in, URL-safe base64 signature out).
 */
class PolymarketDigestTest {

  /** URL-safe base64 of the dummy test secret {@code 0123456789abcdef0123456789abcdef}. */
  private static final String TEST_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  @Test
  void postWithBody_matchesReferenceFixture() {
    PolymarketDigest digest = PolymarketDigest.createInstance(TEST_SECRET);
    assertThat(digest.digest("1700000000", "POST", "/order", "{\"order\":{\"salt\":\"1\"}}"))
        .isEqualTo("HipY1bluppmqI64sI7-o8jcZWOOSNdP_Y2QPyF7zHyw=");
  }

  @Test
  void getWithNoBody_signsPathWithoutQuery_matchesReferenceFixture() {
    PolymarketDigest digest = PolymarketDigest.createInstance(TEST_SECRET);
    // The signed message is the PATH ONLY — query parameters live on the URL,
    // never in the signature (py-clob-client RequestArgs/headers semantics).
    assertThat(digest.digest("1700000000", "GET", "/balance-allowance", null))
        .isEqualTo("BbGyzydvdWIGOSpUQI5jugTLPRiYooXrnU9iKOQlgeU=");
  }

  @Test
  void acceptsStandardBase64Alphabet() {
    // Same key bytes, standard alphabet: must decode to the same signer.
    PolymarketDigest urlSafe = PolymarketDigest.createInstance(TEST_SECRET);
    PolymarketDigest standard =
        PolymarketDigest.createInstance(TEST_SECRET.replace('-', '+').replace('_', '/'));
    assertThat(standard.digest("1", "GET", "/x", null))
        .isEqualTo(urlSafe.digest("1", "GET", "/x", null));
  }
}
