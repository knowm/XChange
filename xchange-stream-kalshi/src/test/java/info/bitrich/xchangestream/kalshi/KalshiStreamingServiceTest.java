package info.bitrich.xchangestream.kalshi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class KalshiStreamingServiceTest {

  private final ObjectMapper objectMapper = new ObjectMapper();
  private KalshiStreamingService service;

  @BeforeEach
  void setUp() {
    service =
        new KalshiStreamingService(
            "wss://api.elections.kalshi.com/trade-api/ws/v2", null, null, null);
  }

  @Test
  void routesOrderbookMessagesToTheOrderbookDeltaChannel() throws Exception {
    JsonNode snapshot =
        objectMapper.readTree(
            "{\"type\": \"orderbook_snapshot\", \"sid\": 1, \"seq\": 1,"
                + " \"msg\": {\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\"}}");
    JsonNode delta =
        objectMapper.readTree(
            "{\"type\": \"orderbook_delta\", \"sid\": 1, \"seq\": 2,"
                + " \"msg\": {\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\"}}");

    assertThat(service.getChannelNameFromMessage(snapshot))
        .isEqualTo("orderbook_delta:KXEXAMPLE-99DEC31-T50");
    assertThat(service.getChannelNameFromMessage(delta))
        .isEqualTo("orderbook_delta:KXEXAMPLE-99DEC31-T50");
  }

  @Test
  void routesTickerAndTradeMessagesByMarketTicker() throws Exception {
    JsonNode ticker =
        objectMapper.readTree(
            "{\"type\": \"ticker\", \"msg\": {\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\"}}");
    JsonNode trade =
        objectMapper.readTree(
            "{\"type\": \"trade\", \"msg\": {\"market_ticker\": \"KXEXAMPLE-99DEC31-T50\"}}");

    assertThat(service.getChannelNameFromMessage(ticker)).isEqualTo("ticker:KXEXAMPLE-99DEC31-T50");
    assertThat(service.getChannelNameFromMessage(trade)).isEqualTo("trade:KXEXAMPLE-99DEC31-T50");
  }

  @Test
  void buildsSubscribeMessage() throws Exception {
    JsonNode command =
        objectMapper.readTree(service.getSubscribeMessage("orderbook_delta:KXEXAMPLE-99DEC31-T50"));

    assertThat(command.get("cmd").asText()).isEqualTo("subscribe");
    assertThat(command.get("id").asInt()).isPositive();
    assertThat(command.get("params").get("channels").get(0).asText()).isEqualTo("orderbook_delta");
    assertThat(command.get("params").get("market_ticker").asText())
        .isEqualTo("KXEXAMPLE-99DEC31-T50");
  }

  @Test
  void unsubscribesBySubscriptionIdFromTheSubscribedAck() throws Exception {
    JsonNode subscribeCommand =
        objectMapper.readTree(service.getSubscribeMessage("orderbook_delta:KXEXAMPLE-99DEC31-T50"));
    int requestId = subscribeCommand.get("id").asInt();

    service.handleMessage(
        objectMapper.readTree(
            "{\"id\": "
                + requestId
                + ", \"type\": \"subscribed\","
                + " \"msg\": {\"channel\": \"orderbook_delta\", \"sid\": 42}}"));

    JsonNode unsubscribeCommand =
        objectMapper.readTree(
            service.getUnsubscribeMessage("orderbook_delta:KXEXAMPLE-99DEC31-T50"));
    assertThat(unsubscribeCommand.get("cmd").asText()).isEqualTo("unsubscribe");
    assertThat(unsubscribeCommand.get("params").get("sids").get(0).asInt()).isEqualTo(42);
  }

  @Test
  void returnsNoUnsubscribeMessageForUnknownChannels() throws Exception {
    assertThat(service.getUnsubscribeMessage("orderbook_delta:KXUNKNOWN-99DEC31-T50")).isNull();
  }
}
