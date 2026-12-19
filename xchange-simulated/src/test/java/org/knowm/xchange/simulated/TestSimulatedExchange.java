package org.knowm.xchange.simulated;

import static java.math.BigDecimal.ZERO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.knowm.xchange.currency.Currency.BTC;
import static org.knowm.xchange.currency.Currency.USD;
import static org.knowm.xchange.currency.CurrencyPair.BTC_USD;
import static org.knowm.xchange.dto.Order.OrderStatus.NEW;
import static org.knowm.xchange.dto.Order.OrderStatus.PARTIALLY_FILLED;
import static org.knowm.xchange.dto.Order.OrderType.ASK;
import static org.knowm.xchange.dto.Order.OrderType.BID;
import static org.knowm.xchange.simulated.SimulatedExchange.ACCOUNT_FACTORY_PARAM;
import static org.knowm.xchange.simulated.SimulatedExchange.ENGINE_FACTORY_PARAM;

import java.io.IOException;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeFactory;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.account.Balance;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.dto.trade.OpenOrders;
import org.knowm.xchange.dto.trade.UserTrades;
import org.knowm.xchange.exceptions.ExchangeException;
import org.knowm.xchange.exceptions.FundsExceededException;
import org.knowm.xchange.service.trade.params.CancelOrderByCurrencyPair;
import org.knowm.xchange.service.trade.params.CancelOrderByIdParams;
import org.knowm.xchange.service.trade.params.CancelOrderByOrderTypeParams;
import org.knowm.xchange.service.trade.params.TradeHistoryParamCurrencyPair;
import org.knowm.xchange.service.trade.params.orders.OpenOrdersParamCurrencyPair;

class TestSimulatedExchange {

  private static final BigDecimal INITIAL_BALANCE = new BigDecimal(1000);

  private SimulatedExchange exchange;
  private MatchingEngineFactory matchingEngineFactory;
  private AccountFactory accountFactory;

  @BeforeEach
  void setup() throws IOException {

    // By default, the matching engines are scoped to each instance of the Exchange. This ensures
    // that all instances share the same engine within the scope of each test.
    accountFactory = new AccountFactory();
    matchingEngineFactory = new MatchingEngineFactory(accountFactory);

    // As a market maker, fill the order book with buy/sell orders
    mockMarket();

    // This is what we'll use for trade testing
    ExchangeSpecification exchangeSpecification =
        new ExchangeSpecification(SimulatedExchange.class);
    exchangeSpecification.setApiKey("Tester");
    exchangeSpecification.setExchangeSpecificParametersItem(
        ENGINE_FACTORY_PARAM, matchingEngineFactory);
    exchangeSpecification.setExchangeSpecificParametersItem(ACCOUNT_FACTORY_PARAM, accountFactory);
    exchange = (SimulatedExchange) ExchangeFactory.INSTANCE.createExchange(exchangeSpecification);

    // Provide an initial balance
    exchange.getAccountService().deposit(USD, INITIAL_BALANCE);
    exchange.getAccountService().deposit(BTC, INITIAL_BALANCE);
  }

  @Test
  void startPosition() throws Exception {
    // When
    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(BTC_USD);
    Ticker ticker = exchange.getMarketDataService().getTicker(BTC_USD);
    Balance baseBalance = exchange.getAccountService().getAccountInfo().getWallet().getBalance(BTC);
    Balance counterBalance =
        exchange.getAccountService().getAccountInfo().getWallet().getBalance(USD);

    // Then

    assertThat(orderBook.getAsks()).hasSize(4);
    assertThat(orderBook.getAsks().get(0).getLimitPrice()).isEqualTo(new BigDecimal(98));
    assertThat(orderBook.getBids()).hasSize(6);
    assertThat(orderBook.getBids().get(0).getLimitPrice()).isEqualTo(new BigDecimal(97));
    assertThat(ticker.getAsk()).isEqualTo(new BigDecimal(98));
    assertThat(ticker.getBid()).isEqualTo(new BigDecimal(97));
    assertThat(ticker.getLast()).isNull();
    assertThat(getOpenOrders().getAllOpenOrders()).isEmpty();
    assertThat(getTradeHistory(exchange).getTrades()).isEmpty();
    assertThat(baseBalance.getAvailable()).isEqualTo(INITIAL_BALANCE);
    assertThat(baseBalance.getTotal()).isEqualTo(INITIAL_BALANCE);
    assertThat(baseBalance.getFrozen()).isEqualTo(ZERO);
    assertThat(counterBalance.getAvailable()).isEqualTo(INITIAL_BALANCE);
    assertThat(counterBalance.getTotal()).isEqualTo(INITIAL_BALANCE);
    assertThat(counterBalance.getFrozen()).isEqualTo(ZERO);
  }

  @Test
  void unconfiguredPairUsesDefaultLimits() throws IOException {
    CurrencyPair pair = new CurrencyPair(USD, BTC);
    assertThat(exchange.getExchangeMetaData().getInstruments()).doesNotContainKey(pair);
    assertThat(exchange.getMarketDataService().getOrderBook(pair).getAsks()).isEmpty();

    LimitOrder ask = limitAsk(pair, "0.00001", "0.12345678");
    exchange.getTradeService().placeLimitOrder(ask);

    OrderBook book = exchange.getMarketDataService().getOrderBook(pair);
    assertThat(book.getAsks()).hasSize(1);
    assertThat(book.getAsks().get(0).getLimitPrice()).isEqualByComparingTo(ask.getLimitPrice());
    assertThat(book.getAsks().get(0).getOriginalAmount())
        .isEqualByComparingTo(ask.getOriginalAmount());
  }

  @Test
  void unconfiguredPairRejectsNineDecimalPlaces() {
    LimitOrder ask = limitAsk(new CurrencyPair(USD, BTC), "1", "0.123456789");
    assertThatExceptionOfType(ExchangeException.class)
        .isThrownBy(() -> exchange.getTradeService().placeLimitOrder(ask))
        .withMessage("Price scale is 9, maximum is 8");
  }

  @Test
  void configuredPairUsesMetadataLimits() {
    LimitOrder tooPrecise = limitAsk(BTC_USD, "0.0001", "98.123");
    assertThatExceptionOfType(ExchangeException.class)
        .isThrownBy(() -> exchange.getTradeService().placeLimitOrder(tooPrecise))
        .withMessage("Price scale is 3, maximum is 2");

    LimitOrder tooSmall = limitAsk(BTC_USD, "0.00001", "98.12");
    assertThatExceptionOfType(ExchangeException.class)
        .isThrownBy(() -> exchange.getTradeService().placeLimitOrder(tooSmall))
        .withMessage("Trade amount is 0.00001, minimum is 0.0001");
  }

  private static LimitOrder limitAsk(CurrencyPair pair, String amount, String price) {
    return new LimitOrder.Builder(ASK, pair)
        .originalAmount(new BigDecimal(amount))
        .limitPrice(new BigDecimal(price))
        .build();
  }

  @Test
  void insufficientLiquidityBid() throws Exception {
    assertThatExceptionOfType(ExchangeException.class)
        .isThrownBy(
            () ->
                exchange
                    .getTradeService()
                    .placeMarketOrder(
                        new MarketOrder.Builder(BID, BTC_USD)
                            .originalAmount(new BigDecimal("250"))
                            .build()));
  }

  @Test
  void insufficientLiquidityAsk() throws Exception {
    assertThatExceptionOfType(ExchangeException.class)
        .isThrownBy(
            () ->
                exchange
                    .getTradeService()
                    .placeMarketOrder(
                        new MarketOrder.Builder(ASK, BTC_USD)
                            .originalAmount(new BigDecimal("1002.1"))
                            .build()));
  }

  @Test
  void insufficientFundsBid() throws Exception {
    assertThatExceptionOfType(FundsExceededException.class)
        .isThrownBy(
            () ->
                exchange
                    .getTradeService()
                    .placeMarketOrder(
                        new MarketOrder.Builder(BID, BTC_USD)
                            .originalAmount(new BigDecimal("150"))
                            .build()));
  }

  @Test
  void insufficientFundsAsk() throws Exception {
    assertThatExceptionOfType(FundsExceededException.class)
        .isThrownBy(
            () ->
                exchange
                    .getTradeService()
                    .placeMarketOrder(
                        new MarketOrder.Builder(ASK, BTC_USD)
                            .originalAmount(new BigDecimal("1000.01"))
                            .build()));
  }

  @Test
  void tradeHistoryIsolation() throws Exception {

    // Given
    ExchangeSpecification exchangeSpecification =
        new ExchangeSpecification(SimulatedExchange.class);
    exchangeSpecification.setApiKey("SomeoneElse");
    exchangeSpecification.setExchangeSpecificParametersItem(
        ENGINE_FACTORY_PARAM, matchingEngineFactory);
    Exchange someoneElsesExchange = ExchangeFactory.INSTANCE.createExchange(exchangeSpecification);

    // When
    exchange
        .getTradeService()
        .placeMarketOrder(
            new MarketOrder.Builder(ASK, BTC_USD).originalAmount(new BigDecimal("0.7")).build());

    // Then
    assertThat(exchange.getMarketDataService().getTrades(BTC_USD).getTrades()).hasSize(3);
    assertThat(someoneElsesExchange.getMarketDataService().getTrades(BTC_USD).getTrades())
        .hasSize(3);
    assertThat(getTradeHistory(exchange).getTrades()).hasSize(3);
    assertThat(getTradeHistory(someoneElsesExchange).getTrades()).isEmpty();
  }

  @Test
  void tradingMarketAsk() throws Exception {

    // When
    exchange
        .getTradeService()
        .placeMarketOrder(
            new MarketOrder.Builder(ASK, BTC_USD).originalAmount(new BigDecimal("0.7")).build());
    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(BTC_USD);
    Ticker ticker = exchange.getMarketDataService().getTicker(BTC_USD);
    Balance baseBalance = exchange.getAccountService().getAccountInfo().getWallet().getBalance(BTC);
    Balance counterBalance =
        exchange.getAccountService().getAccountInfo().getWallet().getBalance(USD);

    // Then
    assertThat(orderBook.getAsks()).hasSize(4);
    assertThat(orderBook.getBids()).hasSize(5);
    assertThat(ticker.getAsk()).isEqualTo(new BigDecimal(98));
    assertThat(ticker.getBid()).isEqualTo(new BigDecimal(96));
    assertThat(ticker.getLast()).isEqualTo(new BigDecimal(96));
    assertThat(getTradeHistory(exchange).getTrades()).hasSize(3);

    BigDecimal expectedUsdProceeds =
        new BigDecimal(97)
            .multiply(new BigDecimal("0.40"))
            .add(new BigDecimal(96).multiply(new BigDecimal("0.30")));
    assertThat(baseBalance.getAvailable())
        .isEqualTo(INITIAL_BALANCE.subtract(new BigDecimal("0.70")));
    assertThat(baseBalance.getTotal()).isEqualTo(INITIAL_BALANCE.subtract(new BigDecimal("0.70")));
    assertThat(baseBalance.getFrozen()).isEqualTo(ZERO);
    assertThat(counterBalance.getAvailable()).isEqualTo(INITIAL_BALANCE.add(expectedUsdProceeds));
    assertThat(counterBalance.getTotal()).isEqualTo(INITIAL_BALANCE.add(expectedUsdProceeds));
    assertThat(counterBalance.getFrozen()).isEqualTo(ZERO);
  }

  @Test
  void tradingLimitAsk() throws Exception {

    // When
    String orderId =
        exchange
            .getTradeService()
            .placeLimitOrder(
                new LimitOrder.Builder(ASK, BTC_USD)
                    .limitPrice(new BigDecimal(97))
                    .originalAmount(new BigDecimal("0.7"))
                    .build());
    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(BTC_USD);
    Ticker ticker = exchange.getMarketDataService().getTicker(BTC_USD);
    Balance baseBalance = exchange.getAccountService().getAccountInfo().getWallet().getBalance(BTC);
    Balance counterBalance =
        exchange.getAccountService().getAccountInfo().getWallet().getBalance(USD);

    // THen
    assertThat(orderBook.getAsks()).hasSize(5);
    assertThat(orderBook.getBids()).hasSize(5);
    assertThat(ticker.getAsk()).isEqualTo(new BigDecimal(97));
    assertThat(ticker.getBid()).isEqualTo(new BigDecimal(96));
    assertThat(ticker.getLast()).isEqualTo(new BigDecimal(97));

    OpenOrders orders = getOpenOrders();
    assertThat(orders.getOpenOrders()).hasSize(1);
    assertThat(orders.getOpenOrders().get(0).getRemainingAmount()).isEqualTo(new BigDecimal("0.3"));
    assertThat(orders.getOpenOrders().get(0).getCumulativeAmount())
        .isEqualTo(new BigDecimal("0.4"));
    assertThat(orders.getOpenOrders().get(0).getAveragePrice()).isEqualTo(new BigDecimal(97));
    assertThat(orders.getOpenOrders().get(0).getId()).isEqualTo(orderId);
    assertThat(orders.getOpenOrders().get(0).getStatus()).isEqualTo(PARTIALLY_FILLED);

    assertThat(getTradeHistory(exchange).getTrades()).hasSize(1);

    BigDecimal expectedUsdProceeds = new BigDecimal(97).multiply(new BigDecimal("0.4"));
    assertThat(baseBalance.getTotal()).isEqualTo(INITIAL_BALANCE.subtract(new BigDecimal("0.4")));
    assertThat(baseBalance.getFrozen()).isEqualTo(new BigDecimal("0.3"));
    assertThat(baseBalance.getAvailable())
        .isEqualTo(INITIAL_BALANCE.subtract(new BigDecimal("0.7")));
    assertThat(counterBalance.getTotal()).isEqualTo(INITIAL_BALANCE.add(expectedUsdProceeds));
    assertThat(counterBalance.getFrozen()).isEqualTo(ZERO);
    assertThat(counterBalance.getAvailable()).isEqualTo(INITIAL_BALANCE.add(expectedUsdProceeds));
  }

  @Test
  void tradingMarketBid() throws Exception {

    // When
    exchange
        .getTradeService()
        .placeMarketOrder(
            new MarketOrder.Builder(BID, BTC_USD).originalAmount(new BigDecimal("0.56")).build());
    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(BTC_USD);
    Ticker ticker = exchange.getMarketDataService().getTicker(BTC_USD);
    Balance baseBalance = exchange.getAccountService().getAccountInfo().getWallet().getBalance(BTC);
    Balance counterBalance =
        exchange.getAccountService().getAccountInfo().getWallet().getBalance(USD);

    // THen
    assertThat(orderBook.getAsks()).hasSize(3);
    assertThat(orderBook.getBids()).hasSize(6);
    assertThat(ticker.getAsk()).isEqualTo(new BigDecimal(99));
    assertThat(ticker.getBid()).isEqualTo(new BigDecimal(97));
    assertThat(ticker.getLast()).isEqualTo(new BigDecimal(99));
    assertThat(getTradeHistory(exchange).getTrades()).hasSize(3);

    BigDecimal expectedUsdCost =
        new BigDecimal(98)
            .multiply(new BigDecimal("0.3"))
            .add(new BigDecimal(99).multiply(new BigDecimal("0.26")));
    assertThat(baseBalance.getAvailable()).isEqualTo(INITIAL_BALANCE.add(new BigDecimal("0.56")));
    assertThat(baseBalance.getTotal()).isEqualTo(INITIAL_BALANCE.add(new BigDecimal("0.56")));
    assertThat(baseBalance.getFrozen()).isEqualTo(ZERO);
    assertThat(counterBalance.getAvailable()).isEqualTo(INITIAL_BALANCE.subtract(expectedUsdCost));
    assertThat(counterBalance.getTotal()).isEqualTo(INITIAL_BALANCE.subtract(expectedUsdCost));
    assertThat(counterBalance.getFrozen()).isEqualTo(ZERO);
  }

  @Test
  void tradingLimitBid() throws Exception {

    // When
    String orderId1 =
        exchange
            .getTradeService()
            .placeLimitOrder(
                new LimitOrder.Builder(BID, BTC_USD)
                    .limitPrice(new BigDecimal(99))
                    .originalAmount(new BigDecimal("0.7"))
                    .build());
    String orderId2 =
        exchange
            .getTradeService()
            .placeLimitOrder(
                new LimitOrder.Builder(BID, BTC_USD)
                    .limitPrice(new BigDecimal(90))
                    .originalAmount(new BigDecimal("1"))
                    .build());
    OrderBook orderBook = exchange.getMarketDataService().getOrderBook(BTC_USD);
    Ticker ticker = exchange.getMarketDataService().getTicker(BTC_USD);
    Balance baseBalance = exchange.getAccountService().getAccountInfo().getWallet().getBalance(BTC);
    Balance counterBalance =
        exchange.getAccountService().getAccountInfo().getWallet().getBalance(USD);

    // THen
    assertThat(orderBook.getAsks()).hasSize(2);
    assertThat(orderBook.getBids()).hasSize(8);
    assertThat(ticker.getAsk()).isEqualTo(new BigDecimal(100));
    assertThat(ticker.getBid()).isEqualTo(new BigDecimal(99));
    assertThat(ticker.getLast()).isEqualTo(new BigDecimal(99));

    OpenOrders orders = getOpenOrders();
    assertThat(orders.getOpenOrders()).hasSize(2);
    Order order1 =
        orders.getAllOpenOrders().stream()
            .filter(o -> o.getId().equals(orderId1))
            .findFirst()
            .get();
    Order order2 =
        orders.getAllOpenOrders().stream()
            .filter(o -> o.getId().equals(orderId2))
            .findFirst()
            .get();
    assertThat(order1.getRemainingAmount()).isEqualTo(new BigDecimal("0.10"));
    assertThat(order1.getCumulativeAmount()).isEqualTo(new BigDecimal("0.60"));
    assertThat(order1.getAveragePrice()).isEqualTo(new BigDecimal("98.50"));
    assertThat(order1.getStatus()).isEqualTo(PARTIALLY_FILLED);
    assertThat(order2.getRemainingAmount()).isEqualTo(new BigDecimal(1));
    assertThat(order2.getCumulativeAmount()).isEqualTo(ZERO);
    assertThat(order2.getAveragePrice()).isNull();
    assertThat(order2.getStatus()).isEqualTo(NEW);

    assertThat(getTradeHistory(exchange).getTrades()).hasSize(3);

    BigDecimal expectedUsdCost =
        new BigDecimal(98)
            .multiply(new BigDecimal("0.30"))
            .add(new BigDecimal(99).multiply(new BigDecimal("0.30")));
    BigDecimal expectedUsdReserved =
        new BigDecimal(99)
            .multiply(new BigDecimal("0.10"))
            .add(new BigDecimal(90).multiply(new BigDecimal(1)));
    assertThat(baseBalance.getTotal()).isEqualTo(INITIAL_BALANCE.add(new BigDecimal("0.60")));
    assertThat(baseBalance.getFrozen()).isEqualTo(ZERO);
    assertThat(baseBalance.getAvailable()).isEqualTo(INITIAL_BALANCE.add(new BigDecimal("0.60")));
    assertThat(counterBalance.getTotal()).isEqualTo(INITIAL_BALANCE.subtract(expectedUsdCost));
    assertThat(counterBalance.getFrozen()).isEqualTo(expectedUsdReserved);
    assertThat(counterBalance.getAvailable())
        .isEqualTo(INITIAL_BALANCE.subtract(expectedUsdCost).subtract(expectedUsdReserved));
  }

  @Test
  void balanceIsReleasedOnCancel() throws Exception {
    // When
    String orderId =
        exchange
            .getTradeService()
            .placeLimitOrder(
                new LimitOrder.Builder(BID, BTC_USD)
                    .limitPrice(new BigDecimal(10))
                    .originalAmount(new BigDecimal("0.7"))
                    .build());
    exchange.getTradeService().cancelOrder(orderId);
    Balance baseBalance = exchange.getAccountService().getAccountInfo().getWallet().getBalance(BTC);

    // THen
    assertThat(baseBalance.getTotal()).isEqualTo(INITIAL_BALANCE);
    assertThat(baseBalance.getFrozen()).isEqualTo(ZERO);
    assertThat(baseBalance.getAvailable()).isEqualTo(INITIAL_BALANCE);
  }

  @Test
  public void testCancelByCurrencyPairIdAndOrderType() throws IOException {
    // When
    String orderId =
        exchange
            .getTradeService()
            .placeLimitOrder(
                new LimitOrder.Builder(BID, BTC_USD)
                    .limitPrice(new BigDecimal(10))
                    .originalAmount(new BigDecimal("0.7"))
                    .build());
    exchange
        .getTradeService()
        .cancelOrder(new CancelByCurrencyPairIdAndType(BTC_USD, orderId, BID));
    Balance counterBalance =
        exchange.getAccountService().getAccountInfo().getWallet().getBalance(USD);

    // Then
    assertThat(getOpenOrders().getOpenOrders()).isEmpty();
    assertThat(counterBalance.getFrozen()).isEqualByComparingTo(ZERO);
    assertThat(counterBalance.getAvailable()).isEqualByComparingTo(INITIAL_BALANCE);
  }

  private static final class CancelByCurrencyPairIdAndType
      implements CancelOrderByCurrencyPair, CancelOrderByIdParams, CancelOrderByOrderTypeParams {

    private final CurrencyPair currencyPair;
    private final String orderId;
    private final Order.OrderType orderType;

    private CancelByCurrencyPairIdAndType(
        CurrencyPair currencyPair, String orderId, Order.OrderType orderType) {
      this.currencyPair = currencyPair;
      this.orderId = orderId;
      this.orderType = orderType;
    }

    @Override
    public CurrencyPair getCurrencyPair() {
      return currencyPair;
    }

    @Override
    public String getOrderId() {
      return orderId;
    }

    @Override
    public Order.OrderType getOrderType() {
      return orderType;
    }
  }

  private OpenOrders getOpenOrders() throws IOException {
    OpenOrdersParamCurrencyPair params = exchange.getTradeService().createOpenOrdersParams();
    params.setCurrencyPair(BTC_USD);
    return exchange.getTradeService().getOpenOrders(params);
  }

  private UserTrades getTradeHistory(Exchange exchangeToUse) throws IOException {
    TradeHistoryParamCurrencyPair params =
        (TradeHistoryParamCurrencyPair) exchangeToUse.getTradeService().createTradeHistoryParams();
    params.setCurrencyPair(BTC_USD);
    return exchangeToUse.getTradeService().getTradeHistory(params);
  }

  private void mockMarket() throws IOException {
    ExchangeSpecification exchangeSpecification =
        new ExchangeSpecification(SimulatedExchange.class);
    exchangeSpecification.setApiKey("MarketMakers");
    exchangeSpecification.setExchangeSpecificParametersItem(
        ENGINE_FACTORY_PARAM, matchingEngineFactory);
    exchangeSpecification.setExchangeSpecificParametersItem(ACCOUNT_FACTORY_PARAM, accountFactory);
    SimulatedExchange marketMakerExchange =
        (SimulatedExchange) ExchangeFactory.INSTANCE.createExchange(exchangeSpecification);
    marketMakerExchange.getAccountService().deposit(USD, new BigDecimal(10000));
    marketMakerExchange.getAccountService().deposit(BTC, new BigDecimal(10000));
    MockMarket.mockMarket(marketMakerExchange);
  }
}
