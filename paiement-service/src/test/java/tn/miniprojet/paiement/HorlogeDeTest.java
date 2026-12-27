package tn.miniprojet.paiement;

import java.time.Instant;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class HorlogeDeTest {

    public static final Instant DEPART = Instant.parse("2027-06-01T10:00:00Z");

    @Bean
    @Primary
    public MutableClock horlogeModifiable() {
        return new MutableClock(DEPART);
    }
}
