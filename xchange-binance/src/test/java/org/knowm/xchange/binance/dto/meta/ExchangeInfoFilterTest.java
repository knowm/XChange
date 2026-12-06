package org.knowm.xchange.binance.dto.meta;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.binance.dto.meta.exchangeinfo.Filter;

class ExchangeInfoFilterTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static JsonNode root;

  @BeforeAll
  static void loadJson() throws Exception {
    try (InputStream is =
        ExchangeInfoFilterTest.class.getResourceAsStream(
            "/org/knowm/xchange/binance/dto/meta/exchangeinfo/example-filters.json")) {
      root = MAPPER.readTree(is);
    }
  }

  private static Filter filter(String market, int index) throws Exception {
    return MAPPER.treeToValue(root.get(market).get(index), Filter.class);
  }

  @Test
  void spotPercentPrice() throws Exception {
    Filter f = filter("spot", 0);

    assertThat(f.getFilterType()).isEqualTo("PERCENT_PRICE");
    assertThat(f.getMultiplierUp()).isEqualTo("1.3000");
    assertThat(f.getMultiplierDown()).isEqualTo("0.7000");
    assertThat(f.getAvgPriceMins()).isEqualTo("5");
  }

  @Test
  void spotPercentPriceBySide() throws Exception {
    Filter f = filter("spot", 1);

    assertThat(f.getBidMultiplierUp()).isEqualTo("1.2");
    assertThat(f.getBidMultiplierDown()).isEqualTo("0.2");
    assertThat(f.getAskMultiplierUp()).isEqualTo("5");
    assertThat(f.getAskMultiplierDown()).isEqualTo("0.8");
    assertThat(f.getAvgPriceMins()).isEqualTo("1");
  }

  @Test
  void spotNotional() throws Exception {
    Filter f = filter("spot", 2);

    assertThat(f.getMinNotional()).isEqualTo("5.00000000");
    assertThat(f.getMaxNotional()).isEqualTo("9000000.00000000");
    assertThat(f.getApplyMinToMarket()).isEqualTo("true");
    assertThat(f.getApplyMaxToMarket()).isEqualTo("false");
    assertThat(f.getAvgPriceMins()).isEqualTo("5");
  }

  @Test
  void spotOrderCountsAndPosition() throws Exception {
    assertThat(filter("spot", 3).getMaxNumOrders()).isEqualTo("200");
    assertThat(filter("spot", 4).getMaxNumAlgoOrders()).isEqualTo("5");
    assertThat(filter("spot", 5).getMaxNumIcebergOrders()).isEqualTo("5");
    assertThat(filter("spot", 6).getMaxPosition()).isEqualTo("10.00000000");
  }

  @Test
  void futuresFilters() throws Exception {
    Filter percentPrice = filter("futures", 0);
    assertThat(percentPrice.getMultiplierUp()).isEqualTo("1.0500");
    assertThat(percentPrice.getMultiplierDown()).isEqualTo("0.9500");
    assertThat(percentPrice.getMultiplierDecimal()).isEqualTo("4");

    assertThat(filter("futures", 1).getLimit()).isEqualTo("200");
    assertThat(filter("futures", 2).getLimit()).isEqualTo("10");
  }

  @Test
  void toStringIncludesNewFields() throws Exception {
    List<Filter> filters =
        List.of(filter("spot", 0), filter("spot", 6), filter("futures", 0), filter("futures", 1));
    String all = filters.toString();

    assertThat(all)
        .contains("multiplierUp='1.3000'")
        .contains("avgPriceMins='5'")
        .contains("maxPosition='10.00000000'")
        .contains("multiplierDecimal='4'")
        .contains("limit='200'");
  }
}
