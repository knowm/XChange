package info.bitrich.xchangestream.polymarket;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.OrderBook;
import org.knowm.xchange.instrument.Instrument;

class PolymarketOrderBookStateTest {

  private static final String ASSET_ID = "123";
  private static final String OTHER_ASSET_ID = "456";
  private static final Instrument INSTRUMENT = new CurrencyPair("BTC-5M-UP", "USDC");

  private final ObjectMapper mapper = new ObjectMapper();
  private final PolymarketOrderBookState state = new PolymarketOrderBookState(ASSET_ID);

  private void apply(String json) {
    try {
      state.apply(mapper.readTree(json));
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  @Test
  void bookSnapshot_populatesBothSides() {
    apply(
        "{\"event_type\":\"book\",\"asset_id\":\"123\",\"timestamp\":\"1700000000000\","
            + "\"bids\":[{\"price\":\"0.40\",\"size\":\"10\"},{\"price\":\"0.41\",\"size\":\"5\"}],"
            + "\"asks\":[{\"price\":\"0.45\",\"size\":\"7\"}]}");

    OrderBook book = state.toOrderBook(INSTRUMENT);
    assertThat(book.getBids()).hasSize(2);
    assertThat(book.getAsks()).hasSize(1);
    // Bids best-first (highest price first).
    assertThat(book.getBids().get(0).getLimitPrice()).isEqualByComparingTo("0.41");
    assertThat(book.getBids().get(0).getOriginalAmount()).isEqualByComparingTo("5");
    assertThat(book.getAsks().get(0).getLimitPrice()).isEqualByComparingTo("0.45");
    assertThat(book.getTimeStamp()).isEqualTo(new Date(1700000000000L));
  }

  @Test
  void initialSnapshotArray_appliesOnlyTheMatchingAssetId() {
    apply(
        "[{\"event_type\":\"book\",\"asset_id\":\"456\","
            + "\"bids\":[{\"price\":\"0.99\",\"size\":\"1\"}],\"asks\":[]},"
            + "{\"event_type\":\"book\",\"asset_id\":\"123\","
            + "\"bids\":[{\"price\":\"0.40\",\"size\":\"10\"}],\"asks\":[]}]");

    OrderBook book = state.toOrderBook(INSTRUMENT);
    assertThat(book.getBids()).hasSize(1);
    assertThat(book.getBids().get(0).getLimitPrice()).isEqualByComparingTo("0.40");
  }

  @Test
  void snapshotWithBuysSellsKeys_isAccepted() {
    apply(
        "{\"event_type\":\"book\",\"asset_id\":\"123\","
            + "\"buys\":[{\"price\":\"0.30\",\"size\":\"2\"}],"
            + "\"sells\":[{\"price\":\"0.70\",\"size\":\"3\"}]}");

    OrderBook book = state.toOrderBook(INSTRUMENT);
    assertThat(book.getBids()).hasSize(1);
    assertThat(book.getAsks()).hasSize(1);
  }

  @Test
  void batchedPriceChanges_updateAndRemoveLevels() {
    apply(
        "{\"event_type\":\"book\",\"asset_id\":\"123\","
            + "\"bids\":[{\"price\":\"0.40\",\"size\":\"10\"}],"
            + "\"asks\":[{\"price\":\"0.45\",\"size\":\"7\"}]}");
    apply(
        "{\"event_type\":\"price_change\",\"timestamp\":\"1700000001000\",\"price_changes\":["
            + "{\"asset_id\":\"123\",\"price\":\"0.40\",\"size\":\"0\",\"side\":\"BUY\"},"
            + "{\"asset_id\":\"123\",\"price\":\"0.39\",\"size\":\"4\",\"side\":\"BUY\"},"
            + "{\"asset_id\":\"456\",\"price\":\"0.10\",\"size\":\"9\",\"side\":\"BUY\"}]}");

    OrderBook book = state.toOrderBook(INSTRUMENT);
    assertThat(book.getBids()).hasSize(1);
    assertThat(book.getBids().get(0).getLimitPrice()).isEqualByComparingTo("0.39");
    assertThat(book.getAsks()).hasSize(1);
    assertThat(book.getTimeStamp()).isEqualTo(new Date(1700000001000L));
  }

  @Test
  void perAssetChanges_shapeIsAccepted() {
    apply(
        "{\"event_type\":\"price_change\",\"asset_id\":\"123\",\"changes\":["
            + "{\"price\":\"0.55\",\"size\":\"6\",\"side\":\"SELL\"}]}");

    OrderBook book = state.toOrderBook(INSTRUMENT);
    assertThat(book.getAsks()).hasSize(1);
    assertThat(book.getAsks().get(0).getLimitPrice()).isEqualByComparingTo("0.55");
  }

  @Test
  void messagesForOtherAssets_areIgnored() {
    apply(
        "{\"event_type\":\"book\",\"asset_id\":\""
            + OTHER_ASSET_ID
            + "\",\"bids\":[{\"price\":\"0.40\",\"size\":\"10\"}],\"asks\":[]}");
    assertThat(state.isEmpty()).isTrue();
  }

  @Test
  void newSnapshot_replacesPreviousLevels() {
    apply(
        "{\"event_type\":\"book\",\"asset_id\":\"123\","
            + "\"bids\":[{\"price\":\"0.40\",\"size\":\"10\"}],\"asks\":[]}");
    apply(
        "{\"event_type\":\"book\",\"asset_id\":\"123\","
            + "\"bids\":[{\"price\":\"0.41\",\"size\":\"1\"}],\"asks\":[]}");

    OrderBook book = state.toOrderBook(INSTRUMENT);
    assertThat(book.getBids()).hasSize(1);
    assertThat(book.getBids().get(0).getLimitPrice()).isEqualByComparingTo("0.41");
  }
}
