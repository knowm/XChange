package org.knowm.xchange.gateio;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeFactory;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.gateio.dto.GateioExchangeType;
import org.knowm.xchange.instrument.Instrument;

class GateioExchangeFuturesMetadataTest extends GateioExchangeWiremock {

  /**
   * The futures metadata load must report every crypto contract, whatever its status, and keep the
   * synthetic instruments Gate lists next to them (tokenized stocks and indices) out.
   */
  @Test
  void metadata_keepsEveryCryptoContractAndDropsSyntheticOnes() throws IOException {
    ExchangeSpecification spec = new ExchangeSpecification(GateioExchange.class);
    spec.setSslUri(exchange.getExchangeSpecification().getSslUri());
    spec.setExchangeSpecificParametersItem(
        GateioExchange.EXCHANGE_TYPE, GateioExchangeType.FUTURES);
    GateioExchange futuresExchange = (GateioExchange) ExchangeFactory.INSTANCE.createExchange(spec);

    Map<Instrument, InstrumentMetaData> instruments =
        futuresExchange.getExchangeMetaData().getInstruments();

    InstrumentMetaData eth = instruments.get(new FuturesContract("ETH/USDT/PERP"));
    assertThat(eth).isNotNull();
    // the fixture also carries a trading ETH_USDT entry; the live status wins the dedupe
    assertThat(eth.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(eth.getDelistingDate()).isNull();
    // tokenized stocks, indices, metals, forex and commodities are not crypto derivatives
    assertThat(instruments)
        .doesNotContainKey(new FuturesContract("AAPL/USDT/PERP"))
        .doesNotContainKey(new FuturesContract("AUS200/USDT/PERP"));
  }
}
