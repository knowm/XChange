package org.knowm.xchange.gateio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import si.mazi.rescu.RestInvocation;

@ExtendWith(MockitoExtension.class)
class GateioV4DigestTest {

  @Mock RestInvocation restInvocation;

  @Test
  void signature() {
    GateioV4Digest gateioV4Digest = GateioV4Digest.createInstance("b");

    when(restInvocation.getHttpMethod()).thenReturn("POST");
    when(restInvocation.getPath()).thenReturn("a");
    when(restInvocation.getQueryString()).thenReturn("?b=c");
    when(restInvocation.getRequestBody()).thenReturn("{a:1}");
    Map<String, String> headers = new HashMap<>();
    headers.put("Timestamp", "1691707273890");
    when(restInvocation.getHttpHeadersFromParams()).thenReturn(headers);

    String actual = gateioV4Digest.digestParams(restInvocation);
    String expected =
        "de31e211a60623ba2c41e65a3c21e550400ffccfef55578173e09f2b34cf46b426c587f01b4c12474608dc856b1ba226a71004f7989603236c885c23275d5577";

    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void signatureWithNonAsciiCurrencyPairInPath() {
    GateioV4Digest gateioV4Digest = GateioV4Digest.createInstance("b");

    when(restInvocation.getHttpMethod()).thenReturn("POST");
    when(restInvocation.getPath())
        .thenReturn("api/v4/spot/currency_pairs/%E5%B8%81%E5%AE%89%E4%BA%BA%E7%94%9F_USDT");
    when(restInvocation.getQueryString()).thenReturn("");
    when(restInvocation.getRequestBody()).thenReturn(null);
    Map<String, String> headers = new HashMap<>();
    headers.put("Timestamp", "1691707273890");
    when(restInvocation.getHttpHeadersFromParams()).thenReturn(headers);

    String actual = gateioV4Digest.digestParams(restInvocation);
    String expected =
        "d608f9e719806d9832516e5c1dac36b9491a2396f31dee8aa442a005b6f38564e2c807046a42da8f4192329d4bdc502e0ad4908ccf54bc1b42fa64d220e37843";

    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void signatureWithPlusInPathKeepsPlus() {
    GateioV4Digest gateioV4Digest = GateioV4Digest.createInstance("b");

    RestInvocation plus = org.mockito.Mockito.mock(RestInvocation.class);
    when(plus.getHttpMethod()).thenReturn("GET");
    when(plus.getPath()).thenReturn("api/v4/spot/currency_pairs/ON+CHAIN_USDT");
    when(plus.getQueryString()).thenReturn("");
    when(plus.getRequestBody()).thenReturn(null);
    Map<String, String> headers = new HashMap<>();
    headers.put("Timestamp", "1691707273890");
    when(plus.getHttpHeadersFromParams()).thenReturn(headers);

    RestInvocation encoded = org.mockito.Mockito.mock(RestInvocation.class);
    when(encoded.getHttpMethod()).thenReturn("GET");
    when(encoded.getPath()).thenReturn("api/v4/spot/currency_pairs/ON%2BCHAIN_USDT");
    when(encoded.getQueryString()).thenReturn("");
    when(encoded.getRequestBody()).thenReturn(null);
    when(encoded.getHttpHeadersFromParams()).thenReturn(headers);

    assertThat(gateioV4Digest.digestParams(plus)).isEqualTo(gateioV4Digest.digestParams(encoded));
  }

  @Test
  void signatureWithNullBody() {
    GateioV4Digest gateioV4Digest = GateioV4Digest.createInstance("b");

    when(restInvocation.getHttpMethod()).thenReturn("POST");
    when(restInvocation.getPath()).thenReturn("a");
    when(restInvocation.getQueryString()).thenReturn("?b=c");
    when(restInvocation.getRequestBody()).thenReturn(null);
    Map<String, String> headers = new HashMap<>();
    headers.put("Timestamp", "1691707273890");
    when(restInvocation.getHttpHeadersFromParams()).thenReturn(headers);

    String actual = gateioV4Digest.digestParams(restInvocation);
    String expected =
        "cc2c75d1db1a1fcf354f7bce55f3126c5a46829449e8f6c087b785d71b12aa142fee8fb9750f60a2cdea4fd84f8e7f1835a21a47d6709cc92b4ff757f7ccdbd1";

    assertThat(actual).isEqualTo(expected);
  }
}
