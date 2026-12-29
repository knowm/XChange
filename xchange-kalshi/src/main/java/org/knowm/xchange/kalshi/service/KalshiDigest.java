package org.knowm.xchange.kalshi.service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.PSSParameterSpec;
import java.util.Base64;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.kalshi.KalshiAuthenticated;
import si.mazi.rescu.ParamsDigest;
import si.mazi.rescu.RestInvocation;

/**
 * Signs Kalshi requests with RSA-PSS (SHA-256, MGF1-SHA-256, 32 byte salt) over {@code timestamp +
 * method + path}, as described in the Kalshi API documentation. The path includes the {@code
 * /trade-api/v2} prefix and excludes the query string.
 *
 * <p>The private key may be supplied as a PEM encoded PKCS#8 or PKCS#1 (RSA) key, or as plain
 * base64 encoded PKCS#8 DER.
 */
public class KalshiDigest implements ParamsDigest {

  /** DER encoding of the PKCS#1 rsaEncryption AlgorithmIdentifier. */
  private static final byte[] RSA_ALGORITHM_IDENTIFIER = {
    0x30,
    0x0D,
    0x06,
    0x09,
    0x2A,
    (byte) 0x86,
    0x48,
    (byte) 0x86,
    (byte) 0xF7,
    0x0D,
    0x01,
    0x01,
    0x01,
    0x05,
    0x00
  };

  private final PrivateKey privateKey;

  private KalshiDigest(String privateKeyMaterial) {
    this.privateKey = parsePrivateKey(privateKeyMaterial);
  }

  public static KalshiDigest createInstance(String privateKeyMaterial) {
    return privateKeyMaterial == null ? null : new KalshiDigest(privateKeyMaterial);
  }

  @Override
  public String digestParams(RestInvocation restInvocation) {
    String timestamp =
        restInvocation.getHttpHeadersFromParams().get(KalshiAuthenticated.ACCESS_TIMESTAMP);
    return sign(timestamp + restInvocation.getHttpMethod() + "/" + restInvocation.getPath());
  }

  /** Signs the given message and returns the base64 encoded signature. */
  public String sign(String message) {
    try {
      Signature signature = Signature.getInstance("RSASSA-PSS");
      signature.setParameter(
          new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1));
      signature.initSign(privateKey);
      signature.update(message.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(signature.sign());
    } catch (Exception e) {
      throw new ExchangeSecurityException("Cannot sign Kalshi request", e);
    }
  }

  private static PrivateKey parsePrivateKey(String privateKeyMaterial) {
    try {
      boolean pkcs1 = privateKeyMaterial.contains("RSA PRIVATE KEY");
      String base64 = privateKeyMaterial.replaceAll("-{5}[A-Z ]+-{5}", "").replaceAll("\\s+", "");
      byte[] der = Base64.getDecoder().decode(base64);
      if (pkcs1) {
        der = wrapPkcs1InPkcs8(der);
      }
      return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    } catch (Exception e) {
      throw new ExchangeSecurityException("Cannot parse Kalshi private key", e);
    }
  }

  /**
   * Wraps a PKCS#1 {@code RSAPrivateKey} structure in a PKCS#8 {@code PrivateKeyInfo} envelope so
   * it can be read by the standard {@link KeyFactory} without extra dependencies.
   */
  static byte[] wrapPkcs1InPkcs8(byte[] pkcs1) {
    byte[] version = {0x02, 0x01, 0x00};
    byte[] keyOctetString = derEncode((byte) 0x04, pkcs1);
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    body.writeBytes(version);
    body.writeBytes(RSA_ALGORITHM_IDENTIFIER);
    body.writeBytes(keyOctetString);
    return derEncode((byte) 0x30, body.toByteArray());
  }

  private static byte[] derEncode(byte tag, byte[] content) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(tag);
    int length = content.length;
    if (length < 0x80) {
      out.write(length);
    } else {
      int lengthBytes = (Integer.SIZE - Integer.numberOfLeadingZeros(length) + 7) / 8;
      out.write(0x80 | lengthBytes);
      for (int i = lengthBytes - 1; i >= 0; i--) {
        out.write(length >> (8 * i));
      }
    }
    out.writeBytes(content);
    return out.toByteArray();
  }
}
