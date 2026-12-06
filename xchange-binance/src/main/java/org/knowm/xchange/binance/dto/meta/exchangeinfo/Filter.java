package org.knowm.xchange.binance.dto.meta.exchangeinfo;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class Filter {

  private String maxPrice;

  private String filterType;

  private String tickSize;

  private String minPrice;

  private String minQty;

  private String maxQty;

  private String stepSize;

  private String minNotional;

  private String maxNotional;

  private String notional;

  private String multiplierUp;

  private String multiplierDown;

  private String multiplierDecimal;

  private String avgPriceMins;

  private String bidMultiplierUp;

  private String bidMultiplierDown;

  private String askMultiplierUp;

  private String askMultiplierDown;

  private String maxNumOrders;

  private String maxNumAlgoOrders;

  private String maxNumIcebergOrders;

  private String maxPosition;

  private String limit;

  private String applyMinToMarket;

  private String applyMaxToMarket;

  @Override
  public String toString() {
    return "Filter{"
        + "maxPrice='"
        + maxPrice
        + '\''
        + ", filterType='"
        + filterType
        + '\''
        + ", tickSize='"
        + tickSize
        + '\''
        + ", minPrice='"
        + minPrice
        + '\''
        + ", minQty='"
        + minQty
        + '\''
        + ", maxQty='"
        + maxQty
        + '\''
        + ", stepSize='"
        + stepSize
        + '\''
        + ", minNotional='"
        + minNotional
        + '\''
        + ", maxNotional='"
        + maxNotional
        + '\''
        + ", notional='"
        + notional
        + '\''
        + ", multiplierUp='"
        + multiplierUp
        + '\''
        + ", multiplierDown='"
        + multiplierDown
        + '\''
        + ", multiplierDecimal='"
        + multiplierDecimal
        + '\''
        + ", avgPriceMins='"
        + avgPriceMins
        + '\''
        + ", bidMultiplierUp='"
        + bidMultiplierUp
        + '\''
        + ", bidMultiplierDown='"
        + bidMultiplierDown
        + '\''
        + ", askMultiplierUp='"
        + askMultiplierUp
        + '\''
        + ", askMultiplierDown='"
        + askMultiplierDown
        + '\''
        + ", maxNumOrders='"
        + maxNumOrders
        + '\''
        + ", maxNumAlgoOrders='"
        + maxNumAlgoOrders
        + '\''
        + ", maxNumIcebergOrders='"
        + maxNumIcebergOrders
        + '\''
        + ", maxPosition='"
        + maxPosition
        + '\''
        + ", limit='"
        + limit
        + '\''
        + ", applyMinToMarket='"
        + applyMinToMarket
        + '\''
        + ", applyMaxToMarket='"
        + applyMaxToMarket
        + '\''
        + '}';
  }
}
