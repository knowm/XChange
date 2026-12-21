package org.knowm.xchange.gateio.service;

import jakarta.ws.rs.NotSupportedException;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Validate;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.Order.OrderStatus;
import org.knowm.xchange.dto.account.OpenPositions;
import org.knowm.xchange.dto.marketdata.Trades.TradeSortType;
import org.knowm.xchange.dto.trade.*;
import org.knowm.xchange.gateio.GateioAdapters;
import org.knowm.xchange.gateio.GateioErrorAdapter;
import org.knowm.xchange.gateio.GateioExchange;
import org.knowm.xchange.gateio.dto.GateioException;
import org.knowm.xchange.gateio.dto.trade.GateioCancelOrderParams;
import org.knowm.xchange.gateio.dto.trade.GateioFuturesOrderResponse;
import org.knowm.xchange.gateio.dto.trade.GateioSpotOrderResponse;
import org.knowm.xchange.gateio.service.params.GateioTradeHistoryParams;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.service.trade.TradeService;
import org.knowm.xchange.service.trade.params.CancelOrderParams;
import org.knowm.xchange.service.trade.params.DefaultCancelOrderByInstrumentAndIdParams;
import org.knowm.xchange.service.trade.params.InstrumentParam;
import org.knowm.xchange.service.trade.params.TradeHistoryParams;
import org.knowm.xchange.service.trade.params.orders.OpenOrdersParams;
import org.knowm.xchange.service.trade.params.orders.OrderQueryParamInstrument;
import org.knowm.xchange.service.trade.params.orders.OrderQueryParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GateioTradeService extends GateioTradeServiceRaw implements TradeService {

  private static final Logger LOG = LoggerFactory.getLogger(GateioTradeService.class);

  public GateioTradeService(GateioExchange exchange, ResilienceRegistries resilienceRegistries) {
    super(exchange, resilienceRegistries);
  }

  @Override
  public OpenOrders getOpenOrders(OpenOrdersParams params) throws IOException {
    Validate.isInstanceOf(InstrumentParam.class, params);
    Instrument instrument = ((InstrumentParam) params).getInstrument();
    List<LimitOrder> limitOrders =
        listOrders(instrument, OrderStatus.OPEN).stream()
            .map(GateioAdapters::toOrder)
            .map(LimitOrder.class::cast)
            .collect(Collectors.toList());
    return new OpenOrders(limitOrders);
  }

  /**
   * @param marketOrder amount When type is market, the meaning depends on the side: - side: buy
   *     refers to the quote currency, e.g. USDT in BTC_USDT - side: sell refers to the base
   *     currency, e.g. BTC in BTC_USDT
   * @return
   * @throws IOException
   */
  @Override
  public String placeMarketOrder(MarketOrder marketOrder) throws IOException {
    try {
      if (marketOrder.getInstrument() instanceof FuturesContract) {
        GateioFuturesOrderResponse order =
            createFuturesOrder(
                GateioAdapters.toGateioFuturesOrder(
                    marketOrder,
                    exchange
                        .getExchangeMetaData()
                        .getInstruments()
                        .get(marketOrder.getInstrument())
                        .getContractValue()));
        return String.valueOf(order.getId());
      } else {
        GateioSpotOrderResponse order =
            createOrder(GateioAdapters.toGateioSpotOrderRequest(marketOrder));
        return order.getId();
      }
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  @Override
  public String placeLimitOrder(LimitOrder limitOrder) throws IOException {
    try {
      if (limitOrder.getInstrument() instanceof FuturesContract) {
        GateioFuturesOrderResponse order =
            createFuturesOrder(
                GateioAdapters.toGateioFuturesOrder(
                    limitOrder,
                    exchange
                        .getExchangeMetaData()
                        .getInstruments()
                        .get(limitOrder.getInstrument())
                        .getContractValue()));
        return String.valueOf(order.getId());
      } else {
        GateioSpotOrderResponse order =
            createOrder(GateioAdapters.toGateioSpotOrderRequest(limitOrder));
        return order.getId();
      }
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  @Override
  public Collection<Order> getOrder(OrderQueryParams... orderQueryParams) throws IOException {
    // todo: implement getting of several orders
    Validate.validState(orderQueryParams.length == 1);
    String orderId = "";
    Instrument instrument = null;
    if (orderQueryParams[0] instanceof OrderQueryParamInstrument) {
      instrument = ((OrderQueryParamInstrument) orderQueryParams[0]).getInstrument();
      orderId = orderQueryParams[0].getOrderId();
    } else if (orderQueryParams[0] != null) {
      orderId = orderQueryParams[0].getOrderId();
    }
    try {
      if (instrument instanceof FuturesContract) {
        GateioFuturesOrderResponse gateioOrder = getFuturesOrder(orderId, instrument);
        return Collections.singletonList(
            GateioAdapters.toOrder(
                gateioOrder,
                exchange
                    .getExchangeMetaData()
                    .getInstruments()
                    .get(instrument)
                    .getContractValue()));
      } else {
        GateioSpotOrderResponse gateioOrder = getOrder(orderId, instrument);
        return Collections.singletonList(GateioAdapters.toOrder(gateioOrder));
      }
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  /** it's possbile to use UserReferenceId(text in Gateio) as orderId */
  public Order cancelOrder(String orderId, Instrument instrument) throws IOException {
    try {
      if (instrument instanceof FuturesContract) {
        GateioFuturesOrderResponse gateioOrder = cancelFuturesOrderRaw(orderId, instrument);
        return GateioAdapters.toOrder(
            gateioOrder,
            exchange.getExchangeMetaData().getInstruments().get(instrument).getContractValue());
      } else {
        GateioSpotOrderResponse gateioOrder = cancelOrderRaw(orderId, instrument);
        return GateioAdapters.toOrder(gateioOrder);
      }
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  @Override
  public boolean cancelOrder(CancelOrderParams orderParams) throws IOException {
    try {
      String id = "";
      Instrument instrument = null;
      if (orderParams instanceof DefaultCancelOrderByInstrumentAndIdParams) {
        DefaultCancelOrderByInstrumentAndIdParams params =
            (DefaultCancelOrderByInstrumentAndIdParams) orderParams;
        id = params.getOrderId();
        instrument = params.getInstrument();
      } else {
        if (orderParams instanceof GateioCancelOrderParams) {
          GateioCancelOrderParams params = (GateioCancelOrderParams) orderParams;
          instrument = params.getInstrument();
          if (params.getUserReference() != null) {
            id = params.getUserReference();
          } else if (params.getOrderId() != null) {
            id = params.getOrderId();
          }
        }
      }
      if (!id.isEmpty() && instrument != null) {
        Order order = cancelOrder(id, instrument);
        return order.getStatus() == OrderStatus.CANCELED;
      } else throw new NotSupportedException("id or instrument is empty");
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  /**
   * Amends a futures order over {@code PUT /api/v4/futures/{settle}/orders/{order_id}}.
   *
   * <p>Spot orders are rejected on purpose: Gate.io amends them with {@code PATCH
   * /api/v4/spot/orders/{order_id}}, and the rescu transport used here cannot send PATCH, because
   * its default {@code java.net.HttpURLConnection} refuses that method. The request would never
   * reach the exchange. Amend spot orders over the {@code spot.order_amend} WebSocket channel
   * instead.
   *
   * @param limitOrder the order to amend, addressed by user reference or by exchange id
   * @return the exchange id of the amended order
   * @throws UnsupportedOperationException if the instrument is not a futures contract
   */
  @Override
  public String changeOrder(LimitOrder limitOrder) throws IOException {
    try {
      if (!(limitOrder.getInstrument() instanceof FuturesContract)) {
        throw new UnsupportedOperationException(
            "Spot order amend over REST is not supported; use the WebSocket changeOrder");
      }
      Map<String, Object> request = new HashMap<>();
      request.put("amount", limitOrder.getOriginalAmount());
      request.put("price", limitOrder.getLimitPrice());
      String id;
      String reference = limitOrder.getUserReference();
      if (reference != null && reference.startsWith("t-")) {
        id = reference;
      } else if (limitOrder.getId() != null && !limitOrder.getId().isEmpty()) {
        id = limitOrder.getId();
      } else {
        throw new IllegalArgumentException(
            "Order id or user reference is required to amend an order");
      }
      GateioFuturesOrderResponse response =
          amendFuturesOrder(id, limitOrder.getInstrument(), request);
      return String.valueOf(response.getId());
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  /**
   * Returns the open USDT-settled futures positions. Gate.io addresses positions by settlement
   * currency, which the {@link TradeService#getOpenPositions()} signature cannot express, so the
   * default here is {@code usdt}; use {@link #listFuturesPositions(Instrument)} for positions
   * settled in another currency. In dual (hedge) mode both sides of a contract are returned as
   * separate entries.
   */
  @Override
  public OpenPositions getOpenPositions() throws IOException {
    try {
      return new OpenPositions(
          listFuturesPositions("usdt").stream()
              .filter(position -> position.getSize() != null && position.getSize().signum() != 0)
              .map(
                  position ->
                      GateioAdapters.toOpenPosition(
                          position, contractValue(position.getContract())))
              .collect(Collectors.toList()));
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  /**
   * Returns the contract value for converting a position size from contracts to the base currency,
   * or {@code null} when the metadata carries none — the adapter then leaves the size in contracts,
   * which is logged here because the result is easy to misread as a converted amount.
   */
  private BigDecimal contractValue(Instrument instrument) {
    BigDecimal contractValue = null;
    if (instrument != null
        && exchange.getExchangeMetaData().getInstruments() != null
        && exchange.getExchangeMetaData().getInstruments().get(instrument) != null) {
      contractValue =
          exchange.getExchangeMetaData().getInstruments().get(instrument).getContractValue();
    }
    if (contractValue == null) {
      LOG.warn(
          "No contract value metadata for {}, position size will stay in contracts", instrument);
    }
    return contractValue;
  }

  @Override
  public UserTrades getTradeHistory(TradeHistoryParams params) throws IOException {
    try {
      List<UserTrade> userTradeList =
          getGateioUserTrades(params).stream()
              .map(GateioAdapters::toUserTrade)
              .collect(Collectors.toList());
      return new UserTrades(userTradeList, TradeSortType.SortByID);
    } catch (GateioException e) {
      throw GateioErrorAdapter.adapt(e);
    }
  }

  @Override
  public Class[] getRequiredCancelOrderParamClasses() {
    return new Class[] {DefaultCancelOrderByInstrumentAndIdParams.class};
  }

  @Override
  public TradeHistoryParams createTradeHistoryParams() {
    return GateioTradeHistoryParams.builder().build();
  }
}
