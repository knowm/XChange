package org.knowm.xchange.polymarket.service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Mac;
import org.knowm.xchange.service.BaseParamsDigest;
import si.mazi.rescu.RestInvocation;

/**
 * Polymarket CLOB L2 request signer.
 *
 * <p>Signs {@code timestamp + method + path(+"?"+query) + body} with HMAC-SHA256. The API secret is
 * a URL-safe base64 encoded key, and the resulting signature is URL-safe base64 encoded as well,
 * matching Polymarket's reference clients. The timestamp is read back from the {@code
 * POLY_TIMESTAMP} header so both ends of the request use the same value.
 */
public final class PolymarketDigest extends BaseParamsDigest {

  private PolymarketDigest(byte[] secret) {
    super(secret, HMAC_SHA_256);
  }

  public static PolymarketDigest createInstance(String secretKey) {
    return secretKey == null ? null : new PolymarketDigest(decodeUrlSafeBase64(secretKey));
  }

  @Override
  public String digestParams(RestInvocation restInvocation) {
    String timestamp = restInvocation.getHttpHeadersFromParams().get("POLY_TIMESTAMP");
    return digest(
        timestamp,
        restInvocation.getHttpMethod(),
        pathWithQuery(restInvocation),
        restInvocation.getRequestBody());
  }

  /** Computes the signature over explicit values; the rescu-independent core of the digest. */
  public String digest(String timestamp, String method, String pathWithQuery, String body) {
    StringBuilder message = new StringBuilder();
    message.append(timestamp).append(method).append(pathWithQuery);
    if (body != null && !body.isEmpty()) {
      message.append(body);
    }
    Mac mac = getMac();
    mac.update(message.toString().getBytes(StandardCharsets.UTF_8));
    return Base64.getUrlEncoder().encodeToString(mac.doFinal());
  }

  private static String pathWithQuery(RestInvocation restInvocation) {
    String path = restInvocation.getPath();
    StringBuilder sb = new StringBuilder();
    if (!path.startsWith("/")) {
      sb.append('/');
    }
    sb.append(path);
    String query = restInvocation.getQueryString();
    if (query != null && !query.isEmpty()) {
      sb.append('?').append(query);
    }
    return sb.toString();
  }

  /**
   * Decodes the secret leniently: Polymarket issues URL-safe base64 secrets, but accept the
   * standard alphabet too (as the reference clients do).
   */
  private static byte[] decodeUrlSafeBase64(String secret) {
    return Base64.getUrlDecoder().decode(secret.trim().replace('+', '-').replace('/', '_'));
  }
}
