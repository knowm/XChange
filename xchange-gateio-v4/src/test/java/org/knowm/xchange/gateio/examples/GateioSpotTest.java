package org.knowm.xchange.gateio.examples;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeFactory;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.Order;
import org.knowm.xchange.dto.account.Fee;
import org.knowm.xchange.dto.marketdata.CandleStickData;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.trade.LimitOrder;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.gateio.GateioExchange;
import org.knowm.xchange.gateio.dto.trade.GateioOrderFlags;
import org.knowm.xchange.gateio.dto.trade.GateioTimeInForce;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.service.trade.params.CandleStickDataParams;
import org.knowm.xchange.service.trade.params.DefaultCandleStickParam;
import org.knowm.xchange.service.trade.params.orders.DefaultQueryOrderParam;
import org.knowm.xchange.utils.AuthUtils;

@Slf4j
public class GateioSpotTest {
  private final Instrument currencyPair = CurrencyPair.ETH_USDT;
  public Exchange exchange;
  private final boolean logOutput = false;

  @BeforeEach
  void before() throws InterruptedException {
    init();
  }

  @Test
  @Disabled
  void placeOrder() throws Exception {
    // amount: Trading quantity When type is limit, it refers to the base currency (the currency
    // being traded), such as BTC in BTC_USDT When type is market, it refers to different currencies
    // based on the side:
    //    side: buy refers to quote currency, BTC_USDT means USDT
    //    side: sell refers to base currency, BTC_USDT means BTC
    String marketOrderUserRef = "t-" + System.currentTimeMillis() + System.nanoTime() / 1000 % 1000;
    MarketOrder marketOrder =
        new MarketOrder.Builder(Order.OrderType.BID, currencyPair)
            .originalAmount(new BigDecimal("5"))
            .userReference(marketOrderUserRef)
            .build();
    Ticker ticker = exchange.getMarketDataService().getTicker(currencyPair);
    LimitOrder limitOrder =
        new LimitOrder.Builder(Order.OrderType.BID, currencyPair)
            .limitPrice(ticker.getLow())
            .originalAmount(new BigDecimal("0.002"))
            .userReference(String.valueOf(System.currentTimeMillis()))
            .build();
    limitOrder.addOrderFlag(new GateioOrderFlags(GateioTimeInForce.POC));
    String marketOrderId = exchange.getTradeService().placeMarketOrder(marketOrder);
    String limitOrderId = exchange.getTradeService().placeLimitOrder(limitOrder);
    CandleStickDataParams params =
        new DefaultCandleStickParam(
            new Date(System.currentTimeMillis() - 86400000 * 4), new Date(), 86400);
    CandleStickData candleStickData =
        exchange.getMarketDataService().getCandleStickData(currencyPair, params);
    Collection<Order> orders =
        exchange.getTradeService().getOrder(new DefaultQueryOrderParam(marketOrderUserRef));
    log.info("marketOrder {}", orders);
  }

  @Test
  @Disabled
  void getTicker() throws Exception {
    Ticker ticker = exchange.getMarketDataService().getTicker(currencyPair);
    assertThat(ticker).isNotNull();
  }

  @Test
  @Disabled
  void getTickers() throws Exception {
    List<Ticker> tickers = exchange.getMarketDataService().getTickers(null);
    assertThat(tickers).isNotNull();
    assertThat(tickers.get(0)).isNotNull();
  }

  @Test
  @Disabled
  void candleStick() throws Exception {
    CandleStickDataParams params =
        new DefaultCandleStickParam(
            new Date(System.currentTimeMillis() - 86400000 * 4), new Date(), 86400);
    CandleStickData candleStickData =
        exchange.getMarketDataService().getCandleStickData(currencyPair, params);
    assertThat(candleStickData).isNotNull();
    assertThat(candleStickData.getCandleSticks()).isNotEmpty();
    if (logOutput) candleStickData.getCandleSticks().forEach(System.out::println);
  }

  @Test
  @Disabled
  void getFees() throws Exception {
    Map<Instrument, Fee> fees =
        exchange.getAccountService().getDynamicTradingFeesByInstrument("SPOT");
    assertThat(fees).isNotEmpty();
    fees.forEach(
        (instrument, fee) -> {
          assertThat(instrument).isNotNull();
          assertThat(fee.getMakerFee()).isNotNull();
          assertThat(fee.getTakerFee()).isNotNull();
          if (logOutput)
            System.out.println(
                "Instrument: "
                    + instrument
                    + ", Maker Fee: "
                    + fee.getMakerFee()
                    + ", Taker Fee: "
                    + fee.getTakerFee());
        });
  }

  private void init() {
    ExchangeSpecification exchangeSpecification = new ExchangeSpecification(GateioExchange.class);
    AuthUtils.setApiAndSecretKey(exchangeSpecification, "gateio-main");
    exchange = ExchangeFactory.INSTANCE.createExchange(exchangeSpecification);
  }
}
