package tn.miniprojet.vol.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.vol.model.ReservationVol;

public interface ReservationVolRepository extends JpaRepository<ReservationVol, String> {

    Optional<ReservationVol> findByCleIdempotence(String cleIdempotence);

    boolean existsByVolId(Long volId);

    @Query("select r from ReservationVol r where (:volId = 0L or r.volId = :volId) "
            + "and (:statut = '' or r.statut = :statut) and (:cle = '' or r.cleIdempotence = :cle)")
    Page<ReservationVol> chercher(@Param("volId") long volId, @Param("statut") String statut,
                                  @Param("cle") String cle, Pageable pageable);

    @Query("select r.id from ReservationVol r where r.statut = 'EN_ATTENTE' and r.expireA <= :maintenant")
    List<String> identifiantsExpires(@Param("maintenant") LocalDateTime maintenant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationVol r set r.statut = 'CONFIRMEE', r.majA = :maintenant, r.version = r.version + 1 "
            + "where r.id = :id and r.statut = 'EN_ATTENTE' and r.expireA > :maintenant "
            + "and (:version = 0 or r.version = :version)")
    int confirmer(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant,
            @Param("version") int version);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationVol r set r.statut = 'ANNULEE', r.majA = :maintenant, r.version = r.version + 1 "
            + "where r.id = :id and r.statut in ('EN_ATTENTE', 'CONFIRMEE') "
            + "and (:version = 0 or r.version = :version)")
    int annuler(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant,
            @Param("version") int version);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationVol r set r.statut = 'EXPIREE', r.majA = :maintenant, r.version = r.version + 1 "
            + "where r.id = :id and r.statut = 'EN_ATTENTE' and r.expireA <= :maintenant")
    int expirer(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant);
}
