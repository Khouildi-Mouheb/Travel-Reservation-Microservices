package tn.miniprojet.paiement.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.paiement.model.Compte;

public interface CompteRepository extends JpaRepository<Compte, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Compte c where c.numero = :numero")
    Optional<Compte> verrouiller(@Param("numero") String numero);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "insert into compte (numero, solde, version) values (:numero, :solde, 1)", nativeQuery = true)
    int inserer(@Param("numero") String numero, @Param("solde") BigDecimal solde);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Compte c set c.solde = c.solde - :montant, c.version = c.version + 1 where c.numero = :numero and c.solde >= :montant")
    int debiter(@Param("numero") String numero, @Param("montant") BigDecimal montant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Compte c set c.solde = c.solde + :montant, c.version = c.version + 1 where c.numero = :numero")
    int crediter(@Param("numero") String numero, @Param("montant") BigDecimal montant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Compte c set c.solde = :solde, c.version = c.version + 1 "
            + "where c.numero = :numero and (:version = 0 or c.version = :version)")
    int remplacerSolde(@Param("numero") String numero, @Param("solde") BigDecimal solde, @Param("version") int version);
}
