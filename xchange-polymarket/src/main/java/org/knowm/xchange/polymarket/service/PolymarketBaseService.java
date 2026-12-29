package org.knowm.xchange.polymarket.service;

import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.exceptions.ExchangeSecurityException;
import org.knowm.xchange.polymarket.Polymarket;
import org.knowm.xchange.polymarket.PolymarketAuthenticated;
import org.knowm.xchange.polymarket.PolymarketExchange;
import org.knowm.xchange.polymarket.eip712.PolymarketOrder;
import org.knowm.xchange.service.BaseExchangeService;
import org.knowm.xchange.utils.timestamp.UnixTimestampFactory;

/** Shared plumbing for Polymarket services: proxies, credentials and L2 header values. */
public class PolymarketBaseService extends BaseExchangeService<PolymarketExchange> {

  protected final Polymarket polymarket;
  protected final PolymarketAuthenticated polymarketAuthenticated;
  protected final PolymarketDigest signatureCreator;

  protected PolymarketBaseService(PolymarketExchange exchange) {
    super(exchange);
    this.polymarket = exchange.getPolymarket();
    this.polymarketAuthenticated = exchange.getPolymarketAuthenticated();
    this.signatureCreator =
        PolymarketDigest.createInstance(exchange.getExchangeSpecification().getSecretKey());
  }

  /** The {@code POLY_ADDRESS} header value: {@code userName}, or the {@code address} parameter. */
  protected String address() {
    ExchangeSpecification spec = exchange.getExchangeSpecification();
    String address = spec.getUserName();
    if (address == null || address.isEmpty()) {
      Object param = spec.getExchangeSpecificParametersItem(PolymarketExchange.PARAM_ADDRESS);
      address = param == null ? null : param.toString();
    }
    return require(address, "address (userName or the 'address' parameter)");
  }

  protected String apiKey() {
    return require(exchange.getExchangeSpecification().getApiKey(), "apiKey");
  }

  protected String passphrase() {
    ExchangeSpecification spec = exchange.getExchangeSpecification();
    String passphrase = spec.getPassword();
    if (passphrase == null || passphrase.isEmpty()) {
      Object param = spec.getExchangeSpecificParametersItem(PolymarketExchange.PARAM_PASSPHRASE);
      passphrase = param == null ? null : param.toString();
    }
    return require(passphrase, "passphrase (password or the 'passphrase' parameter)");
  }

  protected PolymarketDigest signatureCreator() {
    if (signatureCreator == null) {
      throw new ExchangeSecurityException("Polymarket credentials are missing: secretKey");
    }
    return signatureCreator;
  }

  /** A fresh Unix epoch seconds timestamp for the {@code POLY_TIMESTAMP} header. */
  protected String timestamp() {
    return String.valueOf(UnixTimestampFactory.INSTANCE.createValue());
  }

  /** The configured {@code signature_type} parameter; EOA when absent. */
  protected PolymarketOrder.SignatureType signatureType() {
    Object value =
        exchange
            .getExchangeSpecification()
            .getExchangeSpecificParametersItem(PolymarketExchange.PARAM_SIGNATURE_TYPE);
    if (value instanceof Number) {
      return PolymarketOrder.SignatureType.fromValue(((Number) value).intValue());
    }
    if (value instanceof String && !((String) value).isBlank()) {
      return PolymarketOrder.SignatureType.fromValue(Integer.parseInt(((String) value).trim()));
    }
    return PolymarketOrder.SignatureType.EOA;
  }

  private static String require(String value, String name) {
    if (value == null || value.isEmpty()) {
      throw new ExchangeSecurityException("Polymarket credentials are missing: " + name);
    }
    return value;
  }
}
