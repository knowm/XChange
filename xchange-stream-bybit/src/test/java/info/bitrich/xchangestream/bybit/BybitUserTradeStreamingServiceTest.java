package info.bitrich.xchangestream.bybit;

import static info.bitrich.xchangestream.core.StreamingExchange.WS_CONNECTION_TIMEOUT;
import static info.bitrich.xchangestream.core.StreamingExchange.WS_IDLE_TIMEOUT;
import static info.bitrich.xchangestream.core.StreamingExchange.WS_RETRY_DURATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.disposables.Disposable;
import java.lang.reflect.Field;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.knowm.xchange.ExchangeSpecification;

class BybitUserTradeStreamingServiceTest {

  @Test
  void disconnectDisposesPingPongSubscription() throws Exception {
    BybitUserTradeStreamingService service = createService();

    Disposable pingPongSubscription = Observable.never().subscribe();
    setPingPongSubscription(service, pingPongSubscription);

    service.disconnect().blockingAwait();

    assertThat(pingPongSubscription.isDisposed()).isTrue();
  }

  @Test
  void repeatedDisconnectIsSafe() throws Exception {
    BybitUserTradeStreamingService service = createService();
    Disposable pingPongSubscription = Observable.never().subscribe();
    setPingPongSubscription(service, pingPongSubscription);

    assertThatCode(() -> service.disconnect().blockingAwait()).doesNotThrowAnyException();
    assertThatCode(() -> service.disconnect().blockingAwait()).doesNotThrowAnyException();
    assertThat(pingPongSubscription.isDisposed()).isTrue();
  }

  private static BybitUserTradeStreamingService createService() {
    ExchangeSpecification spec = new ExchangeSpecification(BybitStreamingExchange.class);
    spec.setExchangeSpecificParametersItem(WS_CONNECTION_TIMEOUT, Duration.ofSeconds(10));
    spec.setExchangeSpecificParametersItem(WS_RETRY_DURATION, Duration.ofSeconds(15));
    spec.setExchangeSpecificParametersItem(WS_IDLE_TIMEOUT, 15);
    return new BybitUserTradeStreamingService("wss://stream.bybit.com/v5/trade", spec);
  }

  private static void setPingPongSubscription(
      BybitUserTradeStreamingService service, Disposable subscription) throws Exception {
    Field field = BybitUserTradeStreamingService.class.getDeclaredField("pingPongSubscription");
    field.setAccessible(true);
    field.set(service, subscription);
  }
}
