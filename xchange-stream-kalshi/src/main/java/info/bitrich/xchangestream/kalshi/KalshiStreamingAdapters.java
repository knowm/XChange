package info.bitrich.xchangestream.kalshi;

import info.bitrich.xchangestream.kalshi.dto.KalshiTickerMessage;
import info.bitrich.xchangestream.kalshi.dto.KalshiTradeMessage;
import java.util.Date;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.dto.marketdata.Trade;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.kalshi.KalshiAdapters;

/** Converts Kalshi websocket payloads to XChange types. */
public final class KalshiStreamingAdapters {

  private KalshiStreamingAdapters() {}

  public static Ticker adaptTicker(KalshiTickerMessage message, Instrument instrument) {
    return new Ticker.Builder()
        .instrument(instrument)
        .last(message.getPrice())
        .bid(message.getYesBid())
        .ask(message.getYesAsk())
        .bidSize(message.getYesBidSize())
        .askSize(message.getYesAskSize())
        .volume(message.getVolume())
        .timestamp(adaptTimestamp(message.getTsMs()))
        .build();
  }

  public static Trade adaptTrade(KalshiTradeMessage message, Instrument instrument) {
    return Trade.builder()
        .id(message.getTradeId())
        .instrument(instrument)
        .type(KalshiAdapters.adaptOrderType(message.getTakerBookSide()))
        .originalAmount(message.getCount())
        .price(message.getYesPrice())
        .timestamp(adaptTimestamp(message.getTsMs()))
        .build();
  }

  static Date adaptTimestamp(Long tsMs) {
    return tsMs == null ? new Date() : new Date(tsMs);
  }
}
