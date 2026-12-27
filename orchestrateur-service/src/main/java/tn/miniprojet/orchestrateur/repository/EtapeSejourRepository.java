package tn.miniprojet.orchestrateur.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.miniprojet.orchestrateur.model.EtapeSejour;

public interface EtapeSejourRepository extends JpaRepository<EtapeSejour, Long> {

    List<EtapeSejour> findBySejourIdOrderByIdAsc(String sejourId);

    boolean existsBySejourIdAndEtapeAndResultatIn(String sejourId, String etape, List<String> resultats);
}
