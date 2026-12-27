package tn.miniprojet.vol.repository;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.vol.model.Vol;

public interface VolRepository extends JpaRepository<Vol, Long> {

    @Query("select v from Vol v where (:depart = '' or v.depart = :depart) and (:arrivee = '' or v.arrivee = :arrivee)")
    Page<Vol> chercher(@Param("depart") String depart, @Param("arrivee") String arrivee, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Vol v set v.nombreDispo = v.nombreDispo - :n where v.id = :id and v.nombreDispo >= :n")
    int retirerPlaces(@Param("id") Long id, @Param("n") int n);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Vol v set v.nombreDispo = v.nombreDispo + :n where v.id = :id")
    int rendrePlaces(@Param("id") Long id, @Param("n") int n);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Vol v set v.numeroVol = :numeroVol, v.depart = :depart, v.arrivee = :arrivee, "
            + "v.dateDepart = :dateDepart, v.prix = :prix, "
            + "v.nombreDispo = v.nombreDispo + (:total - v.nombreTotal), v.nombreTotal = :total "
            + "where v.id = :id and v.nombreDispo + (:total - v.nombreTotal) >= 0")
    int remplacer(@Param("id") Long id, @Param("numeroVol") String numeroVol, @Param("depart") String depart,
                  @Param("arrivee") String arrivee, @Param("dateDepart") LocalDateTime dateDepart,
                  @Param("total") int total, @Param("prix") java.math.BigDecimal prix);
}
