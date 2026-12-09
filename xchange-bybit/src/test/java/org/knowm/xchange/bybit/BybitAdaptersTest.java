package org.knowm.xchange.bybit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.knowm.xchange.bybit.BybitAdapters.convertBybitSymbolToInstrument;
import static org.knowm.xchange.bybit.BybitAdapters.guessSymbol;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.bybit.dto.BybitCategory;
import org.knowm.xchange.bybit.dto.marketdata.instruments.BybitInstrumentInfo;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.derivative.OptionsContract;
import org.knowm.xchange.dto.meta.InstrumentStatus;

class BybitAdaptersTest {

  @Test
  void testGuessSymbol() {
    assertThat(guessSymbol("BTCUSDT")).isEqualTo(new CurrencyPair("BTC", "USDT"));
    assertThat(guessSymbol("BTCUSDC")).isEqualTo(new CurrencyPair("BTC", "USDC"));
    assertThat(guessSymbol("LTCBTC")).isEqualTo(new CurrencyPair("LTC", "BTC"));
    assertThat(guessSymbol("BTCDAI")).isEqualTo(new CurrencyPair("BTC", "DAI"));
    assertThat(guessSymbol("ABCDEFG")).isEqualTo(new CurrencyPair("ABCD", "EFG"));

    assertThat(convertBybitSymbolToInstrument("BTCUSDT", BybitCategory.LINEAR))
        .isEqualTo(new FuturesContract("BTC/USDT/PERP"));
    assertThat(convertBybitSymbolToInstrument("ETHPERP", BybitCategory.LINEAR))
        .isEqualTo(new FuturesContract("ETH/USDC/PERP"));
  }

  @Test
  void convertToByBitSymbol() {
    assertThat(BybitAdapters.convertToBybitSymbol(new CurrencyPair("BTC/USDC")))
        .isEqualTo("BTCUSDC");

    assertThat(BybitAdapters.convertToBybitSymbol(new FuturesContract("ETH/USDT/PERP")))
        .isEqualTo("ETHUSDT");
    assertThat(BybitAdapters.convertToBybitSymbol(new FuturesContract("ETH/USDC/PERP")))
        .isEqualTo("ETHPERP");
    assertThat(BybitAdapters.convertToBybitSymbol(new FuturesContract("ETH/USDC/02FEB24")))
        .isEqualTo("ETH-02FEB24");
    assertThat(BybitAdapters.convertToBybitSymbol(new FuturesContract("ETH/USDT/02FEB24")))
        .isEqualTo("ETHUSDT-02FEB24");
    assertThat(BybitAdapters.convertToBybitSymbol(new FuturesContract("ETH/USD/H24")))
        .isEqualTo("ETHUSDH24");

    assertThat(BybitAdapters.convertToBybitSymbol(new OptionsContract("BTC/USDC/240110/45500/P")))
        .isEqualTo("BTC-10JAN24-45500-P");
  }

  @Test
  void convertToInstrument() {
    assertThat(convertBybitSymbolToInstrument("BTCUSDC", BybitCategory.SPOT))
        .isEqualTo(new CurrencyPair("BTC/USDC"));
    assertThat(convertBybitSymbolToInstrument("ETHUSDT", BybitCategory.LINEAR))
        .isEqualTo(new FuturesContract("ETH/USDT/PERP"));
    assertThat(convertBybitSymbolToInstrument("ETHPERP", BybitCategory.LINEAR))
        .isEqualTo(new FuturesContract("ETH/USDC/PERP"));
    assertThat(convertBybitSymbolToInstrument("ETH-02FEB24", BybitCategory.LINEAR))
        .isEqualTo(new FuturesContract("ETH/USDC/02FEB24"));
    assertThat(convertBybitSymbolToInstrument("ETHUSDT-02FEB24", BybitCategory.LINEAR))
        .isEqualTo(new FuturesContract("ETH/USDT/02FEB24"));
    assertThat(convertBybitSymbolToInstrument("ETHUSDH24", BybitCategory.INVERSE))
        .isEqualTo(new FuturesContract("ETH/USD/H24"));
  }

  @Test
  void mapBybitStatusCoversWholeTable() {
    // PreLaunch and PendingOpen are both pre-listing states.
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.PRE_LAUNCH, false))
        .isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(
            BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.PENDING_OPEN, true))
        .isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.TRADING, false))
        .isEqualTo(InstrumentStatus.TRADING);
    // Delivering is a post-expiry delivery phase, always treated as expired.
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.DELIVERING, false))
        .isEqualTo(InstrumentStatus.EXPIRED);
    // A Closed futures/option contract expired; a Closed perpetual/spot was delisted.
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.CLOSED, true))
        .isEqualTo(InstrumentStatus.EXPIRED);
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.CLOSED, false))
        .isEqualTo(InstrumentStatus.DELISTED);
    // v5 never reports Settling; it is intentionally left unmapped.
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.SETTLING, true))
        .isEqualTo(InstrumentStatus.UNKNOWN);
    assertThat(BybitAdapters.mapBybitStatus(BybitInstrumentInfo.InstrumentStatus.UNKNOWN, false))
        .isEqualTo(InstrumentStatus.UNKNOWN);
  }

  @Test
  void unreportedStatusLeavesTheFieldUnset() {
    assertThat(BybitAdapters.mapBybitStatus(null, false)).isNull();
  }

  @Test
  void unknownRawStatusDeserializesToUnknownInsteadOfFailing() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    assertThat(mapper.readValue("\"Trading\"", BybitInstrumentInfo.InstrumentStatus.class))
        .isEqualTo(BybitInstrumentInfo.InstrumentStatus.TRADING);
    assertThat(mapper.readValue("\"SomethingNew\"", BybitInstrumentInfo.InstrumentStatus.class))
        .isEqualTo(BybitInstrumentInfo.InstrumentStatus.UNKNOWN);
    assertThat(mapper.readValue("null", BybitInstrumentInfo.InstrumentStatus.class)).isNull();
  }

  @Test
  void unknownStatusSurvivesSerializationRoundTrip() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    assertThat(mapper.writeValueAsString(BybitInstrumentInfo.InstrumentStatus.UNKNOWN))
        .isEqualTo("\"UNKNOWN\"");
    assertThat(mapper.readValue("\"UNKNOWN\"", BybitInstrumentInfo.InstrumentStatus.class))
        .isEqualTo(BybitInstrumentInfo.InstrumentStatus.UNKNOWN);
    assertThat(mapper.writeValueAsString(BybitInstrumentInfo.InstrumentStatus.TRADING))
        .isEqualTo("\"Trading\"");
  }
}
