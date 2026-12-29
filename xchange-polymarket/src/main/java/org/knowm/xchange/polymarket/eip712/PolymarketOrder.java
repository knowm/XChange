package org.knowm.xchange.polymarket.eip712;

import java.math.BigInteger;

/**
 * Polymarket CLOB order matching the on-chain {@code Order} struct used by the CTF Exchange. Field
 * layout, types and ordering are EIP-712 sensitive — they must match the canonical Order type
 * string used to derive {@link PolymarketEIP712Signer#ORDER_TYPEHASH}.
 */
public final class PolymarketOrder {

  public enum Side {
    BUY(0),
    SELL(1);

    private final int value;

    Side(int value) {
      this.value = value;
    }

    public int getValue() {
      return value;
    }
  }

  /**
   * How the CTF Exchange validates the order signature.
   *
   * <ul>
   *   <li>{@link #EOA} — the maker is an externally owned account and signed the order itself.
   *   <li>{@link #POLY_PROXY} — the maker is a Polymarket proxy wallet; the signature comes from
   *       the EOA that owns the proxy.
   *   <li>{@link #POLY_GNOSIS_SAFE} — the maker is a Gnosis Safe; the signature comes from an EOA
   *       owner of the Safe.
   * </ul>
   */
  public enum SignatureType {
    EOA(0),
    POLY_PROXY(1),
    POLY_GNOSIS_SAFE(2);

    private final int value;

    SignatureType(int value) {
      this.value = value;
    }

    public int getValue() {
      return value;
    }

    public static SignatureType fromValue(int value) {
      for (SignatureType type : values()) {
        if (type.value == value) {
          return type;
        }
      }
      throw new IllegalArgumentException("Unknown signature type: " + value);
    }
  }

  private final BigInteger salt;
  private final String maker;
  private final String signer;
  private final String taker;
  private final BigInteger tokenId;
  private final BigInteger makerAmount;
  private final BigInteger takerAmount;
  private final BigInteger expiration;
  private final BigInteger nonce;
  private final BigInteger feeRateBps;
  private final Side side;
  private final SignatureType signatureType;

  private PolymarketOrder(Builder builder) {
    this.salt = builder.salt;
    this.maker = builder.maker;
    this.signer = builder.signer;
    this.taker = builder.taker;
    this.tokenId = builder.tokenId;
    this.makerAmount = builder.makerAmount;
    this.takerAmount = builder.takerAmount;
    this.expiration = builder.expiration;
    this.nonce = builder.nonce;
    this.feeRateBps = builder.feeRateBps;
    this.side = builder.side;
    this.signatureType = builder.signatureType;
  }

  public BigInteger getSalt() {
    return salt;
  }

  public String getMaker() {
    return maker;
  }

  public String getSigner() {
    return signer;
  }

  public String getTaker() {
    return taker;
  }

  public BigInteger getTokenId() {
    return tokenId;
  }

  public BigInteger getMakerAmount() {
    return makerAmount;
  }

  public BigInteger getTakerAmount() {
    return takerAmount;
  }

  public BigInteger getExpiration() {
    return expiration;
  }

  public BigInteger getNonce() {
    return nonce;
  }

  public BigInteger getFeeRateBps() {
    return feeRateBps;
  }

  public Side getSide() {
    return side;
  }

  public SignatureType getSignatureType() {
    return signatureType;
  }

  public static Builder builder() {
    return new Builder();
  }

  public static final class Builder {
    private BigInteger salt;
    private String maker;
    private String signer;
    private String taker = "0x0000000000000000000000000000000000000000";
    private BigInteger tokenId;
    private BigInteger makerAmount;
    private BigInteger takerAmount;
    private BigInteger expiration = BigInteger.ZERO;
    private BigInteger nonce = BigInteger.ZERO;
    private BigInteger feeRateBps = BigInteger.ZERO;
    private Side side;
    private SignatureType signatureType = SignatureType.EOA;

    public Builder salt(BigInteger value) {
      this.salt = value;
      return this;
    }

    public Builder maker(String value) {
      this.maker = value;
      return this;
    }

    public Builder signer(String value) {
      this.signer = value;
      return this;
    }

    public Builder taker(String value) {
      this.taker = value;
      return this;
    }

    public Builder tokenId(BigInteger value) {
      this.tokenId = value;
      return this;
    }

    public Builder makerAmount(BigInteger value) {
      this.makerAmount = value;
      return this;
    }

    public Builder takerAmount(BigInteger value) {
      this.takerAmount = value;
      return this;
    }

    public Builder expiration(BigInteger value) {
      this.expiration = value;
      return this;
    }

    public Builder nonce(BigInteger value) {
      this.nonce = value;
      return this;
    }

    public Builder feeRateBps(BigInteger value) {
      this.feeRateBps = value;
      return this;
    }

    public Builder side(Side value) {
      this.side = value;
      return this;
    }

    public Builder signatureType(SignatureType value) {
      this.signatureType = value;
      return this;
    }

    public PolymarketOrder build() {
      if (salt == null
          || maker == null
          || signer == null
          || taker == null
          || tokenId == null
          || makerAmount == null
          || takerAmount == null
          || expiration == null
          || nonce == null
          || feeRateBps == null
          || side == null
          || signatureType == null) {
        throw new IllegalStateException("PolymarketOrder requires every field to be set");
      }
      return new PolymarketOrder(this);
    }
  }
}
