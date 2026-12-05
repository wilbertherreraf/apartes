package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.StockEntity;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockRepository extends JpaRepository<StockEntity, Long> {

    /**
     * Fila exacta por producto y ubicacion. `distributorId` nulo exige una fila
     * sin distribuidor (MAIN_STORE / IN_TRANSIT); nunca hace comodin.
     */
    @Query("""
            select s from StockEntity s
            where s.productId = :productId
              and s.locationType = :locationType
              and ((:distributorId is null and s.distributorId is null)
                   or s.distributorId = :distributorId)
            """)
    Optional<StockEntity> findRow(
            @Param("productId") Long productId,
            @Param("locationType") String locationType,
            @Param("distributorId") Long distributorId);

    boolean existsByProductIdAndLocationType(Long productId, String locationType);

    /**
     * Ajuste atomico: la condicion evita dejar existencias negativas. Devuelve 0
     * si la fila no existe o si el delta no cabe (el servicio responde 422).
     */
    @Modifying
    @Query("""
            update StockEntity s set s.quantity = s.quantity + :delta, s.updatedAt = :now
            where s.id = :id and s.quantity + :delta >= 0
            """)
    int addQuantity(
            @Param("id") Long id,
            @Param("delta") int delta,
            @Param("now") Instant now);

    /**
     * Umbral de bajo stock sin tocar `quantity`: la cantidad solo se escribe con
     * `addQuantity`, para no pisar incrementos concurrentes.
     */
    @Modifying
    @Query("""
            update StockEntity s set s.minQuantity = :minQuantity, s.updatedAt = :now
            where s.id = :id
            """)
    int updateMinQuantity(
            @Param("id") Long id,
            @Param("minQuantity") int minQuantity,
            @Param("now") Instant now);

    /** Lectura escalar del valor real post-UPDATE (evita el contexto de persistencia). */
    @Query("select s.quantity from StockEntity s where s.id = :id")
    Optional<Integer> findQuantityById(@Param("id") Long id);

    /**
     * Listado del panel: `q` y `lowStock` se resuelven en SQL. Una reserva
     * PENDING solo cuenta como activa mientras no expire; las demas solo si
     * estan CONFIRMED. `minQuantity = 0` significa "sin alerta".
     */
    @Query("""
            select s from StockEntity s
            where (:locationType is null or s.locationType = :locationType)
              and (:distributorId is null or s.distributorId = :distributorId)
              and (:q = '' or exists (
                    select p.id from MasterProductEntity p
                    where p.id = s.productId
                      and (lower(p.internalCode) like lower(concat(:q, '%'))
                        or lower(p.description) like lower(concat('%', :q, '%'))
                        or lower(coalesce(p.brand, '')) like lower(concat('%', :q, '%')))))
              and (:lowStock = false or (s.minQuantity > 0 and
                    s.quantity - coalesce((select sum(r.quantity) from ReservationEntity r
                        where r.productId = s.productId
                          and (r.status = 'CONFIRMED'
                               or (r.status = 'PENDING' and r.expiresAt > :now))), 0)
                    <= s.minQuantity))
            """)
    Page<StockEntity> search(
            @Param("q") String q,
            @Param("locationType") String locationType,
            @Param("distributorId") Long distributorId,
            @Param("lowStock") boolean lowStock,
            @Param("now") Instant now,
            Pageable pageable);

    Page<StockEntity> findByLocationTypeAndDistributorId(
            String locationType, Long distributorId, Pageable pageable);

    List<StockEntity> findByProductIdIn(Collection<Long> productIds);
}
