package org.knowm.xchange.polymarket.service;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.polymarket.PolymarketExchange;

/**
 * Tests dynamic instrument-to-token-id resolution against a mocked Gamma API. At epoch
 * 1_700_000_000 the 5-minute window starts at 1_699_999_800, so the expected event slug is {@code
 * btc-updown-5m-1699999800}.
 */
class PolymarketTokenResolverTest {

  private static final String UP_TOKEN =
      "21742635242834006530489945200236402324908953931649808801550993071375924765352";
  private static final String DOWN_TOKEN =
      "48331204736912236902929872361345029462343459382987509854654898329012345678901";
  private static final long NOW = 1_700_000_000L;
  private static final String SLUG_PATH = "/events/slug/btc-updown-5m-1699999800";

  private WireMockServer server;
  private PolymarketTokenResolver resolver;

  @BeforeEach
  void setUp() {
    server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    server.start();

    // Build the Gamma proxy the same way the exchange does, pointed at the mock server.
    PolymarketExchange exchange = new PolymarketExchange();
    ExchangeSpecification spec = exchange.getDefaultExchangeSpecification();
    spec.setExchangeSpecificParametersItem(
        PolymarketExchange.PARAM_GAMMA_API_URL, "http://localhost:" + server.port());
    exchange.applySpecification(spec);
    resolver = new PolymarketTokenResolver(exchange.getPolymarketGamma());
  }

  @AfterEach
  void tearDown() {
    server.stop();
  }

  private void stubEvent() {
    server.stubFor(
        get(urlEqualTo(SLUG_PATH))
            .willReturn(
                okJson(
                    "{\"slug\":\"btc-updown-5m-1699999800\",\"markets\":[{\"question\":\"up?\","
                        + "\"clobTokenIds\":\"[\\\""
                        + UP_TOKEN
                        + "\\\",\\\""
                        + DOWN_TOKEN
                        + "\\\"]\"}]}")));
  }

  @Test
  void upInstrument_resolvesToFirstToken() {
    stubEvent();
    assertThat(resolver.resolveTokenId("BTC-5M-UP/USDC", NOW)).isEqualTo(UP_TOKEN);
  }

  @Test
  void downInstrument_resolvesToSecondToken() {
    stubEvent();
    assertThat(resolver.resolveTokenId("BTC-5M-DOWN/USDC", NOW)).isEqualTo(DOWN_TOKEN);
  }

  @Test
  void bothDirectionsOfAWindow_shareOneLookup() {
    stubEvent();
    assertThat(resolver.resolveTokenId("BTC-5M-UP/USDC", NOW)).isEqualTo(UP_TOKEN);
    assertThat(resolver.resolveTokenId("BTC-5M-DOWN/USDC", NOW)).isEqualTo(DOWN_TOKEN);
    assertThat(resolver.resolveTokenId("BTC-5M-UP/USDC", NOW + 1)).isEqualTo(UP_TOKEN);
    server.verify(1, getRequestedFor(urlEqualTo(SLUG_PATH)));
  }

  @Test
  void unknownInstrumentFormat_returnsNullWithoutLookup() {
    assertThat(resolver.resolveTokenId("BTC/USDT", NOW)).isNull();
    assertThat(resolver.resolveTokenId(null, NOW)).isNull();
    assertThat(server.getAllServeEvents()).isEmpty();
  }

  @Test
  void httpError_returnsNullAndDoesNotCacheTheMiss() {
    server.stubFor(
        get(urlEqualTo(SLUG_PATH))
            .willReturn(
                com.github.tomakehurst.wiremock.client.WireMock.aResponse().withStatus(404)));
    assertThat(resolver.resolveTokenId("BTC-5M-UP/USDC", NOW)).isNull();

    stubEvent();
    assertThat(resolver.resolveTokenId("BTC-5M-UP/USDC", NOW)).isEqualTo(UP_TOKEN);
  }
}
