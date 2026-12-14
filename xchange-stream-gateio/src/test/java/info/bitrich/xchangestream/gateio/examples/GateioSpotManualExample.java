package info.bitrich.xchangestream.gateio.examples;

import static org.knowm.xchange.dto.Order.OrderType.BID;

import info.bitrich.xchangestream.gateio.GateioStreamingExchange;
import info.bitrich.xchangestream.gateio.GateioStreamingMarketDataService;
import io.reactivex.rxjava3.disposables.Disposable;
import java.math.BigDecimal;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.trade.MarketOrder;
import org.knowm.xchange.instrument.Instrument;

@Slf4j
public class GateioSpotManualExample {
  private final Instrument instrument = new CurrencyPair("SOL/USDT");
  public GateioStreamingExchange exchange;
  private final boolean logOutput = false;

  @BeforeEach
  void before() {
    exchange = GateioExampleSetUp.initSpot();
  }

  @Test
  @Disabled
  void getBalance() throws Exception {
    Disposable disposable =
        exchange
            .getStreamingAccountService()
            .getBalanceChanges(Currency.USDT)
            .subscribe(
                balance -> {
                  if (logOutput) {
                    log.info("balance {}", balance);
                  }
                },
                throwable -> {
                  log.error("throwable encountered error while subscribing to pair {}", instrument);
                  log.error("", throwable);
                });
    Thread.sleep(20000000);
    disposable.dispose();
    Thread.sleep(1000);
  }

  @Test
  @Disabled
  void getOrderBook() throws Exception {
    Disposable disposable =
        exchange
            .getStreamingMarketDataService()
            // Gate.io spot.obu accepts only levels 50 and 400; use getOrderBookLegacy for
            // 5/10/20/50/100-level snapshots
            .getOrderBook(instrument, 400)
            .subscribe(
                orderBook -> {
                  if (logOutput) {
                    log.info(
                        "OB ask.size: {}, bid.size: {}",
                        orderBook.getAsks().size(),
                        orderBook.getBids().size());
                  }
                },
                throwable -> {
                  log.error("throwable encountered error while subscribing to pair {}", instrument);
                  log.error("", throwable);
                });
    Thread.sleep(2000);
    disposable.dispose();
    Thread.sleep(1000);
  }

  @Test
  @Disabled
  void geOrderBookTicker() throws Exception {
    Disposable disposable =
        ((GateioStreamingMarketDataService) exchange.getStreamingMarketDataService())
            .getOrderBookTicker(instrument)
            .subscribe(
                orderBookTicker -> {
                  if (logOutput) {
                    log.info(
                        "OB ticker bid: {}:{}, ask: {}:{}",
                        orderBookTicker.getBidPrice(),
                        orderBookTicker.getBidSize(),
                        orderBookTicker.getAskPrice(),
                        orderBookTicker.getAskSize());
                  }
                },
                throwable -> {
                  log.error(
                      "Future throwable encountered error while subscribing to pair {}",
                      instrument);
                  log.error("", throwable);
                });
    Thread.sleep(20000);
    disposable.dispose();
    Thread.sleep(1000);
  }

  @Test
  @Disabled
  void getOrderChanges() throws Exception {
    Disposable disposable =
        exchange
            .getStreamingTradeService()
            .getOrderChanges(instrument)
            .subscribe(
                order -> {
                  if (logOutput) {
                    log.info("order changes {}", order);
                  }
                },
                throwable -> {
                  log.error("throwable encountered error while subscribing to pair {}", instrument);
                  log.error("", throwable);
                });
    MarketOrder order =
        new MarketOrder.Builder(BID, instrument)
            .userReference("t-" + System.currentTimeMillis())
            .originalAmount(new BigDecimal("3"))
            .build();
    Thread.sleep(1000);
    String result = exchange.getTradeService().placeMarketOrder(order);
    Thread.sleep(3000);
    disposable.dispose();
    Thread.sleep(1000);
  }

  @Test
  @Disabled
  void getOrderBookSpotLegacy() throws Exception {
    Disposable disposable =
        ((GateioStreamingMarketDataService) exchange.getStreamingMarketDataService())
            .getOrderBookLegacy((CurrencyPair) instrument)
            .subscribe(
                orderBook -> {
                  if (logOutput) {
                    log.info(
                        "OB ask.size: {}, bid.size: {}",
                        orderBook.getAsks().size(),
                        orderBook.getBids().size());
                  }
                },
                throwable -> {
                  log.error("throwable encountered error while subscribing to pair {}", instrument);
                  log.error("", throwable);
                });
    Thread.sleep(2000);
    disposable.dispose();
    Thread.sleep(1000);
  }

  @Test
  @Disabled
  void getTrades() throws Exception {
    Disposable sub1 =
        exchange
            .getStreamingMarketDataService()
            .getTrades(instrument)
            .subscribe(
                trade -> {
                  if (logOutput) {
                    log.info("Trade Price: {}", trade.getPrice());
                    log.info("Trade Amount: {}", trade.getOriginalAmount());
                  }
                },
                throwable -> log.error("ERROR in getting trade: ", throwable));

    Thread.sleep(10000);
    sub1.dispose();
  }
}
