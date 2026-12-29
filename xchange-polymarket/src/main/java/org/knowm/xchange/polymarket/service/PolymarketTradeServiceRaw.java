package org.knowm.xchange.polymarket.service;

import java.io.IOException;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.polymarket.dto.PolymarketException;
import org.knowm.xchange.polymarket.dto.trade.PolymarketCancelOrderRequest;
import org.knowm.xchange.polymarket.dto.trade.PolymarketCancelOrderResponse;
import org.knowm.xchange.polymarket.dto.trade.PolymarketClobOrder;
import org.knowm.xchange.polymarket.dto.trade.PolymarketPlaceOrderRequest;
import org.knowm.xchange.polymarket.dto.trade.PolymarketPlaceOrderResponse;

public class PolymarketTradeServiceRaw extends PolymarketBaseService {

  protected PolymarketTradeServiceRaw(PolymarketExchange exchange) {
    super(exchange);
  }

  public PolymarketPlaceOrderResponse placePolymarketOrder(PolymarketPlaceOrderRequest request)
      throws PolymarketException, IOException {
    return polymarketAuthenticated.placeOrder(
        address(), apiKey(), passphrase(), timestamp(), signatureCreator(), request);
  }

  public PolymarketCancelOrderResponse cancelPolymarketOrder(String orderId)
      throws PolymarketException, IOException {
    return polymarketAuthenticated.cancelOrder(
        address(),
        apiKey(),
        passphrase(),
        timestamp(),
        signatureCreator(),
        new PolymarketCancelOrderRequest(orderId));
  }

  public PolymarketClobOrder getPolymarketOrder(String orderId)
      throws PolymarketException, IOException {
    return polymarketAuthenticated.getOrder(
        address(), apiKey(), passphrase(), timestamp(), signatureCreator(), orderId);
  }
}
