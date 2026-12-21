package info.bitrich.xchangestream.gateio.dto.response.position;

import com.fasterxml.jackson.annotation.JsonProperty;
import info.bitrich.xchangestream.gateio.dto.response.GateioWsNotification;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Data;
import lombok.experimental.SuperBuilder;
import lombok.extern.jackson.Jacksonized;

@Data
@SuperBuilder
@Jacksonized
public class GateioMultipleFuturesPositionNotification extends GateioWsNotification {

  @JsonProperty("result")
  private List<FuturesPositionPayload> result;

  public List<GateioSingleFuturesPositionNotification> toSingleNotifications() {
    return result.stream()
        .map(
            position ->
                GateioSingleFuturesPositionNotification.builder()
                    .result(position)
                    .time(getTime())
                    .timeMs(getTimeMs())
                    .channel(getChannel())
                    .event(getEvent())
                    .error(getError())
                    .build())
        .collect(Collectors.toList());
  }
}
