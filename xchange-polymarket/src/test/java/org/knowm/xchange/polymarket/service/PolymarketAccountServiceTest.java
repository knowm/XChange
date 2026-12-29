package org.knowm.xchange.polymarket.service;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.dto.account.AccountInfo;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.polymarket.PolymarketExchange;

class PolymarketAccountServiceTest {

  private static final String ADDRESS = "0x7e5f4552091a69125d5dfcb7b8c2659029395bdf";

  /** URL-safe base64 of the dummy test secret {@code 0123456789abcdef0123456789abcdef}. */
  private static final String API_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  private WireMockServer server;
  private PolymarketExchange exchange;

  @BeforeEach
  void setUp() {
    server = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    server.start();

    exchange = new PolymarketExchange();
    ExchangeSpecification spec = exchange.getDefaultExchangeSpecification();
    spec.setSslUri("http://localhost:" + server.port());
    spec.setApiKey("11111111-2222-3333-4444-555555555555");
    spec.setSecretKey(API_SECRET);
    spec.setPassword("dummy-passphrase");
    spec.setUserName(ADDRESS);
    exchange.applySpecification(spec);
  }

  @AfterEach
  void tearDown() {
    server.stop();
  }

  @Test
  void getAccountInfo_scalesSixDecimalBaseUnitsToUsdc() throws Exception {
    server.stubFor(
        get(urlEqualTo("/balance-allowance?asset_type=COLLATERAL&signature_type=0"))
            .willReturn(okJson("{\"balance\":\"123456789\",\"allowance\":\"0\"}")));

    AccountInfo accountInfo = exchange.getAccountService().getAccountInfo();
    Balance balance = accountInfo.getWallet().getBalance(Currency.USDC);
    assertThat(balance.getTotal()).isEqualByComparingTo("123.456789");

    // The GET signature covers the path including the query string.
    LoggedRequest request =
        server.findAll(getRequestedFor(urlPathEqualTo("/balance-allowance"))).get(0);
    String expectedSignature =
        PolymarketDigest.createInstance(API_SECRET)
            .digest(
                request.getHeader("POLY_TIMESTAMP"),
                "GET",
                "/balance-allowance?asset_type=COLLATERAL&signature_type=0",
                null);
    assertThat(request.getHeader("POLY_SIGNATURE")).isEqualTo(expectedSignature);
  }

  @Test
  void getAccountInfo_withoutCredentials_throwsInsteadOfFabricatingABalance() {
    PolymarketExchange noCreds = new PolymarketExchange();
    ExchangeSpecification spec = noCreds.getDefaultExchangeSpecification();
    spec.setSslUri("http://localhost:" + server.port());
    noCreds.applySpecification(spec);

    assertThrows(
        ExchangeSecurityException.class, () -> noCreds.getAccountService().getAccountInfo());
  }
}
