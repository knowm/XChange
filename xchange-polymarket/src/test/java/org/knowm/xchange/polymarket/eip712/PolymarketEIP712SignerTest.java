package org.knowm.xchange.polymarket.eip712;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import org.bouncycastle.util.encoders.Hex;
import org.junit.jupiter.api.Test;

/**
 * Verifies the EIP-712 signing implementation against the canonical type strings, well-known
 * Keccak-256 and address-derivation vectors, independently derived encoding fixtures, and a
 * sign/recover round trip.
 */
class PolymarketEIP712SignerTest {

  private static final String DOMAIN_TYPE =
      "EIP712Domain(string name,string version,uint256 chainId,address verifyingContract)";

  private static final String ORDER_TYPE =
      "Order(uint256 salt,address maker,address signer,address taker,uint256 tokenId,"
          + "uint256 makerAmount,uint256 takerAmount,uint256 expiration,uint256 nonce,"
          + "uint256 feeRateBps,uint8 side,uint8 signatureType)";

  /** Polygon mainnet CTF Exchange contract used by Polymarket. */
  private static final String POLYMARKET_CTF_EXCHANGE =
      "0x4bFb41d5B3570DeFd03C39a9A4D8dE6Bd8B8982E";

  /**
   * Private key 0x...01 — THE well-known dummy test vector (the smallest valid secp256k1 key). It
   * is public knowledge, holds no funds, and must never be used outside tests.
   */
  private static final BigInteger TEST_KEY = BigInteger.ONE;

  /** The equally well-known Ethereum address of private key 1. */
  private static final String TEST_KEY_ADDRESS = "0x7e5f4552091a69125d5dfcb7b8c2659029395bdf";

  @Test
  void keccak256_matchesWellKnownVectors() {
    // Keccak-256 (the pre-FIPS padding Ethereum uses), not SHA3-256.
    assertThat(Hex.toHexString(PolymarketEIP712Signer.keccak256(new byte[0])))
        .isEqualTo("c5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470");
    assertThat(
            Hex.toHexString(
                PolymarketEIP712Signer.keccak256("abc".getBytes(StandardCharsets.UTF_8))))
        .isEqualTo("4e03657aea45a94fc7d47ba826c8d667c0d1e6e33a64a036ec44f58fa12d6c45");
  }

  @Test
  void deriveAddress_matchesWellKnownVectors() {
    // Addresses of private keys 1 and 2 — standard public test vectors.
    assertThat(PolymarketEIP712Signer.deriveAddress(BigInteger.ONE)).isEqualTo(TEST_KEY_ADDRESS);
    assertThat(PolymarketEIP712Signer.deriveAddress(BigInteger.TWO))
        .isEqualTo("0x2b5ad5c4795c026514f8317c7a215e218dccd6cf");
  }

  @Test
  void typeHashes_matchKeccakOfCanonicalStrings() {
    assertThat(PolymarketEIP712Signer.DOMAIN_TYPEHASH)
        .isEqualTo(PolymarketEIP712Signer.keccak256(DOMAIN_TYPE.getBytes(StandardCharsets.UTF_8)));
    assertThat(PolymarketEIP712Signer.ORDER_TYPEHASH)
        .isEqualTo(PolymarketEIP712Signer.keccak256(ORDER_TYPE.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void polygonDomain_hasProductionParameters() {
    PolymarketDomain polygon = PolymarketDomain.polygonCtfExchange();
    assertThat(polygon.getVerifyingContract()).isEqualToIgnoringCase(POLYMARKET_CTF_EXCHANGE);
    assertThat(polygon.getChainId()).isEqualTo(137L);
    assertThat(polygon.getName()).isEqualTo("Polymarket CTF Exchange");
    assertThat(polygon.getVersion()).isEqualTo("1");
  }

  /**
   * Rebuilds the domain separator from primitives exactly per the EIP-712 spec and asserts the
   * production implementation matches, catching regressions that shuffle word order, drop a hash or
   * pad an address wrong.
   */
  @Test
  void domainSeparator_matchesIndependentlyDerivedFixture() {
    PolymarketDomain polygon = PolymarketDomain.polygonCtfExchange();

    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    writeAll(
        buf,
        PolymarketEIP712Signer.keccak256(DOMAIN_TYPE.getBytes(StandardCharsets.UTF_8)),
        PolymarketEIP712Signer.keccak256(polygon.getName().getBytes(StandardCharsets.UTF_8)),
        PolymarketEIP712Signer.keccak256(polygon.getVersion().getBytes(StandardCharsets.UTF_8)),
        pad32(BigInteger.valueOf(polygon.getChainId())),
        padAddress(polygon.getVerifyingContract()));
    byte[] expected = PolymarketEIP712Signer.keccak256(buf.toByteArray());

    assertThat(PolymarketEIP712Signer.domainSeparator(polygon)).isEqualTo(expected).hasSize(32);
  }

  @Test
  void structHash_matchesIndependentlyDerivedFixture() {
    PolymarketOrder order =
        PolymarketOrder.builder()
            .salt(BigInteger.valueOf(0x12345L))
            .maker("0x1111111111111111111111111111111111111111")
            .signer("0x2222222222222222222222222222222222222222")
            .taker("0x0000000000000000000000000000000000000000")
            .tokenId(BigInteger.TEN.pow(70).add(BigInteger.valueOf(7))) // very large uint256
            .makerAmount(BigInteger.valueOf(4_200_000L))
            .takerAmount(BigInteger.valueOf(10_000_000L))
            .expiration(BigInteger.ZERO)
            .nonce(BigInteger.ONE)
            .feeRateBps(BigInteger.ZERO)
            .side(PolymarketOrder.Side.BUY)
            .signatureType(PolymarketOrder.SignatureType.EOA)
            .build();

    ByteArrayOutputStream buf = new ByteArrayOutputStream();
    writeAll(
        buf,
        PolymarketEIP712Signer.keccak256(ORDER_TYPE.getBytes(StandardCharsets.UTF_8)),
        pad32(order.getSalt()),
        padAddress(order.getMaker()),
        padAddress(order.getSigner()),
        padAddress(order.getTaker()),
        pad32(order.getTokenId()),
        pad32(order.getMakerAmount()),
        pad32(order.getTakerAmount()),
        pad32(order.getExpiration()),
        pad32(order.getNonce()),
        pad32(order.getFeeRateBps()),
        pad32(BigInteger.ZERO), // side BUY = 0
        pad32(BigInteger.ZERO)); // signatureType EOA = 0
    byte[] expected = PolymarketEIP712Signer.keccak256(buf.toByteArray());

    assertThat(PolymarketEIP712Signer.structHash(order)).isEqualTo(expected);
  }

  @Test
  void signatureRoundtrip_recoversSignerAddress() {
    PolymarketOrder order =
        PolymarketOrder.builder()
            .salt(BigInteger.valueOf(42L))
            .maker(TEST_KEY_ADDRESS)
            .signer(TEST_KEY_ADDRESS)
            .taker("0x0000000000000000000000000000000000000000")
            .tokenId(
                new BigInteger(
                    "21742635242834006530489945200236402324908953931649808801550993071375924765352"))
            .makerAmount(new BigInteger("100000"))
            .takerAmount(new BigInteger("200000"))
            .expiration(BigInteger.valueOf(1750000000L))
            .nonce(BigInteger.ZERO)
            .feeRateBps(BigInteger.ZERO)
            .side(PolymarketOrder.Side.BUY)
            .signatureType(PolymarketOrder.SignatureType.EOA)
            .build();

    PolymarketDomain domain = PolymarketDomain.polygonCtfExchange();
    byte[] digest = PolymarketEIP712Signer.eip712Digest(domain, order);
    assertThat(digest).hasSize(32);

    byte[] signature = PolymarketEIP712Signer.sign(domain, order, TEST_KEY);
    assertThat(signature).hasSize(65);
    // v is in the standard {27, 28} range.
    assertThat(signature[64] & 0xFF).isIn(27, 28);

    // RFC 6979 makes the signature deterministic.
    assertThat(PolymarketEIP712Signer.sign(domain, order, TEST_KEY)).isEqualTo(signature);

    // Recovering the signer from digest + signature yields our address — exactly what the
    // on-chain CTF Exchange recover() check does.
    assertThat(PolymarketEIP712Signer.recoverAddress(digest, signature))
        .isEqualToIgnoringCase(TEST_KEY_ADDRESS);
  }

  @Test
  void polyProxySignature_makerDiffersFromSignerButRecoversSignerAddress() {
    // For POLY_PROXY orders the on-chain maker is the proxy contract, but the signature comes
    // from the owning EOA's private key.
    String proxy = "0xDEADBEEF00000000000000000000000000000042";

    PolymarketOrder order =
        PolymarketOrder.builder()
            .salt(BigInteger.valueOf(7L))
            .maker(proxy)
            .signer(TEST_KEY_ADDRESS)
            .taker("0x0000000000000000000000000000000000000000")
            .tokenId(BigInteger.valueOf(123L))
            .makerAmount(BigInteger.valueOf(1_000_000L))
            .takerAmount(BigInteger.valueOf(2_000_000L))
            .expiration(BigInteger.ZERO)
            .nonce(BigInteger.ZERO)
            .feeRateBps(BigInteger.ZERO)
            .side(PolymarketOrder.Side.SELL)
            .signatureType(PolymarketOrder.SignatureType.POLY_PROXY)
            .build();

    PolymarketDomain domain = PolymarketDomain.polygonCtfExchange();
    byte[] digest = PolymarketEIP712Signer.eip712Digest(domain, order);
    byte[] signature = PolymarketEIP712Signer.sign(domain, order, TEST_KEY);

    String recovered = PolymarketEIP712Signer.recoverAddress(digest, signature);
    assertThat(recovered).isEqualToIgnoringCase(TEST_KEY_ADDRESS);
    assertThat(recovered).isNotEqualToIgnoringCase(proxy);
  }

  // ──────────────────────────────────────────────────────────────────────
  // Independent (test-local) EIP-712 word encoders
  // ──────────────────────────────────────────────────────────────────────

  private static void writeAll(ByteArrayOutputStream buf, byte[]... words) {
    for (byte[] word : words) {
      buf.write(word, 0, word.length);
    }
  }

  private static byte[] pad32(BigInteger value) {
    byte[] full = new byte[32];
    byte[] raw = value.toByteArray();
    int start = raw.length > 32 ? raw.length - 32 : 0;
    int len = raw.length - start;
    System.arraycopy(raw, start, full, 32 - len, len);
    return full;
  }

  private static byte[] padAddress(String hex) {
    byte[] address = Hex.decode(hex.startsWith("0x") ? hex.substring(2) : hex);
    byte[] full = new byte[32];
    System.arraycopy(address, 0, full, 12, 20);
    return full;
  }
}
