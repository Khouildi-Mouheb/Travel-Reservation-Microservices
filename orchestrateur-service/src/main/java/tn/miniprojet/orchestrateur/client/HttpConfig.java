package tn.miniprojet.orchestrateur.client;

import java.net.http.HttpClient;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Client HTTP du JDK en HTTP/1.1 ; les délais et le certificat viennent de spring.http.clients.*. */
@Configuration
public class HttpConfig {

    @Bean
    public ClientHttpRequestFactoryBuilder<?> clientHttp() {
        return ClientHttpRequestFactoryBuilder.jdk()
                .withHttpClientCustomizer(client -> client.version(HttpClient.Version.HTTP_1_1));
    }
}
