package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.OrderLineEntity;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderLineRepository extends JpaRepository<OrderLineEntity, Long> {

    List<OrderLineEntity> findByOrderIdInOrderByIdAsc(Collection<Long> orderIds);

    /**
     * Deuda confirmada del cliente: lineas de pedidos SALE/CREDIT en estado
     * CONFIRMED o DELIVERED. Solo lectura; la usan los cobros para el saldo.
     */
    @Query("""
            select coalesce(sum(l.lineTotalBs), 0)
            from OrderLineEntity l
            where l.orderId in (
                select o.id from OrderEntity o
                where o.customerId = :customerId
                  and o.status in ('CONFIRMED', 'DELIVERED')
                  and o.type in ('SALE', 'CREDIT'))
            """)
    BigDecimal sumConfirmedDebtByCustomer(@Param("customerId") Long customerId);
}
