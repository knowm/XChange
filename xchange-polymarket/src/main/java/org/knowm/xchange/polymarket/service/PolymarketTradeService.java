package org.knowm.xchange.polymarket.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.exceptions.ExchangeException;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.polymarket.PolymarketAdapters;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.polymarket.dto.PolymarketException;
import org.knowm.xchange.polymarket.dto.trade.PolymarketClobOrder;
import org.knowm.xchange.polymarket.dto.trade.PolymarketOrderPayload;
import org.knowm.xchange.polymarket.dto.trade.PolymarketPlaceOrderRequest;
import org.knowm.xchange.polymarket.dto.trade.PolymarketPlaceOrderResponse;
import org.knowm.xchange.polymarket.eip712.PolymarketDomain;
import org.knowm.xchange.polymarket.eip712.PolymarketEIP712Signer;
import org.knowm.xchange.polymarket.eip712.PolymarketOrder;
import org.knowm.xchange.service.trade.TradeService;
import org.knowm.xchange.service.trade.params.CancelOrderByIdParams;
import org.knowm.xchange.service.trade.params.CancelOrderParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Polymarket CLOB trade service: builds the EIP-712 order struct from a {@link LimitOrder}, signs
 * it with the configured {@code signing_key}, and submits it with L2-authenticated REST calls.
 */
public class PolymarketTradeService extends PolymarketTradeServiceRaw implements TradeService {

  private static final Logger LOG = LoggerFactory.getLogger(PolymarketTradeService.class);

  private static final String ZERO_ADDRESS = "0x0000000000000000000000000000000000000000";

  /** USDC and Polymarket outcome tokens both use 6 decimals on Polygon. */
  private static final int TOKEN_DECIMALS = 6;

  private final SecureRandom random = new SecureRandom();

  public PolymarketTradeService(PolymarketExchange exchange) {
    super(exchange);
  }

  /**
   * Places a GTC limit order. The limit price is the outcome-token price in USDC (0..1) and the
   * amount is the number of outcome tokens.
   *
   * @return the CLOB order id
   */
  @Override
  public String placeLimitOrder(LimitOrder limitOrder) throws IOException {
    PolymarketOrder.SignatureType signatureType = signatureType();
    BigInteger signingKey = signingKey(signatureType);
    String tokenId = exchange.getTokenId(limitOrder.getInstrument());
    PolymarketOrder order = buildOrder(limitOrder, tokenId, signatureType);

    String signature =
        PolymarketEIP712Signer.signHex(PolymarketDomain.polygonCtfExchange(), order, signingKey);
    PolymarketOrderPayload payload =
        new PolymarketOrderPayload(
            order.getSalt().longValueExact(),
            order.getMaker(),
            order.getSigner(),
            order.getTaker(),
            order.getTokenId(),
            order.getMakerAmount(),
            order.getTakerAmount(),
            order.getExpiration(),
            order.getNonce(),
            order.getFeeRateBps(),
            order.getSide().name(),
            order.getSignatureType().getValue(),
            signature);

    PolymarketPlaceOrderResponse response =
        placePolymarketOrder(new PolymarketPlaceOrderRequest(payload, apiKey(), "GTC", false));
    if (Boolean.FALSE.equals(response.getSuccess())) {
      throw new ExchangeException("Polymarket rejected the order: " + response.getErrorMsg());
    }
    if (response.getOrderId() == null || response.getOrderId().isEmpty()) {
      throw new ExchangeException("Polymarket accepted the order but returned no order id");
    }
    return response.getOrderId();
  }

  @Override
  public boolean cancelOrder(String orderId) throws IOException {
    cancelPolymarketOrder(orderId);
    return true;
  }

  @Override
  public boolean cancelOrder(CancelOrderParams orderParams) throws IOException {
    if (orderParams instanceof CancelOrderByIdParams) {
      return cancelOrder(((CancelOrderByIdParams) orderParams).getOrderId());
    }
    throw new IllegalArgumentException("CancelOrderParams must implement CancelOrderByIdParams");
  }

  /**
   * Fetches the given order ids from the data API. Ids that cannot be fetched (e.g. expired out of
   * the data API's retention) are skipped with a warning rather than failing the whole call.
   */
  @Override
  public Collection<Order> getOrder(String... orderIds) throws IOException {
    List<Order> orders = new ArrayList<>();
    for (String orderId : orderIds) {
      try {
        PolymarketClobOrder order = getPolymarketOrder(orderId);
        if (order != null && order.getStatus() != null) {
          orders.add(PolymarketAdapters.adaptOrder(order, orderId));
        }
      } catch (ExchangeSecurityException e) {
        throw e;
      } catch (PolymarketException | ExchangeException | IOException e) {
        LOG.warn("Could not fetch Polymarket order {}: {}", orderId, e.toString());
      }
    }
    return orders;
  }

  // ──────────────────────────────────────────────────────────────────────
  // Order construction
  // ──────────────────────────────────────────────────────────────────────

  private PolymarketOrder buildOrder(
      LimitOrder limitOrder, String tokenId, PolymarketOrder.SignatureType signatureType) {
    BigDecimal price = limitOrder.getLimitPrice();
    BigDecimal size = limitOrder.getOriginalAmount();
    if (price == null || size == null) {
      throw new IllegalArgumentException("LimitOrder must have a limit price and original amount");
    }
    // Both legs are scaled to 6 decimals. Rounding is applied before the scale shift so
    // precision below the venue's grid is rounded rather than silently truncated.
    BigInteger tokens =
        size.setScale(TOKEN_DECIMALS, RoundingMode.HALF_UP)
            .movePointRight(TOKEN_DECIMALS)
            .toBigInteger();
    BigInteger usdc =
        price
            .multiply(size)
            .setScale(TOKEN_DECIMALS, RoundingMode.HALF_UP)
            .movePointRight(TOKEN_DECIMALS)
            .toBigInteger();

    boolean isBuy = limitOrder.getType() == OrderType.BID;

    // For POLY_PROXY / POLY_GNOSIS_SAFE the on-chain maker is the funder contract; the signer
    // stays the EOA whose key signs the order.
    String signer = address();
    String funder = funder();
    String maker =
        signatureType != PolymarketOrder.SignatureType.EOA && funder != null ? funder : signer;

    return PolymarketOrder.builder()
        .salt(BigInteger.valueOf(random.nextLong() & Long.MAX_VALUE))
        .maker(maker)
        .signer(signer)
        .taker(ZERO_ADDRESS)
        .tokenId(new BigInteger(tokenId))
        .makerAmount(isBuy ? usdc : tokens)
        .takerAmount(isBuy ? tokens : usdc)
        .expiration(BigInteger.ZERO)
        .nonce(BigInteger.ZERO)
        .feeRateBps(BigInteger.ZERO)
        .side(isBuy ? PolymarketOrder.Side.BUY : PolymarketOrder.Side.SELL)
        .signatureType(signatureType)
        .build();
  }

  private String funder() {
    Object value =
        exchange
            .getExchangeSpecification()
            .getExchangeSpecificParametersItem(PolymarketExchange.PARAM_FUNDER);
    return value == null || value.toString().isBlank() ? null : value.toString();
  }

  private BigInteger signingKey(PolymarketOrder.SignatureType signatureType) {
    Object value =
        exchange
            .getExchangeSpecification()
            .getExchangeSpecificParametersItem(PolymarketExchange.PARAM_SIGNING_KEY);
    String key = value == null ? null : value.toString();
    if (key == null || key.isBlank()) {
      throw new ExchangeSecurityException(
          "Placing Polymarket orders requires the signing_key parameter"
              + " (hex-encoded secp256k1 private key)");
    }
    BigInteger privateKey;
    try {
      String clean = key.startsWith("0x") || key.startsWith("0X") ? key.substring(2) : key;
      privateKey = new BigInteger(clean, 16);
    } catch (NumberFormatException e) {
      throw new ExchangeSecurityException("Failed to parse the Polymarket signing_key as hex", e);
    }
    // For EOA orders the venue recovers the signer from the signature and compares it to the
    // configured address; a mismatch would reject every order, so fail loudly up front. For
    // POLY_PROXY / POLY_GNOSIS_SAFE the signer must still be the key's own address, which the
    // caller supplies as the address while the funder holds the proxy/Safe.
    if (signatureType == PolymarketOrder.SignatureType.EOA) {
      String derived = PolymarketEIP712Signer.deriveAddress(privateKey);
      if (!derived.equalsIgnoreCase(address())) {
        throw new ExchangeSecurityException(
            "The signing_key derives to "
                + derived
                + " but the configured address is "
                + address()
                + " — the venue would reject every signed order");
      }
    }
    return privateKey;
  }
}
