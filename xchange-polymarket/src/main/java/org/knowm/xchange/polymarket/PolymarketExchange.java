package org.knowm.xchange.polymarket;

import java.util.Map;
import org.knowm.xchange.BaseExchange;
import org.knowm.xchange.Exchange;
import org.knowm.xchange.ExchangeSpecification;
import org.knowm.xchange.client.ExchangeRestProxyBuilder;
import org.knowm.xchange.exceptions.ExchangeException;
import org.knowm.xchange.instrument.Instrument;
import org.knowm.xchange.polymarket.service.PolymarketAccountService;
import org.knowm.xchange.polymarket.service.PolymarketMarketDataService;
import org.knowm.xchange.polymarket.service.PolymarketTokenResolver;
import org.knowm.xchange.polymarket.service.PolymarketTradeService;

/**
 * <a href="https://polymarket.com">Polymarket</a> — a prediction-market central limit order book
 * (CLOB) settling on Polygon. Each market trades binary outcome tokens (YES/NO shares of a
 * conditional-token framework market) against USDC collateral; prices quote in USDC between 0 and 1
 * and a winning share redeems for 1 USDC.
 *
 * <p>Order placement is non-custodial: every order is an EIP-712 typed-data struct signed with the
 * trader's secp256k1 key and verified on-chain by the CTF Exchange contract, while REST calls are
 * additionally authenticated with Polymarket's L2 API credentials (API key, secret, passphrase)
 * sent as {@code POLY_*} headers.
 *
 * <p>Supported signature types (the {@code signature_type} exchange-specific parameter):
 *
 * <ul>
 *   <li>{@code 0} — EOA: the maker address is the signing key's own address (default)
 *   <li>{@code 1} — POLY_PROXY: the maker is a Polymarket proxy wallet owned by the signing EOA;
 *       set the proxy address via the {@code funder} parameter
 *   <li>{@code 2} — POLY_GNOSIS_SAFE: the maker is a Gnosis Safe owned by the signing EOA; set the
 *       Safe address via the {@code funder} parameter
 * </ul>
 *
 * <p>Credentials and parameters on the {@link ExchangeSpecification}:
 *
 * <ul>
 *   <li>{@code apiKey} / {@code secretKey} — Polymarket L2 API key id and (URL-safe base64) secret
 *   <li>{@code userName} (or the {@code address} parameter) — the {@code POLY_ADDRESS} header value
 *   <li>{@code password} (or the {@code passphrase} parameter) — the L2 API passphrase
 *   <li>{@code signing_key} — hex-encoded secp256k1 private key used for EIP-712 order signing
 *   <li>{@code signature_type}, {@code funder} — see above
 *   <li>{@code token_ids} — optional {@code Map<String, String>} from {@code Instrument#toString()}
 *       to CLOB token id; markets not in the map are resolved dynamically via the Gamma API
 * </ul>
 *
 * <p>Instruments map to CLOB token ids (one id per outcome token). The mapping can be supplied
 * statically via {@code token_ids}, resolved dynamically via the Gamma API for Polymarket's rolling
 * crypto up/down series (instrument naming {@code <ASSET>-<N>M-<UP|DOWN>/USDC}, e.g. {@code
 * BTC-5M-UP/USDC}), or bypassed by passing a token id directly to the market-data methods.
 */
public class PolymarketExchange extends BaseExchange implements Exchange {

  public static final String CLOB_URL = "https://clob.polymarket.com";
  public static final String GAMMA_URL = "https://gamma-api.polymarket.com";

  /** The L2 API passphrase; {@link ExchangeSpecification#getPassword()} takes precedence. */
  public static final String PARAM_PASSPHRASE = "passphrase";

  /**
   * The {@code POLY_ADDRESS} value; {@link ExchangeSpecification#getUserName()} takes precedence.
   */
  public static final String PARAM_ADDRESS = "address";

  /** Hex-encoded secp256k1 private key used for EIP-712 order signing. */
  public static final String PARAM_SIGNING_KEY = "signing_key";

  /** 0 = EOA (default), 1 = POLY_PROXY, 2 = POLY_GNOSIS_SAFE. */
  public static final String PARAM_SIGNATURE_TYPE = "signature_type";

  /** Maker (proxy / Safe) address when {@code signature_type} is 1 or 2. */
  public static final String PARAM_FUNDER = "funder";

  /** Optional {@code Map<String, String>}: instrument string → CLOB token id. */
  public static final String PARAM_TOKEN_IDS = "token_ids";

  /** Optional override for the Gamma API base URL. */
  public static final String PARAM_GAMMA_API_URL = "gamma_api_url";

  private Polymarket polymarket;
  private PolymarketAuthenticated polymarketAuthenticated;
  private PolymarketGamma polymarketGamma;
  private PolymarketTokenResolver tokenResolver;

  public Polymarket getPolymarket() {
    return polymarket;
  }

  public PolymarketAuthenticated getPolymarketAuthenticated() {
    return polymarketAuthenticated;
  }

  public PolymarketGamma getPolymarketGamma() {
    return polymarketGamma;
  }

  @Override
  public void applySpecification(ExchangeSpecification exchangeSpecification) {
    this.polymarket =
        ExchangeRestProxyBuilder.forInterface(Polymarket.class, exchangeSpecification).build();
    this.polymarketAuthenticated =
        ExchangeRestProxyBuilder.forInterface(PolymarketAuthenticated.class, exchangeSpecification)
            .build();
    Object gammaUrl = exchangeSpecification.getExchangeSpecificParametersItem(PARAM_GAMMA_API_URL);
    this.polymarketGamma =
        ExchangeRestProxyBuilder.forInterface(PolymarketGamma.class, exchangeSpecification)
            .baseUrl(gammaUrl != null ? gammaUrl.toString() : GAMMA_URL)
            .build();
    this.tokenResolver = new PolymarketTokenResolver(polymarketGamma);

    super.applySpecification(exchangeSpecification);
  }

  @Override
  protected void initServices() {
    this.marketDataService = new PolymarketMarketDataService(this);
    this.accountService = new PolymarketAccountService(this);
    this.tradeService = new PolymarketTradeService(this);
  }

  @Override
  public ExchangeSpecification getDefaultExchangeSpecification() {
    ExchangeSpecification spec = new ExchangeSpecification(this.getClass());
    spec.setSslUri(CLOB_URL);
    spec.setHost("clob.polymarket.com");
    spec.setPort(443);
    spec.setExchangeName("Polymarket");
    spec.setExchangeDescription(
        "Polymarket is a prediction-market CLOB on Polygon trading USDC-collateralized binary"
            + " outcome tokens with EIP-712 signed orders.");
    return spec;
  }

  /**
   * Resolves an instrument to the CLOB token id of its outcome token: first via the {@code
   * token_ids} parameter map, then dynamically via the Gamma API.
   *
   * @throws ExchangeException if the instrument cannot be resolved
   */
  public String getTokenId(Instrument instrument) {
    String key = instrument.toString();
    Object configured = exchangeSpecification.getExchangeSpecificParametersItem(PARAM_TOKEN_IDS);
    if (configured instanceof Map) {
      Object tokenId = ((Map<?, ?>) configured).get(key);
      if (tokenId != null && !tokenId.toString().isBlank()) {
        return tokenId.toString();
      }
    }
    String resolved = tokenResolver.resolveTokenId(key, System.currentTimeMillis() / 1000L);
    if (resolved != null) {
      return resolved;
    }
    throw new ExchangeException(
        "No CLOB token id known for "
            + key
            + " — provide one via the token_ids parameter, or use an instrument name the Gamma"
            + " API resolver understands (<ASSET>-<N>M-<UP|DOWN>/USDC)");
  }
}
