package com.importadora.repuestos.repository;

import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.SalesReport;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

/**
 * SQL de los reportes (spec 8). Se usa JdbcTemplate crudo para agregar contra
 * tablas sin entidad propia; todo el texto variable es `groupBy` ya validado por
 * el servicio y los valores viajan como parametros.
 *
 * Las fechas se interpretan en UTC (`at time zone 'UTC'`), igual que
 * `spring.jpa.properties.hibernate.jdbc.time_zone`.
 */
@Repository
public class ReportQueryRepository {

    private static final String SALE = "SALE";
    private static final String CREDIT = "CREDIT";
    private static final String SAMPLE = "SAMPLE";
    private static final String SIN_ZONA = "Sin zona";

    private final JdbcTemplate jdbc;

    public ReportQueryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DashboardSummary summary(LocalDate today) {
        Map<String, Long> pending = new LinkedHashMap<>();
        pending.put(SALE, 0L);
        pending.put(CREDIT, 0L);
        pending.put(SAMPLE, 0L);
        RowCallbackHandler pendingOrders = rs ->
                pending.put(rs.getString(1), rs.getLong(2));
        jdbc.query("""
                select type, count(*) from orders
                where status = 'PENDING'
                group by type
                """, pendingOrders);

        DashboardSummary.AmountCount pendingCredits = jdbc.queryForObject("""
                select count(*) as cnt, coalesce(sum(l.total), 0) as amount
                from credit_requests cr
                left join (select order_id, sum(line_total_bs) as total
                           from order_lines group by order_id) l on l.order_id = cr.order_id
                where cr.status = 'PENDING'
                """, (rs, rowNum) -> new DashboardSummary.AmountCount(
                        rs.getLong("cnt"), rs.getBigDecimal("amount")));

        DashboardSummary.AmountCount paymentsToday = jdbc.queryForObject("""
                select count(*) as cnt, coalesce(sum(amount_bs), 0) as amount
                from payments
                where voided = false
                  and (payment_date at time zone 'UTC')::date = ?
                """, (rs, rowNum) -> new DashboardSummary.AmountCount(
                        rs.getLong("cnt"), rs.getBigDecimal("amount")),
                java.sql.Date.valueOf(today));

        DashboardSummary.AmountCount deliveredToday = jdbc.queryForObject("""
                select count(*) as cnt, coalesce(sum(l.total), 0) as amount
                from orders o
                join (select order_id, sum(line_total_bs) as total
                      from order_lines group by order_id) l on l.order_id = o.id
                where o.type in ('SALE', 'CREDIT')
                  and exists (select 1 from custody_logs cl
                              where cl.order_id = o.id and cl.action = 'DELIVERY'
                                and (cl.logged_at at time zone 'UTC')::date = ?)
                """, (rs, rowNum) -> new DashboardSummary.AmountCount(
                        rs.getLong("cnt"), rs.getBigDecimal("amount")),
                java.sql.Date.valueOf(today));

        BigDecimal receivables = jdbc.queryForObject(
                "select coalesce(sum(current_balance), 0) from customers",
                BigDecimal.class);

        Long lowStock = jdbc.queryForObject("""
                select count(*) from stock s
                where s.min_quantity > 0
                  and s.quantity - coalesce((select sum(r.quantity) from reservations r
                        where r.product_id = s.product_id
                          and (r.status = 'CONFIRMED'
                               or (r.status = 'PENDING' and r.expires_at > now()))), 0)
                      <= s.min_quantity
                """, Long.class);

        DashboardSummary.QuantityCount staleSamples = jdbc.queryForObject("""
                select count(*) as cnt, coalesce(sum(quantity), 0) as qty
                from samples
                where status = 'CONSIGNMENT'
                  and delivered_at < now() - interval '30 days'
                """, (rs, rowNum) -> new DashboardSummary.QuantityCount(
                        rs.getLong("cnt"), rs.getLong("qty")));

        Long staging = jdbc.queryForObject(
                "select count(*) from import_documents where status = 'STAGING'",
                Long.class);

        return new DashboardSummary(
                pending,
                pendingCredits,
                paymentsToday,
                deliveredToday,
                receivables,
                lowStock == null ? 0L : lowStock,
                staleSamples,
                staging == null ? 0L : staging);
    }

    public SalesAggregate sales(
            LocalDate from,
            LocalDate to,
            String groupBy,
            Long customerId,
            Long productId,
            String zone) {
        List<Object> cteParams = new ArrayList<>();
        String cte = deliveredCte(from, to, customerId, productId, zone, cteParams);
        String productFilter = productId == null ? "" : " and ol.product_id = ?";

        List<Object> totalsParams = new ArrayList<>(cteParams);
        if (productId != null) {
            totalsParams.add(productId);
        }
        SalesTotals totals = jdbc.queryForObject(cte + """
                select coalesce(sum(ol.line_total_bs), 0) as amount,
                       coalesce(sum(ol.quantity), 0) as units,
                       count(distinct d.id) as orders
                from delivered d
                join order_lines ol on ol.order_id = d.id
                where 1 = 1
                """ + productFilter,
                (rs, rowNum) -> new SalesTotals(
                        rs.getBigDecimal("amount"),
                        rs.getLong("units"),
                        rs.getLong("orders")),
                totalsParams.toArray());

        List<Object> periodParams = new ArrayList<>(cteParams);
        if (productId != null) {
            periodParams.add(productId);
        }
        List<SalesReport.SalesPeriodRow> rows = jdbc.query(cte + """
                select %s as period,
                       coalesce(sum(ol.line_total_bs), 0) as amount,
                       coalesce(sum(ol.quantity), 0) as units,
                       count(distinct d.id) as orders
                from delivered d
                join order_lines ol on ol.order_id = d.id
                where 1 = 1
                %s
                group by 1
                order by 1
                """.formatted(periodExpression(groupBy), productFilter),
                (rs, rowNum) -> new SalesReport.SalesPeriodRow(
                        rs.getString("period"),
                        rs.getBigDecimal("amount"),
                        rs.getLong("units"),
                        rs.getLong("orders")),
                periodParams.toArray());

        List<Object> topProductParams = new ArrayList<>(cteParams);
        if (productId != null) {
            topProductParams.add(productId);
        }
        List<SalesReport.TopProductRow> topProducts = jdbc.query(cte + """
                select p.id, p.internal_code, p.description,
                       coalesce(sum(ol.quantity), 0) as units,
                       coalesce(sum(ol.line_total_bs), 0) as amount
                from delivered d
                join order_lines ol on ol.order_id = d.id
                join master_products p on p.id = ol.product_id
                where 1 = 1
                """ + productFilter + """
                group by p.id, p.internal_code, p.description
                order by amount desc
                limit 10
                """,
                (rs, rowNum) -> new SalesReport.TopProductRow(
                        rs.getLong("id"),
                        rs.getString("internal_code"),
                        rs.getString("description"),
                        rs.getLong("units"),
                        rs.getBigDecimal("amount")),
                topProductParams.toArray());

        List<Object> topCustomerParams = new ArrayList<>(cteParams);
        if (productId != null) {
            topCustomerParams.add(productId);
        }
        List<SalesReport.TopCustomerRow> topCustomers = jdbc.query(cte + """
                select c.id, c.owner_name, c.zone,
                       coalesce(sum(ol.line_total_bs), 0) as amount
                from delivered d
                join order_lines ol on ol.order_id = d.id
                join customers c on c.id = d.customer_id
                where 1 = 1
                """ + productFilter + """
                group by c.id, c.owner_name, c.zone
                order by amount desc
                limit 10
                """,
                (rs, rowNum) -> new SalesReport.TopCustomerRow(
                        rs.getLong("id"),
                        rs.getString("owner_name"),
                        rs.getString("zone"),
                        rs.getBigDecimal("amount")),
                topCustomerParams.toArray());

        List<Object> zoneParams = new ArrayList<>(cteParams);
        if (productId != null) {
            zoneParams.add(productId);
        }
        List<SalesReport.ZoneRow> byZone = jdbc.query(cte + """
                select coalesce(c.zone, '%s') as zone,
                       coalesce(sum(ol.line_total_bs), 0) as amount,
                       count(distinct d.id) as orders
                from delivered d
                join order_lines ol on ol.order_id = d.id
                join customers c on c.id = d.customer_id
                where 1 = 1
                %s
                group by 1
                order by amount desc
                """.formatted(SIN_ZONA, productFilter),
                (rs, rowNum) -> new SalesReport.ZoneRow(
                        rs.getString("zone"),
                        rs.getBigDecimal("amount"),
                        rs.getLong("orders")),
                zoneParams.toArray());

        List<Object> returnParams = new ArrayList<>();
        returnParams.add(ts(from));
        returnParams.add(ts(to));
        StringBuilder returns = new StringBuilder("""
                select coalesce(sum(ol.line_total_bs), 0) as amount,
                       count(distinct o.id) as orders
                from orders o
                join customers c on c.id = o.customer_id
                join order_lines ol on ol.order_id = o.id
                where o.type in ('SALE', 'CREDIT')
                  and exists (select 1 from custody_logs cr
                              where cr.order_id = o.id and cr.action = 'RETURN'
                                and cr.logged_at >= ? and cr.logged_at < ?)
                """);
        if (customerId != null) {
            returns.append(" and o.customer_id = ?");
            returnParams.add(customerId);
        }
        if (zone != null) {
            returns.append(" and c.zone = ?");
            returnParams.add(zone);
        }
        if (productId != null) {
            returns.append(" and ol.product_id = ?");
            returnParams.add(productId);
        }
        ReturnTotals returnTotals = jdbc.queryForObject(
                returns.toString(),
                (rs, rowNum) -> new ReturnTotals(
                        rs.getBigDecimal("amount"), rs.getLong("orders")),
                returnParams.toArray());

        return new SalesAggregate(
                totals.amountBs(),
                totals.units(),
                totals.orders(),
                returnTotals.amountBs(),
                returnTotals.orders(),
                rows,
                topProducts,
                topCustomers,
                byZone);
    }

    /**
     * Pedidos entregados en el rango y no devueltos en el mismo rango. El filtro
     * por producto exige que el pedido contenga ese producto; los montos de las
     * consultas que lo usan se restringen a su linea.
     */
    private static String deliveredCte(
            LocalDate from,
            LocalDate to,
            Long customerId,
            Long productId,
            String zone,
            List<Object> params) {
        StringBuilder sql = new StringBuilder("""
                with delivered as (
                    select o.id, o.customer_id,
                           (select min(cl.logged_at) from custody_logs cl
                            where cl.order_id = o.id and cl.action = 'DELIVERY'
                              and cl.logged_at >= ? and cl.logged_at < ?) as delivered_at
                    from orders o
                    join customers c on c.id = o.customer_id
                    where o.type in ('SALE', 'CREDIT')
                      and exists (select 1 from custody_logs cl
                                  where cl.order_id = o.id and cl.action = 'DELIVERY'
                                    and cl.logged_at >= ? and cl.logged_at < ?)
                      and not exists (select 1 from custody_logs cr
                                      where cr.order_id = o.id and cr.action = 'RETURN'
                                        and cr.logged_at >= ? and cr.logged_at < ?)
                """);
        params.add(ts(from));
        params.add(ts(to));
        params.add(ts(from));
        params.add(ts(to));
        params.add(ts(from));
        params.add(ts(to));
        if (customerId != null) {
            sql.append(" and o.customer_id = ?");
            params.add(customerId);
        }
        if (zone != null) {
            sql.append(" and c.zone = ?");
            params.add(zone);
        }
        if (productId != null) {
            sql.append("""
                      and exists (select 1 from order_lines olp
                                  where olp.order_id = o.id and olp.product_id = ?)
                    """);
            params.add(productId);
        }
        sql.append(") ");
        return sql.toString();
    }

    private static String periodExpression(String groupBy) {
        return switch (groupBy) {
            case "week" -> "to_char(date_trunc('week', d.delivered_at at time zone 'UTC'),"
                    + " 'IYYY-\"W\"IW')";
            case "month" -> "to_char(date_trunc('month', d.delivered_at at time zone 'UTC'),"
                    + " 'YYYY-MM')";
            default -> "to_char(date_trunc('day', d.delivered_at at time zone 'UTC'),"
                    + " 'YYYY-MM-DD')";
        };
    }

    private static Timestamp ts(LocalDate date) {
        return Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    private record SalesTotals(BigDecimal amountBs, long units, long orders) {
    }

    private record ReturnTotals(BigDecimal amountBs, long orders) {
    }

    /**
     * Resultado crudo del SQL de ventas. El servicio deriva ticket promedio y
     * venta neta para que las reglas vivan en un solo lugar.
     */
    public record SalesAggregate(
            BigDecimal amountBs,
            long units,
            long orders,
            BigDecimal returnsAmountBs,
            long returnsCount,
            List<SalesReport.SalesPeriodRow> rows,
            List<SalesReport.TopProductRow> topProducts,
            List<SalesReport.TopCustomerRow> topCustomers,
            List<SalesReport.ZoneRow> byZone) {
    }
}
