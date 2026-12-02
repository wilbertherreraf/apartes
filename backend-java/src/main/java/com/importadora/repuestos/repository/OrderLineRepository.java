package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.OrderLineEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderLineRepository extends JpaRepository<OrderLineEntity, Long> {

    List<OrderLineEntity> findByOrderIdInOrderByIdAsc(Collection<Long> orderIds);
}
