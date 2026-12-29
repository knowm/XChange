package org.knowm.xchange.kalshi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order.OrderStatus;
import org.knowm.xchange.dto.Order.OrderType;
import org.knowm.xchange.dto.account.AccountInfo;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trades;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.UserTrades;
import org.knowm.xchange.kalshi.dto.account.KalshiBalanceResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiMarket;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiOrderbookResponse;
import org.knowm.xchange.kalshi.dto.marketdata.KalshiTradesResponse;
import org.knowm.xchange.kalshi.dto.trade.KalshiCreateOrderRequest;
import org.knowm.xchange.kalshi.dto.trade.KalshiFill;
import org.knowm.xchange.kalshi.dto.trade.KalshiOrder;

public class KalshiAdaptersTest {

  // An obviously fictitious market ticker used throughout these tests.
  private static final CurrencyPair INSTRUMENT =
      KalshiAdapters.adaptInstrument("KXEXAMPLE-99DEC31-T50");

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void adaptsOrderBookToYesSpace() throws Exception {
    // Dollar-price levels sorted ascending (best bid last), as returned by the Kalshi API.
    String json =
        "{\"orderbook_fp\": {"
            + "\"yes_dollars\": [[\"0.1000\", \"100.00\"], [\"0.1500\", \"50.00\"]],"
            + "\"no_dollars\": [[\"0.3000\", \"30.00\"], [\"0.4000\", \"20.00\"]]}}";
    KalshiOrderbookResponse response = objectMapper.readValue(json, KalshiOrderbookResponse.class);

    OrderBook orderBook = KalshiAdapters.adaptOrderBook(response.getOrderbook(), INSTRUMENT);

    assertThat(orderBook.getBids())
        .extracting(LimitOrder::getLimitPrice)
        .containsExactly(new BigDecimal("0.1500"), new BigDecimal("0.1000"));
    assertThat(orderBook.getBids().get(0).getOriginalAmount())
        .isEqualByComparingTo(new BigDecimal("50"));
    // NO bids become YES asks at 1 - noPrice, best ask first.
    assertThat(orderBook.getAsks())
        .extracting(LimitOrder::getLimitPrice)
        .containsExactly(new BigDecimal("0.6000"), new BigDecimal("0.7000"));
    assertThat(orderBook.getAsks().get(0).getOriginalAmount())
        .isEqualByComparingTo(new BigDecimal("20"));
  }

  @Test
  void adaptsTicker() throws Exception {
    String json =
        "{\"ticker\": \"KXEXAMPLE-99DEC31-T50\", \"yes_bid_dollars\": \"0.4500\","
            + " \"yes_ask_dollars\": \"0.4700\", \"last_price_dollars\": \"0.4600\","
            + " \"volume_fp\": \"1234.00\"}";
    KalshiMarket market = objectMapper.readValue(json, KalshiMarket.class);

    Ticker ticker = KalshiAdapters.adaptTicker(market, INSTRUMENT);

    assertThat(ticker.getBid()).isEqualByComparingTo(new BigDecimal("0.45"));
    assertThat(ticker.getAsk()).isEqualByComparingTo(new BigDecimal("0.47"));
    assertThat(ticker.getLast()).isEqualByComparingTo(new BigDecimal("0.46"));
    assertThat(ticker.getVolume()).isEqualByComparingTo(new BigDecimal("1234"));
  }

  @Test
  void adaptsTrades() throws Exception {
    String json =
        "{\"trades\": [{\"trade_id\": \"t-1\", \"ticker\": \"KXEXAMPLE-99DEC31-T50\","
            + " \"count_fp\": \"5.00\", \"yes_price_dollars\": \"0.4400\","
            + " \"no_price_dollars\": \"0.5600\", \"taker_outcome_side\": \"yes\","
            + " \"taker_book_side\": \"bid\", \"created_time\": \"2024-01-02T03:04:05Z\"}]}";
    KalshiTradesResponse response = objectMapper.readValue(json, KalshiTradesResponse.class);

    Trades trades = KalshiAdapters.adaptTrades(response.getTrades(), INSTRUMENT);

    assertThat(trades.getTrades()).hasSize(1);
    assertThat(trades.getTrades().get(0).getType()).isEqualTo(OrderType.BID);
    assertThat(trades.getTrades().get(0).getPrice()).isEqualByComparingTo(new BigDecimal("0.44"));
    assertThat(trades.getTrades().get(0).getOriginalAmount())
        .isEqualByComparingTo(new BigDecimal("5"));
    assertThat(trades.getTrades().get(0).getTimestamp()).isNotNull();
  }

  @Test
  void adaptsAccountInfoPreferringDollarBalance() {
    AccountInfo accountInfo =
        KalshiAdapters.adaptAccountInfo(
            KalshiBalanceResponse.builder()
                .balanceCents(123456L)
                .balanceDollars(new BigDecimal("1234.56"))
                .build());

    assertThat(accountInfo.getWallet().getBalance(Currency.USD).getAvailable())
        .isEqualByComparingTo(new BigDecimal("1234.56"));
  }

  @Test
  void adaptsAccountInfoFromCentsWhenDollarsAbsent() {
    AccountInfo accountInfo =
        KalshiAdapters.adaptAccountInfo(KalshiBalanceResponse.builder().balanceCents(250L).build());

    assertThat(accountInfo.getWallet().getBalance(Currency.USD).getAvailable())
        .isEqualByComparingTo(new BigDecimal("2.50"));
  }

  @Test
  void adaptsOrder() {
    KalshiOrder order =
        KalshiOrder.builder()
            .orderId("o-1")
            .clientOrderId("c-1")
            .ticker("KXEXAMPLE-99DEC31-T50")
            .status("resting")
            .bookSide("bid")
            .outcomeSide("yes")
            .yesPrice(new BigDecimal("0.56"))
            .noPrice(new BigDecimal("0.44"))
            .initialCount(new BigDecimal("10.00"))
            .fillCount(new BigDecimal("4.00"))
            .remainingCount(new BigDecimal("6.00"))
            .createdTime("2024-01-02T03:04:05.123456Z")
            .build();

    LimitOrder limitOrder = KalshiAdapters.adaptOrder(order);

    assertThat(limitOrder.getId()).isEqualTo("o-1");
    assertThat(limitOrder.getUserReference()).isEqualTo("c-1");
    assertThat(limitOrder.getType()).isEqualTo(OrderType.BID);
    assertThat(limitOrder.getInstrument()).isEqualTo(INSTRUMENT);
    assertThat(limitOrder.getLimitPrice()).isEqualByComparingTo(new BigDecimal("0.56"));
    assertThat(limitOrder.getOriginalAmount()).isEqualByComparingTo(new BigDecimal("10"));
    assertThat(limitOrder.getCumulativeAmount()).isEqualByComparingTo(new BigDecimal("4"));
    assertThat(limitOrder.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
  }

  @Test
  void adaptsOrderStatuses() {
    assertThat(KalshiAdapters.adaptOrderStatus("resting", BigDecimal.ZERO))
        .isEqualTo(OrderStatus.OPEN);
    assertThat(KalshiAdapters.adaptOrderStatus("resting", BigDecimal.ONE))
        .isEqualTo(OrderStatus.PARTIALLY_FILLED);
    assertThat(KalshiAdapters.adaptOrderStatus("executed", BigDecimal.TEN))
        .isEqualTo(OrderStatus.FILLED);
    assertThat(KalshiAdapters.adaptOrderStatus("canceled", null)).isEqualTo(OrderStatus.CANCELED);
    assertThat(KalshiAdapters.adaptOrderStatus("anything-else", null))
        .isEqualTo(OrderStatus.UNKNOWN);
    assertThat(KalshiAdapters.adaptOrderStatus(null, null)).isEqualTo(OrderStatus.UNKNOWN);
  }

  @Test
  void adaptsFills() {
    UserTrades userTrades =
        KalshiAdapters.adaptFills(
            Collections.singletonList(
                KalshiFill.builder()
                    .fillId("f-1")
                    .orderId("o-1")
                    .ticker("KXEXAMPLE-99DEC31-T50")
                    .bookSide("ask")
                    .outcomeSide("yes")
                    .count(new BigDecimal("3.00"))
                    .yesPrice(new BigDecimal("0.61"))
                    .feeCost(new BigDecimal("0.02"))
                    .createdTime("2024-01-02T03:04:05Z")
                    .build()));

    assertThat(userTrades.getUserTrades()).hasSize(1);
    assertThat(userTrades.getUserTrades().get(0).getType()).isEqualTo(OrderType.ASK);
    assertThat(userTrades.getUserTrades().get(0).getOrderId()).isEqualTo("o-1");
    assertThat(userTrades.getUserTrades().get(0).getPrice())
        .isEqualByComparingTo(new BigDecimal("0.61"));
    assertThat(userTrades.getUserTrades().get(0).getFeeAmount())
        .isEqualByComparingTo(new BigDecimal("0.02"));
    assertThat(userTrades.getUserTrades().get(0).getFeeCurrency()).isEqualTo(Currency.USD);
  }

  @Test
  void buildsCreateOrderRequestForBid() {
    LimitOrder order =
        new LimitOrder.Builder(OrderType.BID, INSTRUMENT)
            .originalAmount(BigDecimal.TEN)
            .limitPrice(new BigDecimal("0.56"))
            .userReference("my-client-id")
            .build();

    KalshiCreateOrderRequest request = KalshiAdapters.adaptCreateOrderRequest(order);

    assertThat(request.getTicker()).isEqualTo("KXEXAMPLE-99DEC31-T50");
    assertThat(request.getSide()).isEqualTo("bid");
    assertThat(request.getCount()).isEqualTo("10.00");
    assertThat(request.getPrice()).isEqualTo("0.5600");
    assertThat(request.getTimeInForce()).isEqualTo("good_till_canceled");
    assertThat(request.getSelfTradePreventionType()).isEqualTo("taker_at_cross");
    assertThat(request.getClientOrderId()).isEqualTo("my-client-id");
    assertThat(request.getPostOnly()).isNull();
  }

  @Test
  void buildsCreateOrderRequestForAskWithFlags() {
    LimitOrder order =
        new LimitOrder.Builder(OrderType.ASK, INSTRUMENT)
            .originalAmount(new BigDecimal("2.5"))
            .limitPrice(new BigDecimal("0.0575"))
            .flag(KalshiOrderFlags.IMMEDIATE_OR_CANCEL)
            .build();

    KalshiCreateOrderRequest request = KalshiAdapters.adaptCreateOrderRequest(order);

    assertThat(request.getSide()).isEqualTo("ask");
    assertThat(request.getCount()).isEqualTo("2.50");
    assertThat(request.getPrice()).isEqualTo("0.0575");
    assertThat(request.getTimeInForce()).isEqualTo("immediate_or_cancel");
  }

  @Test
  void buildsPostOnlyCreateOrderRequest() {
    LimitOrder order =
        new LimitOrder.Builder(OrderType.BID, INSTRUMENT)
            .originalAmount(BigDecimal.ONE)
            .limitPrice(new BigDecimal("0.5"))
            .flag(KalshiOrderFlags.POST_ONLY)
            .build();

    assertThat(KalshiAdapters.adaptCreateOrderRequest(order).getPostOnly()).isTrue();
  }

  @Test
  void rejectsOutOfRangePrices() {
    assertThatThrownBy(() -> KalshiAdapters.formatPrice(BigDecimal.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> KalshiAdapters.formatPrice(BigDecimal.ONE))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> KalshiAdapters.formatPrice(new BigDecimal("1.5")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> KalshiAdapters.formatPrice(new BigDecimal("0.00001")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> KalshiAdapters.formatPrice(null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsInvalidCounts() {
    assertThatThrownBy(() -> KalshiAdapters.formatCount(BigDecimal.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> KalshiAdapters.formatCount(new BigDecimal("0.001")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> KalshiAdapters.formatCount(null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
