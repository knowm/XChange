package org.knowm.xchange.kalshi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import si.mazi.rescu.RestInvocation;

public class KalshiDigestTest {

  // A throwaway RSA key pair generated at test runtime; no real credentials are involved.
  private static KeyPair keyPair;

  @BeforeAll
  static void generateKeyPair() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    keyPair = generator.generateKeyPair();
  }

  @Test
  void signsWithBareBase64Pkcs8Key() throws Exception {
    KalshiDigest digest =
        KalshiDigest.createInstance(
            Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded()));

    String signature = digest.sign("1700000000000GET/trade-api/v2/portfolio/balance");

    assertThat(verify("1700000000000GET/trade-api/v2/portfolio/balance", signature)).isTrue();
  }

  @Test
  void signsWithPemEncodedPkcs8Key() throws Exception {
    KalshiDigest digest =
        KalshiDigest.createInstance(pem("PRIVATE KEY", keyPair.getPrivate().getEncoded()));

    String signature = digest.sign("message");

    assertThat(verify("message", signature)).isTrue();
  }

  @Test
  void signsWithPemEncodedPkcs1Key() throws Exception {
    byte[] pkcs1 = extractPkcs1(keyPair.getPrivate().getEncoded());
    KalshiDigest digest = KalshiDigest.createInstance(pem("RSA PRIVATE KEY", pkcs1));

    String signature = digest.sign("message");

    assertThat(verify("message", signature)).isTrue();
  }

  @Test
  void returnsNullForMissingKey() {
    assertThat(KalshiDigest.createInstance(null)).isNull();
  }

  @Test
  void digestParamsSignsTimestampMethodAndPath() throws Exception {
    KalshiDigest digest =
        KalshiDigest.createInstance(
            Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded()));
    Map<String, String> headers = new HashMap<>();
    headers.put("KALSHI-ACCESS-TIMESTAMP", "1700000000000");
    RestInvocation invocation = mock(RestInvocation.class);
    when(invocation.getHttpHeadersFromParams()).thenReturn(headers);
    when(invocation.getHttpMethod()).thenReturn("GET");
    when(invocation.getPath()).thenReturn("trade-api/v2/portfolio/balance");

    String signature = digest.digestParams(invocation);

    assertThat(verify("1700000000000GET/trade-api/v2/portfolio/balance", signature)).isTrue();
  }

  private static boolean verify(String message, String base64Signature) throws Exception {
    Signature verifier = Signature.getInstance("RSASSA-PSS");
    verifier.setParameter(new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1));
    verifier.initVerify(keyPair.getPublic());
    verifier.update(message.getBytes(StandardCharsets.UTF_8));
    return verifier.verify(Base64.getDecoder().decode(base64Signature));
  }

  private static String pem(String type, byte[] der) {
    String dashes = "-----";
    return dashes
        + "BEGIN "
        + type
        + dashes
        + "\n"
        + Base64.getMimeEncoder().encodeToString(der)
        + "\n"
        + dashes
        + "END "
        + type
        + dashes
        + "\n";
  }

  /**
   * Extracts the PKCS#1 {@code RSAPrivateKey} octets from a PKCS#8 {@code PrivateKeyInfo}
   * structure: SEQUENCE { INTEGER version, SEQUENCE algorithm, OCTET STRING privateKey }.
   */
  private static byte[] extractPkcs1(byte[] pkcs8) {
    int[] position = {0};
    expectTag(pkcs8, position, 0x30);
    readLength(pkcs8, position); // enter the outer sequence
    expectTag(pkcs8, position, 0x02);
    int versionLength = readLength(pkcs8, position);
    position[0] += versionLength; // skip the version
    expectTag(pkcs8, position, 0x30);
    int algorithmLength = readLength(pkcs8, position);
    position[0] += algorithmLength; // skip the algorithm identifier
    expectTag(pkcs8, position, 0x04);
    int length = readLength(pkcs8, position);
    return Arrays.copyOfRange(pkcs8, position[0], position[0] + length);
  }

  private static void expectTag(byte[] der, int[] position, int tag) {
    if ((der[position[0]++] & 0xFF) != tag) {
      throw new IllegalStateException("Unexpected DER tag");
    }
  }

  private static int readLength(byte[] der, int[] position) {
    int first = der[position[0]++] & 0xFF;
    if (first < 0x80) {
      return first;
    }
    int numBytes = first & 0x7F;
    int length = 0;
    for (int i = 0; i < numBytes; i++) {
      length = (length << 8) | (der[position[0]++] & 0xFF);
    }
    return length;
  }
}
