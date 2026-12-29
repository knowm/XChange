package org.knowm.xchange.polymarket.eip712;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.asn1.x9.X9IntegerConverter;
import org.bouncycastle.crypto.digests.KeccakDigest;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.ec.CustomNamedCurves;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.signers.ECDSASigner;
import org.bouncycastle.crypto.signers.HMacDSAKCalculator;
import org.bouncycastle.math.ec.ECAlgorithms;
import org.bouncycastle.math.ec.ECPoint;
import org.bouncycastle.math.ec.FixedPointCombMultiplier;
import org.bouncycastle.util.encoders.Hex;

/**
 * EIP-712 signer for Polymarket CLOB orders, built on Bouncy Castle primitives (Keccak-256 and
 * deterministic secp256k1 ECDSA per RFC 6979).
 *
 * <p>Pre-computes the canonical type hashes for the Polymarket {@code Order} struct and the {@code
 * EIP712Domain}, then exposes {@link #sign(PolymarketDomain, PolymarketOrder, BigInteger)} which
 * produces a 65-byte {@code r || s || v} signature compatible with the CTF Exchange contract's
 * {@code recover()}.
 *
 * <p>EIP-712 reference: {@code digest = keccak256(0x1901 || domainSeparator || structHash(order))}.
 * The struct hash for a fixed-types-only struct (no strings, no bytes, no nested structs) is simply
 * {@code keccak256(typeHash || abi.encode(field1, field2, ...))} where every word is a 32-byte
 * big-endian, zero-padded value.
 */
public final class PolymarketEIP712Signer {

  private static final X9ECParameters CURVE_PARAMS = CustomNamedCurves.getByName("secp256k1");
  private static final ECDomainParameters CURVE =
      new ECDomainParameters(
          CURVE_PARAMS.getCurve(), CURVE_PARAMS.getG(), CURVE_PARAMS.getN(), CURVE_PARAMS.getH());
  private static final BigInteger HALF_CURVE_ORDER = CURVE.getN().shiftRight(1);

  public static final byte[] DOMAIN_TYPEHASH =
      keccak256(
          "EIP712Domain(string name,string version,uint256 chainId,address verifyingContract)"
              .getBytes(StandardCharsets.UTF_8));

  public static final byte[] ORDER_TYPEHASH =
      keccak256(
          ("Order(uint256 salt,address maker,address signer,address taker,uint256 tokenId,"
                  + "uint256 makerAmount,uint256 takerAmount,uint256 expiration,uint256 nonce,"
                  + "uint256 feeRateBps,uint8 side,uint8 signatureType)")
              .getBytes(StandardCharsets.UTF_8));

  private PolymarketEIP712Signer() {}

  public static byte[] domainSeparator(PolymarketDomain domain) {
    ByteArrayOutputStream buf = new ByteArrayOutputStream(32 * 5);
    write(buf, DOMAIN_TYPEHASH);
    write(buf, keccak256(domain.getName().getBytes(StandardCharsets.UTF_8)));
    write(buf, keccak256(domain.getVersion().getBytes(StandardCharsets.UTF_8)));
    write(buf, toUint256(BigInteger.valueOf(domain.getChainId())));
    write(buf, addressTo32(domain.getVerifyingContract()));
    return keccak256(buf.toByteArray());
  }

  public static byte[] structHash(PolymarketOrder order) {
    ByteArrayOutputStream buf = new ByteArrayOutputStream(32 * 13);
    write(buf, ORDER_TYPEHASH);
    write(buf, toUint256(order.getSalt()));
    write(buf, addressTo32(order.getMaker()));
    write(buf, addressTo32(order.getSigner()));
    write(buf, addressTo32(order.getTaker()));
    write(buf, toUint256(order.getTokenId()));
    write(buf, toUint256(order.getMakerAmount()));
    write(buf, toUint256(order.getTakerAmount()));
    write(buf, toUint256(order.getExpiration()));
    write(buf, toUint256(order.getNonce()));
    write(buf, toUint256(order.getFeeRateBps()));
    write(buf, toUint256(BigInteger.valueOf(order.getSide().getValue())));
    write(buf, toUint256(BigInteger.valueOf(order.getSignatureType().getValue())));
    return keccak256(buf.toByteArray());
  }

  public static byte[] eip712Digest(PolymarketDomain domain, PolymarketOrder order) {
    ByteArrayOutputStream buf = new ByteArrayOutputStream(2 + 32 + 32);
    write(buf, new byte[] {0x19, 0x01});
    write(buf, domainSeparator(domain));
    write(buf, structHash(order));
    return keccak256(buf.toByteArray());
  }

  /**
   * Signs the EIP-712 digest of the given order with the given secp256k1 private key.
   *
   * @return a 65-byte {@code r || s || v} signature where {@code v} is 27 or 28
   */
  public static byte[] sign(PolymarketDomain domain, PolymarketOrder order, BigInteger privateKey) {
    return signDigest(eip712Digest(domain, order), privateKey);
  }

  /** Convenience: hex-encoded, {@code 0x}-prefixed signature. */
  public static String signHex(
      PolymarketDomain domain, PolymarketOrder order, BigInteger privateKey) {
    return "0x" + Hex.toHexString(sign(domain, order, privateKey));
  }

  /**
   * Signs a 32-byte digest, producing a canonical (low-{@code s}) recoverable signature. Uses the
   * deterministic RFC 6979 nonce so the same (digest, key) pair always yields the same signature.
   */
  public static byte[] signDigest(byte[] digest, BigInteger privateKey) {
    ECDSASigner signer = new ECDSASigner(new HMacDSAKCalculator(new SHA256Digest()));
    signer.init(true, new ECPrivateKeyParameters(privateKey, CURVE));
    BigInteger[] rs = signer.generateSignature(digest);
    BigInteger r = rs[0];
    BigInteger s = rs[1];
    if (s.compareTo(HALF_CURVE_ORDER) > 0) {
      s = CURVE.getN().subtract(s);
    }

    byte[] publicKey = publicKeyBytes(publicPointFromPrivate(privateKey));
    int recId = -1;
    for (int i = 0; i < 4; i++) {
      byte[] recovered = recoverPublicKey(digest, r, s, i);
      if (recovered != null && Arrays.equals(recovered, publicKey)) {
        recId = i;
        break;
      }
    }
    if (recId == -1) {
      throw new IllegalStateException(
          "Could not construct a recoverable signature (no recovery id matched)");
    }

    byte[] signature = new byte[65];
    System.arraycopy(toBytesPadded(r, 32), 0, signature, 0, 32);
    System.arraycopy(toBytesPadded(s, 32), 0, signature, 32, 32);
    signature[64] = (byte) (27 + recId);
    return signature;
  }

  /**
   * Recovers the Ethereum address that produced the given 65-byte {@code r || s || v} signature
   * over the given 32-byte digest, mirroring the on-chain {@code ecrecover}. Accepts {@code v} as
   * 27/28 or 0/1. Returns the lower-case {@code 0x}-prefixed address.
   */
  public static String recoverAddress(byte[] digest, byte[] signature) {
    if (signature.length != 65) {
      throw new IllegalArgumentException("Signature must be 65 bytes r||s||v");
    }
    BigInteger r = new BigInteger(1, Arrays.copyOfRange(signature, 0, 32));
    BigInteger s = new BigInteger(1, Arrays.copyOfRange(signature, 32, 64));
    int v = signature[64] & 0xFF;
    int recId = v >= 27 ? v - 27 : v;
    byte[] publicKey = recoverPublicKey(digest, r, s, recId);
    if (publicKey == null) {
      throw new IllegalArgumentException("Signature is not recoverable");
    }
    return addressFromPublicKey(publicKey);
  }

  /** Derives the lower-case {@code 0x}-prefixed Ethereum address of a secp256k1 private key. */
  public static String deriveAddress(BigInteger privateKey) {
    return addressFromPublicKey(publicKeyBytes(publicPointFromPrivate(privateKey)));
  }

  /** Keccak-256 as used by Ethereum (not the padded SHA3-256 FIPS variant). */
  public static byte[] keccak256(byte[] input) {
    KeccakDigest digest = new KeccakDigest(256);
    digest.update(input, 0, input.length);
    byte[] out = new byte[32];
    digest.doFinal(out, 0);
    return out;
  }

  // ──────────────────────────────────────────────────────────────────────
  // secp256k1 internals
  // ──────────────────────────────────────────────────────────────────────

  private static ECPoint publicPointFromPrivate(BigInteger privateKey) {
    BigInteger key =
        privateKey.bitLength() > CURVE.getN().bitLength()
            ? privateKey.mod(CURVE.getN())
            : privateKey;
    return new FixedPointCombMultiplier().multiply(CURVE.getG(), key);
  }

  /** Uncompressed public key without the {@code 0x04} prefix: 32-byte X || 32-byte Y. */
  private static byte[] publicKeyBytes(ECPoint point) {
    byte[] encoded = point.getEncoded(false);
    return Arrays.copyOfRange(encoded, 1, encoded.length);
  }

  private static String addressFromPublicKey(byte[] publicKey64) {
    byte[] hash = keccak256(publicKey64);
    return "0x" + Hex.toHexString(Arrays.copyOfRange(hash, 12, 32)).toLowerCase(Locale.ROOT);
  }

  /**
   * Standard SEC 1 v2.0, section 4.1.6 public key recovery: returns the 64-byte public key that
   * produced signature {@code (r, s)} with recovery id {@code recId} over {@code digest}, or {@code
   * null} if the candidate is invalid for this recovery id.
   */
  private static byte[] recoverPublicKey(byte[] digest, BigInteger r, BigInteger s, int recId) {
    BigInteger n = CURVE.getN();
    BigInteger x = r.add(BigInteger.valueOf(recId / 2L).multiply(n));
    BigInteger prime = CURVE_PARAMS.getCurve().getField().getCharacteristic();
    if (x.compareTo(prime) >= 0) {
      return null;
    }
    ECPoint rPoint = decompressKey(x, (recId & 1) == 1);
    if (!rPoint.multiply(n).isInfinity()) {
      return null;
    }
    BigInteger e = new BigInteger(1, digest);
    BigInteger eInv = BigInteger.ZERO.subtract(e).mod(n);
    BigInteger rInv = r.modInverse(n);
    BigInteger srInv = rInv.multiply(s).mod(n);
    BigInteger eInvRInv = rInv.multiply(eInv).mod(n);
    ECPoint q = ECAlgorithms.sumOfTwoMultiplies(CURVE.getG(), eInvRInv, rPoint, srInv);
    if (q.isInfinity()) {
      return null;
    }
    return publicKeyBytes(q.normalize());
  }

  private static ECPoint decompressKey(BigInteger x, boolean yBit) {
    X9IntegerConverter x9 = new X9IntegerConverter();
    byte[] compEnc = x9.integerToBytes(x, 1 + x9.getByteLength(CURVE.getCurve()));
    compEnc[0] = (byte) (yBit ? 0x03 : 0x02);
    return CURVE.getCurve().decodePoint(compEnc);
  }

  // ──────────────────────────────────────────────────────────────────────
  // ABI encoding helpers — fixed types only (uint256 and address). Each
  // value is a 32-byte big-endian, zero-padded word.
  // ──────────────────────────────────────────────────────────────────────

  private static byte[] toUint256(BigInteger value) {
    if (value.signum() < 0) {
      throw new IllegalArgumentException("uint256 cannot be negative: " + value);
    }
    if (value.bitLength() > 256) {
      throw new IllegalArgumentException("Value does not fit in uint256: " + value);
    }
    return toBytesPadded(value, 32);
  }

  private static byte[] toBytesPadded(BigInteger value, int length) {
    byte[] full = new byte[length];
    byte[] raw = value.toByteArray();
    // raw may carry a leading sign byte; copy only the least significant bytes.
    int start = raw.length > length ? raw.length - length : 0;
    int len = raw.length - start;
    System.arraycopy(raw, start, full, length - len, len);
    return full;
  }

  private static byte[] addressTo32(String hexAddress) {
    if (hexAddress == null) {
      throw new IllegalArgumentException("address is null");
    }
    String clean =
        hexAddress.startsWith("0x") || hexAddress.startsWith("0X")
            ? hexAddress.substring(2)
            : hexAddress;
    if (clean.length() != 40) {
      throw new IllegalArgumentException("address must be 20 bytes of hex: " + hexAddress);
    }
    byte[] address = Hex.decode(clean);
    byte[] full = new byte[32];
    System.arraycopy(address, 0, full, 12, 20);
    return full;
  }

  private static void write(ByteArrayOutputStream buf, byte[] bytes) {
    buf.write(bytes, 0, bytes.length);
  }
}
