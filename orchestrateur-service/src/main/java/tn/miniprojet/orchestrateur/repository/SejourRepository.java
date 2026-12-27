package tn.miniprojet.orchestrateur.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tn.miniprojet.orchestrateur.model.Sejour;
import tn.miniprojet.orchestrateur.model.Statut;

public interface SejourRepository extends JpaRepository<Sejour, UUID> {

    Optional<Sejour> findByClientIdAndCleIdempotence(String clientId, String cle);

    List<Sejour> findByStatutInAndMajABefore(Collection<Statut> statuts, Instant limite);

    @Query("select s from Sejour s where (:tous = true or s.clientId = :client) and s.statut in :statuts")
    Page<Sejour> chercher(boolean tous, String client, Collection<Statut> statuts, Pageable page);
}
