package info.bitrich.xchangestream.service.netty;

import static org.assertj.core.api.Assertions.assertThat;

import info.bitrich.xchangestream.service.exception.NotConnectedException;
import io.reactivex.rxjava3.observers.TestObserver;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class NettyStreamingServiceTest {

  private final TestService service = new TestService();

  @Test
  void redactedUriDropsPathAndQueryTokens() {
    assertThat(
            NettyStreamingService.redactedUri(
                URI.create("wss://fstream.binance.com/ws/secretListenKey")))
        .isEqualTo("wss://fstream.binance.com");
    assertThat(
            NettyStreamingService.redactedUri(
                URI.create("wss://ws-api.kucoin.com:443/endpoint?token=secretToken&connectId=1")))
        .isEqualTo("wss://ws-api.kucoin.com:443");
  }

  @Test
  void retrySubscribesAfterMessageConstructionFails() {
    TestObserver<String> observer = service.subscribeChannel("trades", "BTC").retry(1).test();

    assertThat(service.attempts).isEqualTo(2);
    assertThat(service.sentMessages).containsExactly("subscribe trades_BTC");

    String id = service.getSubscriptionUniqueId("trades", "BTC");
    service.handleChannelMessage(id, "trade");
    observer.assertValue("trade").assertNoErrors();

    observer.dispose();
    assertThat(service.channels).isEmpty();
  }

  @Test
  void failedSubscriptionReportsOriginalExceptionWithoutRegisteringChannel() {
    service.subscribeChannel("trades", "BTC").test().assertError(service.failure);

    assertThat(service.channels).isEmpty();
  }

  @Test
  void closedSocketRejectsSubscriptionBeforeMessageConstruction() {
    service.socketOpen = false;

    service.subscribeChannel("trades", "BTC").test().assertError(NotConnectedException.class);

    assertThat(service.attempts).isZero();
    assertThat(service.channels).isEmpty();
  }

  private static class TestService extends NettyStreamingService<String> {
    private final IOException failure = new IOException("Cannot create subscribe message");
    private final List<String> sentMessages = new ArrayList<>();
    private boolean socketOpen = true;
    private int attempts;

    TestService() {
      super("ws://localhost");
    }

    @Override
    public boolean isSocketOpen() {
      return socketOpen;
    }

    @Override
    public String getSubscribeMessage(String channelName, Object... args) throws IOException {
      if (++attempts == 1) {
        throw failure;
      }
      return "subscribe " + getSubscriptionUniqueId(channelName, args);
    }

    @Override
    public String getUnsubscribeMessage(String channelName, Object... args) {
      return "unsubscribe " + channelName;
    }

    @Override
    public void sendMessage(String message) {
      sentMessages.add(message);
    }

    @Override
    protected String getChannelNameFromMessage(String message) {
      return message;
    }

    @Override
    public void messageHandler(String message) {}
  }
}
