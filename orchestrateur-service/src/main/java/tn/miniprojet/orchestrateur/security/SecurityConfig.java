package tn.miniprojet.orchestrateur.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain regles(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable()) // API sans cookie : pas de risque CSRF
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/token", "/sante", "/error", "/openapi.yaml",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/v1/metriques").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/sejours").hasRole("CLIENT")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(roles())))
                .build();
    }

    @Bean
    JwtEncoder jwtEncoder(ClientsConfig config) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(cle(config)));
    }

    @Bean
    JwtDecoder jwtDecoder(ClientsConfig config) {
        NimbusJwtDecoder decodeur = NimbusJwtDecoder.withSecretKey(cle(config)).build();
        decodeur.setJwtValidator(JwtValidators.createDefaultWithIssuer(Jetons.EMETTEUR));
        return decodeur;
    }

    private JwtAuthenticationConverter roles() {
        var lecteur = new JwtGrantedAuthoritiesConverter();
        lecteur.setAuthoritiesClaimName("roles");
        lecteur.setAuthorityPrefix("ROLE_");
        var convertisseur = new JwtAuthenticationConverter();
        convertisseur.setJwtGrantedAuthoritiesConverter(lecteur);
        return convertisseur;
    }

    private SecretKey cle(ClientsConfig config) {
        return new SecretKeySpec(config.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
