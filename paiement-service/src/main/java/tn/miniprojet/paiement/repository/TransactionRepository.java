package tn.miniprojet.paiement.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.miniprojet.paiement.model.TransactionPaiement;

public interface TransactionRepository extends JpaRepository<TransactionPaiement, String> {

    Optional<TransactionPaiement> findByCleIdempotence(String cleIdempotence);

    boolean existsByCompteNumero(String compteNumero);

    @Query("select t from TransactionPaiement t where (:compte = '' or t.compteNumero = :compte) "
            + "and (:type = '' or t.type = :type) and (:statut = '' or t.statut = :statut) "
            + "and (:cle = '' or t.cleIdempotence = :cle)")
    Page<TransactionPaiement> chercher(@Param("compte") String compte, @Param("type") String type,
                                       @Param("statut") String statut, @Param("cle") String cle, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update TransactionPaiement t set t.statut = 'ANNULEE', t.majA = :maintenant "
            + "where t.id = :id and t.statut = 'REUSSIE' and t.type <> 'AJUSTEMENT'")
    int annuler(@Param("id") String id, @Param("maintenant") LocalDateTime maintenant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update TransactionPaiement t set t.soldeApres = :solde where t.id = :id")
    int majSoldeApres(@Param("id") String id, @Param("solde") BigDecimal solde);
}
