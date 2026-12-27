package tn.miniprojet.hotel.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.hotel.model.Chambre;

public interface ChambreRepository extends JpaRepository<Chambre, Long> {

    @Query("select c from Chambre c where (:type = '' or c.type = :type) and c.capacite >= :capaciteMin")
    Page<Chambre> chercher(@Param("type") String type, @Param("capaciteMin") int capaciteMin, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Chambre c set c.nombreDispo = c.nombreDispo - :n where c.id = :id and c.nombreDispo >= :n")
    int retirer(@Param("id") Long id, @Param("n") int n);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Chambre c set c.nombreDispo = c.nombreDispo + :n where c.id = :id")
    int rendre(@Param("id") Long id, @Param("n") int n);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Chambre c set c.type = :type, c.capacite = :capacite, c.prix = :prix, "
            + "c.nombreDispo = c.nombreDispo + (:total - c.nombreTotal), c.nombreTotal = :total "
            + "where c.id = :id and c.nombreDispo + (:total - c.nombreTotal) >= 0")
    int remplacer(@Param("id") Long id, @Param("type") String type, @Param("capacite") int capacite,
                  @Param("prix") java.math.BigDecimal prix, @Param("total") int total);
}
