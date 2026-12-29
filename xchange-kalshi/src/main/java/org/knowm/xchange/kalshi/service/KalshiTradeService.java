package org.knowm.xchange.kalshi.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.OpenOrders;
import org.knowm.xchange.dto.trade.UserTrades;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.kalshi.KalshiAdapters;
import org.knowm.xchange.kalshi.KalshiExchange;
import org.knowm.xchange.service.trade.TradeService;
import org.knowm.xchange.service.trade.params.CancelOrderByIdParams;
import org.knowm.xchange.service.trade.params.CancelOrderByInstrument;
import org.knowm.xchange.service.trade.params.CancelOrderParams;
import org.knowm.xchange.service.trade.params.DefaultTradeHistoryParamInstrument;
import org.knowm.xchange.service.trade.params.TradeHistoryParamInstrument;
import org.knowm.xchange.service.trade.params.TradeHistoryParams;
import org.knowm.xchange.service.trade.params.orders.DefaultOpenOrdersParamInstrument;
import org.knowm.xchange.service.trade.params.orders.OpenOrdersParamInstrument;
import org.knowm.xchange.service.trade.params.orders.OpenOrdersParams;

public class KalshiTradeService extends KalshiTradeServiceRaw implements TradeService {

  public KalshiTradeService(KalshiExchange exchange) {
    super(exchange);
  }

  @Override
  public String placeLimitOrder(LimitOrder limitOrder) throws IOException {
    return placeKalshiOrder(KalshiAdapters.adaptCreateOrderRequest(limitOrder)).getOrderId();
  }

  @Override
  public boolean cancelOrder(String orderId) throws IOException {
    cancelKalshiOrder(orderId, null);
    return true;
  }

  @Override
  public boolean cancelOrder(CancelOrderParams orderParams) throws IOException {
    if (!(orderParams instanceof CancelOrderByIdParams)) {
      throw new IllegalArgumentException("Canceling a Kalshi order requires CancelOrderByIdParams");
    }
    String marketTicker = null;
    if (orderParams instanceof CancelOrderByInstrument) {
      marketTicker =
          KalshiAdapters.adaptMarketTicker(((CancelOrderByInstrument) orderParams).getInstrument());
    }
    cancelKalshiOrder(((CancelOrderByIdParams) orderParams).getOrderId(), marketTicker);
    return true;
  }

  @Override
  public Class[] getRequiredCancelOrderParamClasses() {
    return new Class[] {CancelOrderByIdParams.class};
  }

  @Override
  public Collection<Order> getOrder(String... orderIds) throws IOException {
    List<Order> orders = new ArrayList<>();
    for (String orderId : orderIds) {
      orders.add(KalshiAdapters.adaptOrder(getKalshiOrder(orderId)));
    }
    return orders;
  }

  @Override
  public OpenOrders getOpenOrders() throws IOException {
    return getOpenOrders(createOpenOrdersParams());
  }

  @Override
  public OpenOrders getOpenOrders(OpenOrdersParams params) throws IOException {
    String marketTicker = null;
    if (params instanceof OpenOrdersParamInstrument) {
      Instrument instrument = ((OpenOrdersParamInstrument) params).getInstrument();
      if (instrument != null) {
        marketTicker = KalshiAdapters.adaptMarketTicker(instrument);
      }
    }
    return KalshiAdapters.adaptOpenOrders(
        getKalshiOrders(marketTicker, "resting", null, null).getOrders());
  }

  @Override
  public OpenOrdersParams createOpenOrdersParams() {
    return new DefaultOpenOrdersParamInstrument();
  }

  @Override
  public UserTrades getTradeHistory(TradeHistoryParams params) throws IOException {
    String marketTicker = null;
    if (params instanceof TradeHistoryParamInstrument) {
      Instrument instrument = ((TradeHistoryParamInstrument) params).getInstrument();
      if (instrument != null) {
        marketTicker = KalshiAdapters.adaptMarketTicker(instrument);
      }
    }
    return KalshiAdapters.adaptFills(getKalshiFills(marketTicker, null, null, null).getFills());
  }

  @Override
  public TradeHistoryParams createTradeHistoryParams() {
    return new DefaultTradeHistoryParamInstrument();
  }
}
