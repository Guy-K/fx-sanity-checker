package io.github.guyk.fxcheck.rates;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.net.http.HttpClient;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;

class FrankfurterClientTest {

  @Test
  void requestFactory_connectsWithinTwoSecondsAndReadsWithinFive() throws Exception {
    JdkClientHttpRequestFactory factory = FrankfurterClient.requestFactory();

    HttpClient httpClient = (HttpClient) field(factory, "httpClient");
    assertThat(httpClient.connectTimeout()).contains(FrankfurterClient.CONNECT_TIMEOUT);
    assertThat(httpClient.connectTimeout()).contains(Duration.ofSeconds(2));
    assertThat(field(factory, "readTimeout")).isEqualTo(Duration.ofSeconds(5));
    assertThat(field(factory, "readTimeout")).isEqualTo(FrankfurterClient.READ_TIMEOUT);
  }

  private static Object field(Object target, String name) throws ReflectiveOperationException {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }
}
