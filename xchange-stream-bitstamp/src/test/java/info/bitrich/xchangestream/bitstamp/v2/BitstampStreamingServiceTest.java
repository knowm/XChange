package info.bitrich.xchangestream.bitstamp.v2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import info.bitrich.xchangestream.service.netty.NettyStreamingService;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.reactivex.rxjava3.observers.TestObserver;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trade;

class BitstampStreamingServiceTest {
  private final BitstampStreamingService service =
      new BitstampStreamingService("wss://ws.bitstamp.net");

  @Test
  void usesChannelNameAsSubscriptionId() {
    assertEquals(
        "order_book_btcusd",
        service.getSubscriptionUniqueId(
            "order_book_btcusd", BitstampStreamingService.EVENT_ORDERBOOK));
    assertEquals(
        "live_trades_btcusd",
        service.getSubscriptionUniqueId(
            "live_trades_btcusd", BitstampStreamingService.EVENT_TRADE));
  }

  @Test
  void routesMarketDataAndUnsubscribesByChannelName() throws Exception {
    EmbeddedChannel channel = new EmbeddedChannel();
    try {
      Field field = NettyStreamingService.class.getDeclaredField("webSocketChannel");
      field.setAccessible(true);
      field.set(service, channel);
      BitstampStreamingMarketDataService market = new BitstampStreamingMarketDataService(service);
      String bookMessage = fixture("/order-book-v2.json");
      TestObserver<OrderBook> books = market.getFullOrderBook(CurrencyPair.BTC_USD).test();
      service.messageHandler(bookMessage);
      books.assertNoErrors().assertValueCount(1);
      OrderBook book = books.values().get(0);
      assertEquals(2, book.getBids().size());
      assertEquals(3, book.getAsks().size());
      assertEquals("819.9", book.getBids().get(0).getLimitPrice().toPlainString());
      finish(channel, books, "diff_order_book_btcusd");

      TestObserver<Trade> trades = market.getTrades(CurrencyPair.BTC_USD).test();
      service.messageHandler(fixture("/trade-v2.json"));
      trades.assertNoErrors().assertValueCount(1);
      Trade trade = trades.values().get(0);
      assertEquals("177827396", trade.getId());
      assertEquals("914.38999999999999", trade.getPrice().toPlainString());
      assertEquals("34.390000000000001", trade.getOriginalAmount().toPlainString());
      finish(channel, trades, "live_trades_btcusd");

      TestObserver<Ticker> tickers = market.getTicker(CurrencyPair.BTC_USD).test();
      service.messageHandler(bookMessage.replace("diff_order_book_btcusd", "order_book_btcusd"));
      tickers.assertNoErrors().assertValueCount(1);
      assertEquals("819.9", tickers.values().get(0).getBid().toPlainString());
      assertEquals("821.7", tickers.values().get(0).getAsk().toPlainString());
      finish(channel, tickers, "order_book_btcusd");
    } finally {
      channel.finishAndReleaseAll();
    }
  }

  private String fixture(String name) throws Exception {
    try (java.io.InputStream input = getClass().getResourceAsStream(name)) {
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private void finish(EmbeddedChannel channel, TestObserver<?> observer, String name)
      throws Exception {
    assertFrame(channel, "bts:subscribe", name);
    observer.dispose();
    assertFrame(channel, "bts:unsubscribe", name);
  }

  private void assertFrame(EmbeddedChannel channel, String event, String name) throws Exception {
    TextWebSocketFrame frame = channel.readOutbound();
    assertNotNull(frame);
    try {
      JsonNode message = new ObjectMapper().readTree(frame.text());
      assertEquals(event, message.path("event").asText());
      assertEquals(name, message.path("data").path("channel").asText());
    } finally {
      frame.release();
    }
  }
}
