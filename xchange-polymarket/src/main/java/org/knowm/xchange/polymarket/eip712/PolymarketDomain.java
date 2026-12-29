package org.knowm.xchange.polymarket.eip712;

/**
 * EIP-712 domain for the Polymarket CTF Exchange.
 *
 * <p>Polymarket pins the verifying contract to its CTF Exchange on Polygon mainnet; the values in
 * {@link #polygonCtfExchange()} are static configuration shared by the on-chain contract and
 * Polymarket's own client libraries.
 */
public final class PolymarketDomain {

  private final String name;
  private final String version;
  private final long chainId;
  private final String verifyingContract;

  public PolymarketDomain(String name, String version, long chainId, String verifyingContract) {
    this.name = name;
    this.version = version;
    this.chainId = chainId;
    this.verifyingContract = verifyingContract;
  }

  public String getName() {
    return name;
  }

  public String getVersion() {
    return version;
  }

  public long getChainId() {
    return chainId;
  }

  public String getVerifyingContract() {
    return verifyingContract;
  }

  /**
   * Polygon mainnet Polymarket CTF Exchange.
   *
   * <p>Verifying contract {@code 0x4bFb41d5B3570DeFd03C39a9A4D8dE6Bd8B8982E} is the production CTF
   * Exchange address on Polygon (chain id 137).
   */
  public static PolymarketDomain polygonCtfExchange() {
    return new PolymarketDomain(
        "Polymarket CTF Exchange", "1", 137L, "0x4bFb41d5B3570DeFd03C39a9A4D8dE6Bd8B8982E");
  }
}
