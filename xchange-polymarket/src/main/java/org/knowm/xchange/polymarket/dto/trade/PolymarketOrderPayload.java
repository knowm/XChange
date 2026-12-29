package org.knowm.xchange.polymarket.dto.trade;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigInteger;

/**
 * The signed order object POSTed to {@code /order}, matching the serialization of Polymarket's
 * reference clients: {@code salt} is a JSON number, the uint256 fields are decimal strings, {@code
 * side} is {@code "BUY"}/{@code "SELL"}, {@code signatureType} is an integer and {@code signature}
 * is the {@code 0x}-prefixed 65-byte hex signature.
 */
public class PolymarketOrderPayload {

  private final long salt;
  private final String maker;
  private final String signer;
  private final String taker;
  private final String tokenId;
  private final String makerAmount;
  private final String takerAmount;
  private final String expiration;
  private final String nonce;
  private final String feeRateBps;
  private final String side;
  private final int signatureType;
  private final String signature;

  public PolymarketOrderPayload(
      long salt,
      String maker,
      String signer,
      String taker,
      BigInteger tokenId,
      BigInteger makerAmount,
      BigInteger takerAmount,
      BigInteger expiration,
      BigInteger nonce,
      BigInteger feeRateBps,
      String side,
      int signatureType,
      String signature) {
    this.salt = salt;
    this.maker = maker;
    this.signer = signer;
    this.taker = taker;
    this.tokenId = tokenId.toString();
    this.makerAmount = makerAmount.toString();
    this.takerAmount = takerAmount.toString();
    this.expiration = expiration.toString();
    this.nonce = nonce.toString();
    this.feeRateBps = feeRateBps.toString();
    this.side = side;
    this.signatureType = signatureType;
    this.signature = signature;
  }

  @JsonProperty("salt")
  public long getSalt() {
    return salt;
  }

  @JsonProperty("maker")
  public String getMaker() {
    return maker;
  }

  @JsonProperty("signer")
  public String getSigner() {
    return signer;
  }

  @JsonProperty("taker")
  public String getTaker() {
    return taker;
  }

  @JsonProperty("tokenId")
  public String getTokenId() {
    return tokenId;
  }

  @JsonProperty("makerAmount")
  public String getMakerAmount() {
    return makerAmount;
  }

  @JsonProperty("takerAmount")
  public String getTakerAmount() {
    return takerAmount;
  }

  @JsonProperty("expiration")
  public String getExpiration() {
    return expiration;
  }

  @JsonProperty("nonce")
  public String getNonce() {
    return nonce;
  }

  @JsonProperty("feeRateBps")
  public String getFeeRateBps() {
    return feeRateBps;
  }

  @JsonProperty("side")
  public String getSide() {
    return side;
  }

  @JsonProperty("signatureType")
  public int getSignatureType() {
    return signatureType;
  }

  @JsonProperty("signature")
  public String getSignature() {
    return signature;
  }
}
