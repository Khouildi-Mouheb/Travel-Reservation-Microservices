package tn.miniprojet.orchestrateur.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.miniprojet.orchestrateur.model.EtapeSejour;

public interface EtapeSejourRepository extends JpaRepository<EtapeSejour, Long> {

    List<EtapeSejour> findBySejourIdOrderById(UUID sejourId);
}
