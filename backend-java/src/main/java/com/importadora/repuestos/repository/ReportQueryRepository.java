package com.importadora.repuestos.repository;

import com.importadora.repuestos.dto.CustomersReport;
import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.ImportsReport;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.dto.SamplesReport;
import com.importadora.repuestos.dto.StockReport;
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

    /** Reservas que retienen stock: CONFIRMED o PENDING vigente. Por producto. */
    private static final String RESERVED = """
            coalesce((select sum(r.quantity) from reservations r
                      where r.product_id = s.product_id
                        and (r.status = 'CONFIRMED'
                             or (r.status = 'PENDING' and r.expires_at > now()))), 0)
            """;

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

    public List<ReceivableRaw> receivables(String q, String zone) {
        StringBuilder sql = new StringBuilder("""
                select c.id, c.owner_name, c.phone, c.zone,
                       c.current_balance as balance_bs,
                       c.informative_credit_limit as credit_limit_bs,
                       (select max(p.payment_date) from payments p
                        where p.customer_id = c.id and p.voided = false) as last_payment_at
                from customers c
                where (? = '' or lower(c.owner_name) like lower(concat('%', ?, '%'))
                       or c.phone = ? or c.carnet = ?)
                """);
        List<Object> params = new ArrayList<>(List.of(q, q, q, q));
        if (zone != null) {
            sql.append(" and c.zone = ?");
            params.add(zone);
        }
        sql.append(" order by c.current_balance desc, c.id");
        return jdbc.query(
                sql.toString(),
                (rs, rowNum) -> new ReceivableRaw(
                        rs.getLong("id"),
                        rs.getString("owner_name"),
                        rs.getString("phone"),
                        rs.getString("zone"),
                        rs.getBigDecimal("balance_bs"),
                        rs.getBigDecimal("credit_limit_bs"),
                        instant(rs.getTimestamp("last_payment_at"))),
                params.toArray());
    }

    public List<StockReport.StockReportRow> stock(
            Boolean lowStock, String locationType, String zone) {
        StringBuilder sql = new StringBuilder("""
                select s.id, s.product_id, p.internal_code, p.description, p.brand,
                       s.location_type, s.distributor_id, rd.name as distributor_name,
                       s.quantity, s.min_quantity,
                       %s as reserved,
                       case when s.quantity > 0 then
                         (select floor(extract(epoch from (now() - max(m.created_at))) / 86400)::int
                          from inventory_movements m
                          where m.product_id = s.product_id
                            and m.location_type = s.location_type
                            and coalesce(m.distributor_id, 0) = coalesce(s.distributor_id, 0)
                            and m.movement_type = 'ENTRY')
                       end as days_in_stock,
                       case when upper(sr.cost_currency) = 'BOB' then sr.cost_original
                            else sr.cost_original * d.tasa_cambio_usd_bs end as unit_cost,
                       sr.sale_price_bs as unit_price,
                       coalesce((select sum(m.quantity) from inventory_movements m
                                 where m.product_id = s.product_id
                                   and m.movement_type = 'EXIT'
                                   and m.created_at >= now() - interval '30 days'), 0) as sold_30,
                       coalesce((select sum(m.quantity) from inventory_movements m
                                 where m.product_id = s.product_id
                                   and m.movement_type = 'EXIT'
                                   and m.created_at >= now() - interval '90 days'), 0) as sold_90
                from stock s
                join master_products p on p.id = s.product_id
                left join regional_distributors rd on rd.id = s.distributor_id
                left join supplier_references sr
                       on sr.product_id = s.product_id and sr.is_current
                left join import_documents d on d.id = sr.document_id
                where 1 = 1
                """.formatted(RESERVED));
        List<Object> params = new ArrayList<>();
        if (locationType != null) {
            sql.append(" and s.location_type = ?");
            params.add(locationType);
        }
        if (zone != null) {
            sql.append(" and s.location_type <> 'MAIN_STORE' and rd.zone = ?");
            params.add(zone);
        }
        if (Boolean.TRUE.equals(lowStock)) {
            sql.append(" and s.min_quantity > 0 and s.quantity - ")
                    .append(RESERVED)
                    .append(" <= s.min_quantity");
        }
        sql.append(" order by p.internal_code, s.location_type, s.distributor_id");
        return jdbc.query(
                sql.toString(),
                (rs, rowNum) -> {
                    int quantity = rs.getInt("quantity");
                    int reserved = rs.getInt("reserved");
                    int available = Math.max(0, quantity - reserved);
                    int minQuantity = rs.getInt("min_quantity");
                    return new StockReport.StockReportRow(
                            rs.getLong("id"),
                            rs.getLong("product_id"),
                            rs.getString("internal_code"),
                            rs.getString("description"),
                            rs.getString("brand"),
                            rs.getString("location_type"),
                            rs.getObject("distributor_id", Long.class),
                            rs.getString("distributor_name"),
                            quantity,
                            reserved,
                            available,
                            minQuantity,
                            minQuantity > 0 && available <= minQuantity,
                            rs.getObject("days_in_stock", Integer.class),
                            rs.getBigDecimal("unit_cost"),
                            rs.getBigDecimal("unit_price"),
                            rs.getInt("sold_30"),
                            rs.getInt("sold_90"));
                },
                params.toArray());
    }

    public SamplesAggregate samples(LocalDate from, LocalDate to) {
        StringBuilder sold = new StringBuilder("sm.status = 'SOLD'");
        StringBuilder returned = new StringBuilder("sm.status = 'RETURNED'");
        List<Object> soldParams = rangeParams(sold, "sm.delivered_at", from, to);
        List<Object> returnedParams = rangeParams(returned, "sm.returned_at", from, to);

        List<Object> totalsParams = new ArrayList<>();
        totalsParams.addAll(soldParams);
        totalsParams.addAll(soldParams);
        totalsParams.addAll(returnedParams);
        totalsParams.addAll(returnedParams);
        SamplesRaw totals = jdbc.queryForObject("""
                select
                    coalesce(sum(case when sm.status = 'CONSIGNMENT'
                                      then sm.quantity else 0 end), 0) as consigned_qty,
                    count(*) filter (where sm.status = 'CONSIGNMENT') as consigned_count,
                    coalesce(sum(case when %s then sm.quantity else 0 end), 0) as sold_qty,
                    count(*) filter (where %s) as sold_count,
                    coalesce(sum(case when %s then sm.quantity else 0 end), 0) as returned_qty,
                    count(*) filter (where %s) as returned_count,
                    coalesce(sum(case when sm.status = 'CONSIGNMENT'
                                      then sm.quantity * sr.sale_price_bs else 0 end), 0)
                        as consigned_value
                from samples sm
                left join supplier_references sr
                       on sr.product_id = sm.product_id and sr.is_current
                """.formatted(sold, sold, returned, returned),
                (rs, rowNum) -> new SamplesRaw(
                        rs.getLong("consigned_qty"),
                        rs.getLong("consigned_count"),
                        rs.getLong("sold_qty"),
                        rs.getLong("sold_count"),
                        rs.getLong("returned_qty"),
                        rs.getLong("returned_count"),
                        rs.getBigDecimal("consigned_value")),
                totalsParams.toArray());

        List<Object> byCustomerParams = new ArrayList<>();
        byCustomerParams.addAll(soldParams);
        byCustomerParams.addAll(returnedParams);
        List<SamplesReport.SampleCustomerRow> byCustomer = jdbc.query("""
                select c.id, c.owner_name,
                       coalesce(sum(case when sm.status = 'CONSIGNMENT'
                                         then sm.quantity else 0 end), 0) as consigned,
                       coalesce(sum(case when %s then sm.quantity else 0 end), 0) as sold,
                       coalesce(sum(case when %s then sm.quantity else 0 end), 0) as returned
                from samples sm
                join customers c on c.id = sm.customer_id
                group by c.id, c.owner_name
                order by c.owner_name, c.id
                """.formatted(sold, returned),
                (rs, rowNum) -> new SamplesReport.SampleCustomerRow(
                        rs.getLong("id"),
                        rs.getString("owner_name"),
                        rs.getLong("consigned"),
                        rs.getLong("sold"),
                        rs.getLong("returned")),
                byCustomerParams.toArray());

        StringBuilder rowsSql = new StringBuilder("""
                select sm.customer_id, c.owner_name, sm.product_id, m.internal_code,
                       sm.quantity, sm.status, sm.delivered_at
                from samples sm
                join customers c on c.id = sm.customer_id
                join master_products m on m.id = sm.product_id
                where sm.delivered_at is not null
                """);
        List<Object> rowsParams = new ArrayList<>();
        appendRange(rowsSql, rowsParams, "sm.delivered_at", from, to);
        rowsSql.append(" order by sm.delivered_at desc, sm.id desc");
        List<SamplesReport.SampleReportRow> rows = jdbc.query(
                rowsSql.toString(),
                (rs, rowNum) -> new SamplesReport.SampleReportRow(
                        rs.getLong("customer_id"),
                        rs.getString("owner_name"),
                        rs.getLong("product_id"),
                        rs.getString("internal_code"),
                        rs.getInt("quantity"),
                        rs.getString("status"),
                        instant(rs.getTimestamp("delivered_at")),
                        null),
                rowsParams.toArray());

        return new SamplesAggregate(
                totals.consignedQty(),
                totals.consignedCount(),
                totals.soldQty(),
                totals.soldCount(),
                totals.returnedQty(),
                totals.returnedCount(),
                totals.consignedValue(),
                rows,
                byCustomer);
    }

    public ImportsAggregate imports() {
        List<ImportRaw> rows = jdbc.query(
                IMPORT_ROWS_SQL + " order by d.created_at desc, d.id desc limit 50",
                (rs, rowNum) -> importRaw(rs));
        List<ImportsReport.ImportErrorCount> errorCounts = jdbc.query("""
                select code, count(*) as cnt from (
                    select jsonb_array_elements_text(sp.error_codes) as code
                    from staging_products sp
                    where sp.document_id in (
                        select id from import_documents order by created_at desc, id desc limit 50)
                ) codes
                group by code
                order by cnt desc, code
                """,
                (rs, rowNum) -> new ImportsReport.ImportErrorCount(
                        rs.getString("code"), rs.getLong("cnt")));
        ImportsReport.PriceChanges priceChanges = jdbc.queryForObject("""
                select count(*) as cnt,
                       count(*) filter (where ph.new_sale_price_bs > ph.old_sale_price_bs)
                           as increased,
                       count(*) filter (where ph.new_sale_price_bs < ph.old_sale_price_bs)
                           as decreased
                from price_history ph
                join supplier_references sr on sr.id = ph.supplier_reference_id
                where sr.document_id in (
                    select id from import_documents order by created_at desc, id desc limit 50)
                """,
                (rs, rowNum) -> new ImportsReport.PriceChanges(
                        rs.getLong("cnt"),
                        rs.getLong("increased"),
                        rs.getLong("decreased")));
        ImportRaw lastPublished = jdbc.query(
                IMPORT_ROWS_SQL + """
                         where d.status = 'PUBLISHED'
                         order by d.published_at desc nulls last, d.id desc
                         limit 1
                        """,
                (rs, rowNum) -> importRaw(rs)).stream().findFirst().orElse(null);
        return new ImportsAggregate(rows, errorCounts, priceChanges, lastPublished);
    }

    public CustomersAggregate customers(LocalDate from, LocalDate to) {
        Long newInRange = jdbc.queryForObject("""
                select count(*) from customers
                where (created_at at time zone 'UTC')::date >= ?
                  and (created_at at time zone 'UTC')::date <= ?
                """, Long.class, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to));
        List<CustomersReport.CustomerReportRow> rows = jdbc.query("""
                select c.id, c.owner_name, c.zone, c.active,
                       (select max(o.created_at) from orders o
                        where o.customer_id = c.id) as last_order_at,
                       (select count(*) from orders o
                        where o.customer_id = c.id) as orders_count,
                       coalesce((select sum(ol.line_total_bs)
                                 from orders o
                                 join order_lines ol on ol.order_id = o.id
                                 where o.customer_id = c.id
                                   and o.type in ('SALE', 'CREDIT')
                                   and exists (select 1 from custody_logs cl
                                               where cl.order_id = o.id
                                                 and cl.action = 'DELIVERY')), 0) as amount_bs,
                       c.current_balance
                from customers c
                order by c.owner_name, c.id
                """,
                (rs, rowNum) -> new CustomersReport.CustomerReportRow(
                        rs.getLong("id"),
                        rs.getString("owner_name"),
                        rs.getString("zone"),
                        rs.getBoolean("active"),
                        instant(rs.getTimestamp("last_order_at")),
                        rs.getLong("orders_count"),
                        rs.getBigDecimal("amount_bs"),
                        rs.getBigDecimal("current_balance")));
        return new CustomersAggregate(newInRange == null ? 0L : newInRange, rows);
    }

    private static final String IMPORT_ROWS_SQL = """
            select d.id, d.file_name, p.name as profile_name, d.status, d.published_at,
                   (select count(*) from staging_products sp
                    where sp.document_id = d.id) as rows_total,
                   (select count(*) from staging_products sp
                    where sp.document_id = d.id
                      and jsonb_array_length(sp.error_codes) > 0) as rows_skipped
            from import_documents d
            join import_profiles p on p.id = d.profile_id
            """;

    private static ImportRaw importRaw(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ImportRaw(
                rs.getLong("id"),
                rs.getString("file_name"),
                rs.getString("profile_name"),
                rs.getString("status"),
                instant(rs.getTimestamp("published_at")),
                rs.getLong("rows_total"),
                rs.getLong("rows_skipped"));
    }

    private static List<Object> rangeParams(
            StringBuilder condition, String column, LocalDate from, LocalDate to) {
        List<Object> params = new ArrayList<>();
        appendRange(condition, params, column, from, to);
        return params;
    }

    private static void appendRange(
            StringBuilder sql, List<Object> params, String column, LocalDate from, LocalDate to) {
        if (from != null) {
            sql.append(" and ").append(column).append(" >= ?");
            params.add(ts(from));
        }
        if (to != null) {
            sql.append(" and ").append(column).append(" < ?");
            params.add(ts(to.plusDays(1)));
        }
    }

    private static java.time.Instant instant(java.sql.Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Timestamp ts(LocalDate date) {
        return Timestamp.from(date.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    private record SalesTotals(BigDecimal amountBs, long units, long orders) {
    }

    private record ReturnTotals(BigDecimal amountBs, long orders) {
    }

    /** Cliente con saldo y ultimo pago; el servicio deriva uso y dias. */
    public record ReceivableRaw(
            Long customerId,
            String ownerName,
            String phone,
            String zone,
            BigDecimal balanceBs,
            BigDecimal creditLimitBs,
            java.time.Instant lastPaymentAt) {
    }

    /** Totales crudos de muestras; `conversionPct` y `ageDays` los deriva el servicio. */
    public record SamplesAggregate(
            long consignedQty,
            long consignedCount,
            long soldQty,
            long soldCount,
            long returnedQty,
            long returnedCount,
            BigDecimal consignedValueBs,
            List<SamplesReport.SampleReportRow> rows,
            List<SamplesReport.SampleCustomerRow> byCustomer) {
    }

    private record SamplesRaw(
            long consignedQty,
            long consignedCount,
            long soldQty,
            long soldCount,
            long returnedQty,
            long returnedCount,
            BigDecimal consignedValue) {
    }

    /** Documento crudo; el servicio calcula `rowsPublished`. */
    public record ImportRaw(
            Long documentId,
            String fileName,
            String profileName,
            String status,
            java.time.Instant publishedAt,
            long rowsTotal,
            long rowsSkipped) {
    }

    public record ImportsAggregate(
            List<ImportRaw> rows,
            List<ImportsReport.ImportErrorCount> errorCounts,
            ImportsReport.PriceChanges priceChanges,
            ImportRaw lastPublished) {
    }

    public record CustomersAggregate(long newInRange, List<CustomersReport.CustomerReportRow> rows) {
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
