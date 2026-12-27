package tn.miniprojet.orchestrateur.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import tn.miniprojet.orchestrateur.model.Sejour;

public interface SejourRepository extends JpaRepository<Sejour, String> {

    Optional<Sejour> findByCleIdempotence(String cleIdempotence);

    @Query("select s from Sejour s where (:clientId = '' or s.clientId = :clientId) and (:statut = '' or s.statut = :statut)")
    Page<Sejour> chercher(@Param("clientId") String clientId, @Param("statut") String statut, Pageable pageable);

    @Query("select s.id from Sejour s where (s.statut = 'EN_COURS' and s.majA < :limite) "
            + "or s.statut in ('COMPENSATION_INCOMPLETE', 'A_VERIFIER') order by s.majA")
    List<String> aReprendre(@Param("limite") LocalDateTime limite);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Sejour s set s.verrouJusqua = :jusqua where s.id = :id "
            + "and (s.verrouJusqua is null or s.verrouJusqua < :maintenant)")
    int verrouiller(@Param("id") String id, @Param("jusqua") LocalDateTime jusqua,
                    @Param("maintenant") LocalDateTime maintenant);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Sejour s set s.verrouJusqua = null where s.id = :id")
    int deverrouiller(@Param("id") String id);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Sejour s set s.tentativesReprise = s.tentativesReprise + 1 where s.id = :id")
    int incrementerTentatives(@Param("id") String id);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Sejour s set s.statut = 'EN_COURS', s.cause = 'ANNULATION_CLIENT', s.majA = :maintenant "
            + "where s.id = :id and s.statut = 'CONFIRME'")
    int demarrerAnnulation(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant);
}
