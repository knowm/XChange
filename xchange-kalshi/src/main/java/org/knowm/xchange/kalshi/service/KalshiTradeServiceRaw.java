package org.knowm.xchange.kalshi.service;

import java.io.IOException;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.kalshi.dto.trade.KalshiCancelOrderResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiCreateOrderRequest;
import org.knowm.xchange.kalshi.dto.trade.KalshiCreateOrderResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiFillsResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiOrder;
import org.knowm.xchange.kalshi.dto.trade.KalshiOrdersResponse;

public class KalshiTradeServiceRaw extends KalshiBaseService {

  protected KalshiTradeServiceRaw(KalshiExchange exchange) {
    super(exchange);
  }

  public KalshiCreateOrderResponse placeKalshiOrder(KalshiCreateOrderRequest request)
      throws IOException {
    checkAuthenticated();
    return kalshi.createOrder(request, apiKey, signatureCreator, timestamp());
  }

  /**
   * Cancels an order. The market ticker is optional but recommended: Kalshi uses it to route the
   * cancellation to the right exchange shard.
   */
  public KalshiCancelOrderResponse cancelKalshiOrder(String orderId, String marketTicker)
      throws IOException {
    checkAuthenticated();
    return kalshi.cancelOrder(orderId, marketTicker, apiKey, signatureCreator, timestamp());
  }

  public KalshiOrder getKalshiOrder(String orderId) throws IOException {
    checkAuthenticated();
    return kalshi.getOrder(orderId, apiKey, signatureCreator, timestamp()).getOrder();
  }

  public KalshiOrdersResponse getKalshiOrders(
      String marketTicker, String status, Integer limit, String cursor) throws IOException {
    checkAuthenticated();
    return kalshi.getOrders(
        marketTicker, status, limit, cursor, apiKey, signatureCreator, timestamp());
  }

  public KalshiFillsResponse getKalshiFills(
      String marketTicker, String orderId, Integer limit, String cursor) throws IOException {
    checkAuthenticated();
    return kalshi.getFills(
        marketTicker, orderId, limit, cursor, apiKey, signatureCreator, timestamp());
  }
}
