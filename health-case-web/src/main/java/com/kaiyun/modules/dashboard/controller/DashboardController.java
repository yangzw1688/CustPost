package com.kaiyun.modules.dashboard.controller;

import com.kaiyun.modules.auth.service.DataScope;
import com.kaiyun.common.web.Result;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import lombok.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import static com.kaiyun.modules.auth.service.AdminFeature.DASHBOARD_VIEW;
import static com.kaiyun.modules.auth.service.AdminModules.DASHBOARD;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private static final int DEFAULT_TREND_DAYS = 7;
    private static final int MAX_DAILY_POINTS = 90;
    private static final LocalDate MIN_DATE = LocalDate.of(1000, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);
    private final JdbcTemplate jdbc;
    private final AdminPermissionService permissions;

    public DashboardController(JdbcTemplate jdbc, AdminPermissionService permissions) {
        this.jdbc = jdbc;
        this.permissions = permissions;
    }

    /** 汇总案件总量、待审核、处理中、已完成及保单数量，供具备统计查看权限的管理员使用。 */
    @GetMapping("/summary")
    @RequiresFeature(DASHBOARD_VIEW)
    public Result<Summary> summary(HttpServletRequest request) {
        permissions.requireModule(request, DASHBOARD);
        Summary summary = jdbc.queryForObject(
                "SELECT COUNT(*) AS total, "
                        + "COALESCE(SUM(CASE WHEN r.status IN ('PENDING','PROCESSING') AND pr.case_id IS NULL THEN 1 ELSE 0 END),0) AS pending, "
                        + "COALESCE(SUM(CASE WHEN r.status = 'PROCESSING' THEN 1 ELSE 0 END),0) AS processing, "
                        + "COALESCE(SUM(CASE WHEN r.status = 'COMPLETED' THEN 1 ELSE 0 END),0) AS completed, "
                        + "(SELECT COUNT(*) FROM service_policy p WHERE " + DataScope.policyFilter() + ") AS policies "
                        + "FROM service_record r LEFT JOIN case_payment_review pr ON pr.case_id = r.id WHERE " + DataScope.recordFilter(),
                (row, index) -> new Summary(row.getLong("total"), row.getLong("pending"),
                        row.getLong("processing"), row.getLong("completed"), row.getLong("policies")));
        return Result.success(summary);
    }

    /** 按所选日期统计案件变化，默认最近七天，较长时段分段汇总。 */
    @GetMapping("/case-trends")
    @RequiresFeature(DASHBOARD_VIEW)
    public Result<List<CaseTrendPoint>> caseTrends(
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) {
        permissions.requireModule(request, DASHBOARD);
        if (from == null && to == null) {
            to = jdbc.queryForObject("SELECT CURRENT_DATE", (row, index) -> row.getDate(1).toLocalDate());
            from = to.minusDays(DEFAULT_TREND_DAYS - 1);
        }
        if (from == null || to == null || from.isAfter(to) || from.isBefore(MIN_DATE) || to.isAfter(MAX_DATE)) {
            throw new BusinessException(400, "请选择有效的统计起止日期");
        }
        Timestamp start = Timestamp.valueOf(from.atStartOfDay());
        Timestamp until = to.equals(MAX_DATE) ? null : Timestamp.valueOf(to.plusDays(1).atStartOfDay());

        NavigableMap<LocalDate, Long> submitted = dailyCounts("r.create_time",
                "FROM service_record r WHERE ", start, until);
        NavigableMap<LocalDate, Long> completed = dailyCounts("pr.payment_confirmed_at",
                "FROM case_payment_review pr JOIN service_record r ON r.id = pr.case_id "
                        + "WHERE r.status = 'COMPLETED' AND ", start, until);

        long days = ChronoUnit.DAYS.between(from, to) + 1;
        long daysPerPoint = days <= MAX_DAILY_POINTS ? 1 : Math.max(7, (days - 1) / MAX_DAILY_POINTS + 1);
        List<CaseTrendPoint> points = new ArrayList<>();
        for (LocalDate first = from; !first.isAfter(to); first = first.plusDays(daysPerPoint)) {
            LocalDate last = first.plusDays(daysPerPoint - 1);
            if (last.isAfter(to)) last = to;
            points.add(new CaseTrendPoint(first.toString(), last.toString(),
                    countBetween(submitted, first, last), countBetween(completed, first, last)));
        }
        return Result.success(points);
    }

    private NavigableMap<LocalDate, Long> dailyCounts(String timeColumn, String source, Timestamp from, Timestamp until) {
        String date = "DATE(" + timeColumn + ")";
        String upperBound = until == null ? "" : " AND " + timeColumn + " < ?";
        String sql = "SELECT " + date + ", COUNT(*) " + source + DataScope.recordFilter() + " AND " + timeColumn + " >= ?" + upperBound + " GROUP BY " + date;
        Object[] parameters = until == null ? new Object[]{from} : new Object[]{from, until};
        return jdbc.query(sql, rows -> {
            NavigableMap<LocalDate, Long> counts = new TreeMap<>();
            while (rows.next()) {
                counts.put(rows.getDate(1).toLocalDate(), rows.getLong(2));
            }
            return counts;
        }, parameters);
    }

    private long countBetween(NavigableMap<LocalDate, Long> counts, LocalDate first, LocalDate last) {
        return counts.subMap(first, true, last, true).values().stream().mapToLong(Long::longValue).sum();
    }

    @Value
    public static class Summary {
        long total;
        long pending;
        long processing;
        long completed;
        long policies;
    }

    @Value
    public static class CaseTrendPoint {
        String date;
        String endDate;
        long submitted;
        long completed;
    }
}
