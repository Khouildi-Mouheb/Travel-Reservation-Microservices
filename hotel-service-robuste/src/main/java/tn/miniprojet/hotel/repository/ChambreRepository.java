package tn.miniprojet.hotel.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.hotel.model.Chambre;

public interface ChambreRepository extends JpaRepository<Chambre, Long> {

    @Query("select c from Chambre c where (:type = '' or c.type = :type) and c.capacite >= :capaciteMin")
    Page<Chambre> chercher(@Param("type") String type, @Param("capaciteMin") int capaciteMin, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Chambre c where c.id = :id")
    Optional<Chambre> verrouiller(@Param("id") Long id);
}
