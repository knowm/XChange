package org.knowm.xchange.kalshi.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.Test;

public class KalshiClockSyncTest {

  @Test
  void calibratesOffsetFromDateHeader() throws Exception {
    long skewMillis = 600_000; // pretend the server clock is ten minutes ahead
    try (ServerSocket serverSocket = new ServerSocket(0)) {
      Thread server = new Thread(() -> serveOnce(serverSocket, skewMillis));
      server.setDaemon(true);
      server.start();

      KalshiClockSync clockSync =
          new KalshiClockSync("http://127.0.0.1:" + serverSocket.getLocalPort());
      long calibrated = clockSync.currentTimeMillis();

      // The Date header only has second resolution, so allow a generous margin.
      assertThat(calibrated - System.currentTimeMillis())
          .isBetween(skewMillis - 5_000, skewMillis + 5_000);
    }
  }

  @Test
  void fallsBackToLocalClockWhenCalibrationFails() throws Exception {
    int unusedPort;
    try (ServerSocket serverSocket = new ServerSocket(0)) {
      unusedPort = serverSocket.getLocalPort();
    }

    KalshiClockSync clockSync = new KalshiClockSync("http://127.0.0.1:" + unusedPort);
    long calibrated = clockSync.currentTimeMillis();

    assertThat(Math.abs(calibrated - System.currentTimeMillis())).isLessThan(5_000);
  }

  private static void serveOnce(ServerSocket serverSocket, long skewMillis) {
    try (Socket socket = serverSocket.accept()) {
      BufferedReader reader =
          new BufferedReader(
              new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
      while (true) {
        String line = reader.readLine();
        if (line == null || line.isEmpty()) {
          break;
        }
      }
      String date =
          DateTimeFormatter.RFC_1123_DATE_TIME.format(
              Instant.ofEpochMilli(System.currentTimeMillis() + skewMillis)
                  .atOffset(ZoneOffset.UTC));
      OutputStream out = socket.getOutputStream();
      out.write(
          ("HTTP/1.1 200 OK\r\nDate: "
                  + date
                  + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
              .getBytes(StandardCharsets.UTF_8));
      out.flush();
    } catch (Exception e) {
      // The test will fail on its assertions if the response never arrives.
    }
  }
}
