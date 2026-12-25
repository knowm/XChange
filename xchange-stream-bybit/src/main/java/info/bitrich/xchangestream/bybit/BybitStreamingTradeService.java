package info.bitrich.xchangestream.bybit;

import static info.bitrich.xchangestream.bybit.BybitUserTradeStreamingService.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.bybit.dto.trade.*;
import info.bitrich.xchangestream.core.StreamingTradeService;
import info.bitrich.xchangestream.service.netty.StreamingObjectMapperHelper;
import io.github.resilience4j.rxjava3.ratelimiter.operator.RateLimiterOperator;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Single;
import java.util.ArrayList;
import java.util.List;
import org.knowm.xchange.bybit.BybitAdapters;
import org.knowm.xchange.bybit.BybitExchange;
import org.knowm.xchange.bybit.dto.BybitCategory;
import org.knowm.xchange.bybit.dto.trade.BybitCancelOrderParams;
import org.knowm.xchange.bybit.service.BybitBaseService;
import org.knowm.xchange.client.ResilienceRegistries;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.account.OpenPosition;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.service.trade.params.CancelOrderParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BybitStreamingTradeService extends BybitBaseService implements StreamingTradeService {

  private final Logger LOG = LoggerFactory.getLogger(BybitStreamingTradeService.class);
  private final BybitUserDataStreamingService streamingService;
  private final BybitUserTradeStreamingService userTradeService;
  private final ObjectMapper mapper = StreamingObjectMapperHelper.getObjectMapper();

  public BybitStreamingTradeService(
      BybitUserDataStreamingService streamingService,
      BybitUserTradeStreamingService userTradeService,
      ResilienceRegistries resilienceRegistries,
      BybitExchange exchange) {
    super(exchange, resilienceRegistries);
    this.streamingService = streamingService;
    this.userTradeService = userTradeService;
  }

  @Override
  public Single<String> placeMarketOrder(MarketOrder order, Object... args) {
    BybitCategory category = BybitAdapters.getCategory(order.getInstrument());
    Observable<String> observable =
        userTradeService
            .subscribeChannel(ORDER_CREATE, order, String.valueOf(System.nanoTime()), category)
            .flatMap(
                node -> {
                  BybitStreamOrderResponse response =
                      mapper.treeToValue(node, BybitStreamOrderResponse.class);
                  return Observable.just(orderResult(response));
                });
    return observable
        .firstElement()
        .compose(RateLimiterOperator.of(getCreateOrderRateLimiter(category)))
        .toSingle();
  }

  @Override
  public Single<String> placeLimitOrder(LimitOrder order, Object... args) {
    BybitCategory category = BybitAdapters.getCategory(order.getInstrument());
    Observable<String> observable =
        userTradeService
            .subscribeChannel(ORDER_CREATE, order, String.valueOf(System.nanoTime()), category)
            .flatMap(
                node -> {
                  BybitStreamOrderResponse response =
                      mapper.treeToValue(node, BybitStreamOrderResponse.class);
                  return Observable.just(orderResult(response));
                });
    return observable
        .firstElement()
        .compose(RateLimiterOperator.of(getCreateOrderRateLimiter(category)))
        .toSingle();
  }

  @Override
  public Single<String> changeOrder(LimitOrder order, Object... args) {
    BybitCategory category = BybitAdapters.getCategory(order.getInstrument());
    Observable<String> observable =
        userTradeService
            .subscribeChannel(ORDER_CHANGE, order, String.valueOf(System.nanoTime()), category)
            .flatMap(
                node -> {
                  BybitStreamOrderResponse response =
                      mapper.treeToValue(node, BybitStreamOrderResponse.class);
                  return Observable.just(orderResult(response));
                });
    return observable
        .firstElement()
        .compose(RateLimiterOperator.of(getAmendOrderRateLimiter(category)))
        .toSingle();
  }

  public Single<List<String>> batchChangeOrder(List<LimitOrder> orders) {
    BybitCategory category = BybitAdapters.getCategory(orders.get(0).getInstrument());
    try {
      Observable<List<String>> observable =
          userTradeService
              .subscribeChannel(
                  BATCH_ORDER_CHANGE,
                  mapper.writeValueAsString(orders.toArray(new LimitOrder[0])),
                  String.valueOf(System.nanoTime()),
                  category)
              .flatMap(
                  node -> {
                    BybitStreamOrderResponse response =
                        mapper.treeToValue(node, BybitStreamOrderResponse.class);
                    return Observable.just(batchOrderResult(response));
                  });
      return observable
          .firstElement()
          .compose(RateLimiterOperator.of(getBatchAmendOrderRateLimiter(category)))
          .toSingle();
    } catch (JsonProcessingException e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  public Single<String> cancelOrder(CancelOrderParams params, Object... args) {
    BybitCancelOrderParams bybitParams = (BybitCancelOrderParams) params;
    BybitCategory category = BybitAdapters.getCategory(bybitParams.getInstrument());
    Observable<String> observable =
        userTradeService
            .subscribeChannel(
                ORDER_CANCEL, bybitParams, String.valueOf(System.nanoTime()), category)
            .flatMap(
                node -> {
                  BybitStreamOrderResponse response =
                      mapper.treeToValue(node, BybitStreamOrderResponse.class);
                  return Observable.just(orderResult(response));
                });
    return observable
        .firstElement()
        .compose(RateLimiterOperator.of(getCancelOrderRateLimiter(category)))
        .toSingle();
  }

  public Single<List<String>> batchCancelOrder(List<CancelOrderParams> params) {
    List<BybitCancelOrderParams> bybitParams = new ArrayList<>();
    params.forEach(d -> bybitParams.add((BybitCancelOrderParams) d));
    BybitCategory category = BybitAdapters.getCategory(bybitParams.get(0).getInstrument());
    try {
      Observable<List<String>> observable =
          userTradeService
              .subscribeChannel(
                  BybitUserTradeStreamingService.BATCH_ORDER_CANCEL,
                  mapper.writeValueAsString(bybitParams.toArray(new BybitCancelOrderParams[0])),
                  String.valueOf(System.nanoTime()),
                  category)
              .flatMap(
                  node -> {
                    BybitStreamOrderResponse response =
                        mapper.treeToValue(node, BybitStreamOrderResponse.class);
                    return Observable.just(batchOrderResult(response));
                  });
      return observable
          .firstElement()
          .compose(RateLimiterOperator.of(getBatchCancelOrderRateLimiter(category)))
          .toSingle();
    } catch (JsonProcessingException e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  /*
   * instrument param is optional, if not null only changes for that instrument are emitted
   * args[0] BybitCategory (optional), if absent or null then subscribe to all category
   */
  public Observable<Order> getOrderChanges(Instrument instrument, Object... args) {
    String channelUniqueId = "order";
    if (args.length > 0 && args[0] instanceof BybitCategory) {
      channelUniqueId += "." + ((BybitCategory) args[0]).getValue();
    }
    return streamingService
        .subscribeChannel(channelUniqueId)
        .flatMap(
            node -> {
              BybitOrderChangesResponse bybitOrderChangesResponse =
                  mapper.treeToValue(node, BybitOrderChangesResponse.class);
              return Observable.fromIterable(
                  BybitStreamAdapters.adaptOrdersChanges(bybitOrderChangesResponse.getData()));
            })
        .filter(order -> instrument == null || instrument.equals(order.getInstrument()));
  }

  @Override
  public Observable<Order> getOrderChanges(CurrencyPair pair, Object... args) {
    return getOrderChanges((Instrument) pair, args);
  }

  private static List<String> batchOrderResult(BybitStreamOrderResponse response) {
    if (response != null && Integer.valueOf(0).equals(response.getRetCode())) {
      if (response.getRetExtInfo() == null
          || response.getRetExtInfo().getList() == null
          || response.getRetExtInfo().getList().isEmpty()) {
        return List.of("-1");
      }
      List<String> list = new ArrayList<>();
      response
          .getRetExtInfo()
          .getList()
          .forEach(item -> list.add(errorResult(item.getCode(), item.getMsg())));
      return list;
    }
    return List.of(orderResult(response));
  }

  private static String orderResult(BybitStreamOrderResponse response) {
    if (response != null && Integer.valueOf(0).equals(response.getRetCode())) {
      return "0";
    }
    String code =
        response != null && response.getRetCode() != null
            ? String.valueOf(response.getRetCode())
            : null;
    return errorResult(code, response != null ? response.getRetMsg() : null);
  }

  private static String errorResult(String errorCode, String errorMessage) {
    if (errorCode != null && !errorCode.isBlank()) {
      return errorCode;
    }
    if (errorMessage != null && !errorMessage.isBlank()) {
      return errorMessage;
    }
    return "-1";
  }

  public Observable<OpenPosition> getPositionChanges(BybitCategory category) {
    String channelUniqueId = "position";
    if (category != null) {
      channelUniqueId += "." + category.getValue();
    }
    return streamingService
        .subscribeChannel(channelUniqueId)
        .flatMap(
            node -> {
              BybitPositionChangesResponse bybitPositionChangesResponse =
                  mapper.treeToValue(node, BybitPositionChangesResponse.class);
              return Observable.fromIterable(
                  BybitStreamAdapters.adaptPositionChanges(bybitPositionChangesResponse.getData())
                      .getOpenPositions());
            });
  }

  public Observable<BybitComplexPositionChanges> getBybitPositionChanges(BybitCategory category) {
    String channelUniqueId = "position";
    if (category != null) {
      channelUniqueId += "." + category.getValue();
    }
    return streamingService
        .subscribeChannel(channelUniqueId)
        .flatMap(
            node -> {
              BybitPositionChangesResponse bybitPositionChangesResponse =
                  mapper.treeToValue(node, BybitPositionChangesResponse.class);
              return Observable.fromIterable(
                  BybitStreamAdapters.adaptComplexPositionChanges(
                      bybitPositionChangesResponse.getData()));
            });
  }
}
