package tn.miniprojet.hotel.repository;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.hotel.model.ReservationHotel;

public interface ReservationHotelRepository extends JpaRepository<ReservationHotel, String> {

    boolean existsByChambreId(Long chambreId);

    @Query("select r from ReservationHotel r where (:chambreId = 0L or r.chambreId = :chambreId) "
            + "and (:statut = '' or r.statut = :statut) and (:cle = '' or r.cleIdempotence = :cle)")
    Page<ReservationHotel> chercher(@Param("chambreId") long chambreId, @Param("statut") String statut,
                                    @Param("cle") String cle, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationHotel r set r.statut = 'CONFIRMEE', r.majA = :maintenant "
            + "where r.id = :id and r.statut = 'EN_ATTENTE'")
    int confirmer(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReservationHotel r set r.statut = 'ANNULEE', r.majA = :maintenant "
            + "where r.id = :id and r.statut in ('EN_ATTENTE', 'CONFIRMEE')")
    int annuler(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant);
}
