package tn.miniprojet.hotel.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.hotel.model.ReservationHotel;

public interface ReservationHotelRepository extends JpaRepository<ReservationHotel, String> {

    Optional<ReservationHotel> findByCleIdempotence(String cleIdempotence);

    boolean existsByChambreId(Long chambreId);

    @Query("select r from ReservationHotel r where (:chambreId = 0L or r.chambreId = :chambreId) "
            + "and (:statut = '' or r.statut = :statut) and (:cle = '' or r.cleIdempotence = :cle)")
    Page<ReservationHotel> chercher(@Param("chambreId") long chambreId, @Param("statut") String statut,
                                    @Param("cle") String cle, Pageable pageable);

    @Query("select coalesce(sum(r.nombre), 0L) from ReservationHotel r where r.chambreId = :chambreId "
            + "and r.dateDebut <= :nuit and r.dateFin > :nuit "
            + "and (r.statut = 'CONFIRMEE' or (r.statut = 'EN_ATTENTE' and r.expireA > :maintenant))")
    long occupation(@Param("chambreId") Long chambreId, @Param("nuit") LocalDate nuit,
                    @Param("maintenant") LocalDateTime maintenant);

    @Query("select r from ReservationHotel r where r.chambreId = :chambreId and r.dateFin > :aujourdhui "
            + "and (r.statut = 'CONFIRMEE' or (r.statut = 'EN_ATTENTE' and r.expireA > :maintenant))")
    List<ReservationHotel> actives(@Param("chambreId") Long chambreId, @Param("aujourdhui") LocalDate aujourdhui,
                                   @Param("maintenant") LocalDateTime maintenant);

    @Query("select r.id from ReservationHotel r where r.statut = 'EN_ATTENTE' and r.expireA <= :maintenant")
    List<String> identifiantsExpires(@Param("maintenant") LocalDateTime maintenant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationHotel r set r.statut = 'CONFIRMEE', r.majA = :maintenant, r.version = r.version + 1 "
            + "where r.id = :id and r.statut = 'EN_ATTENTE' and r.expireA > :maintenant "
            + "and (:version = 0 or r.version = :version)")
    int confirmer(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant,
            @Param("version") int version);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationHotel r set r.statut = 'ANNULEE', r.majA = :maintenant, r.version = r.version + 1 "
            + "where r.id = :id and r.statut in ('EN_ATTENTE', 'CONFIRMEE') "
            + "and (:version = 0 or r.version = :version)")
    int annuler(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant,
            @Param("version") int version);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationHotel r set r.statut = 'EXPIREE', r.majA = :maintenant, r.version = r.version + 1 "
            + "where r.id = :id and r.statut = 'EN_ATTENTE' and r.expireA <= :maintenant")
    int expirer(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant);
}
