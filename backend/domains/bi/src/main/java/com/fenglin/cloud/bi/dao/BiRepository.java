package com.fenglin.cloud.bi.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.bi.dto.BiDtos.Asset;
import com.fenglin.cloud.bi.dto.BiDtos.Dashboard;
import com.fenglin.cloud.bi.dto.BiDtos.DashboardVersion;
import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetField;
import com.fenglin.cloud.bi.dto.BiDtos.GlossaryTerm;
import com.fenglin.cloud.bi.dto.BiDtos.Lineage;
import com.fenglin.cloud.bi.dto.BiDtos.Metric;
import com.fenglin.cloud.bi.dto.BiDtos.MetricVersion;
import com.fenglin.cloud.bi.dto.BiDtos.QualityCheck;
import com.fenglin.cloud.bi.dto.BiDtos.QualityRule;
import com.fenglin.cloud.bi.dto.BiDtos.QuerySpec;
import com.fenglin.cloud.bi.dto.BiDtos.Report;
import com.fenglin.cloud.bi.dto.BiDtos.ReportRun;
import com.fenglin.cloud.bi.dto.BiDtos.Schedule;
import com.fenglin.cloud.bi.dto.BiDtos.SemanticModel;
import com.fenglin.cloud.bi.dto.BiDtos.Widget;
import com.fenglin.cloud.bi.service.BiSupport;

/**
 * 数据域数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 * JSON 列在此层完成序列化/反序列化，服务层只处理 DTO。
 */
@Repository
public class BiRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public BiRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- 数据集

    /**
     * 查询相关数据，入参依次为租户标识、检索关键字。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Dataset> findDatasets(String tenantId, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = datasetWhere(tenantId, keyword, params);
        return jdbc.query("SELECT id, tenant_id, code, name, source_domain, description, sync_mode, sync_owner, "
                + "last_synced_at, row_count, status, owner_id, owner_name, created_by, created_at, "
                + "updated_at FROM bi_dataset" + where + " ORDER BY code",
                (rs, i) -> mapDataset(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<Dataset> findDataset(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, code, name, source_domain, description, sync_mode, sync_owner, "
                + "last_synced_at, row_count, status, owner_id, owner_name, created_by, created_at, "
                + "updated_at FROM bi_dataset WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapDataset(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<Dataset> findDatasetByCode(String tenantId, String code) {
        return jdbc.query("SELECT id, tenant_id, code, name, source_domain, description, sync_mode, sync_owner, "
                + "last_synced_at, row_count, status, owner_id, owner_name, created_by, created_at, "
                + "updated_at FROM bi_dataset WHERE tenant_id = ? AND code = ?",
                (rs, i) -> mapDataset(rs), tenantId, code).stream().findFirst();
    }

    private String datasetWhere(String tenantId, String keyword, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(source_domain) LIKE ? OR LOWER(COALESCE(description, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、datasetId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param datasetId datasetId 入参
     *
     * @return 相关数据
     */
    public List<DatasetField> findFields(String tenantId, String datasetId) {
        return jdbc.query("""
                        SELECT id, tenant_id, dataset_id, field_code, name, role, data_type, semantic_type, unit,
                               sort_order, description, created_at FROM bi_dataset_field
                        WHERE tenant_id = ? AND dataset_id = ?
                        ORDER BY sort_order, field_code
                        """,
                (rs, i) -> mapField(rs), tenantId, datasetId);
    }

    /**
     * 查询JSON，入参依次为租户标识、datasetId 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param datasetId datasetId 入参
     *
     * @param limit limit 入参
     *
     * @return JSON
     */
    public List<String> findRowJson(String tenantId, String datasetId, int limit) {
        return jdbc.query("""
                        SELECT row_json FROM bi_dataset_row
                        WHERE tenant_id = ? AND dataset_id = ?
                        ORDER BY row_no LIMIT ?
                        """,
                (rs, i) -> rs.getString("row_json"), tenantId, datasetId, limit);
    }

    /**
     * 处理相关数据，入参依次为租户标识、datasetId 入参、rowCount 入参。
     *
     * @param tenantId 租户标识
     *
     * @param datasetId datasetId 入参
     *
     * @param rowCount rowCount 入参
     */
    public void touchDataset(String tenantId, String datasetId, int rowCount) {
        jdbc.update("""
                UPDATE bi_dataset SET row_count = ?, last_synced_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, rowCount, Timestamp.from(Instant.now()), Timestamp.from(Instant.now()),
                tenantId, datasetId);
    }

    // ---------------------------------------------------------------- 语义层

    /**
     * 查询相关数据，入参依次为租户标识、datasetId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param datasetId datasetId 入参
     *
     * @return 相关数据
     */
    public Optional<SemanticModel> findSemantic(String tenantId, String datasetId) {
        return jdbc.query("""
                        SELECT id, tenant_id, dataset_id, name, description, status, dimensions_json, measures_json,
                               relationships_json, version, updated_by, created_at,
                               updated_at FROM bi_semantic_model WHERE tenant_id = ? AND dataset_id = ?
                        """,
                (rs, i) -> mapSemantic(rs), tenantId, datasetId).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为租户标识、datasetId 入参、模型。
     *
     * @param tenantId 租户标识
     *
     * @param datasetId datasetId 入参
     *
     * @param model 模型
     */
    public void insertSemantic(String tenantId, String datasetId, SemanticModel model) {
        jdbc.update("""
                        INSERT INTO bi_semantic_model (id, tenant_id, dataset_id, name, description,
                            status, dimensions_json, measures_json, relationships_json, version,
                            updated_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                model.id(), tenantId, datasetId, model.name(), model.description(),
                model.status(), json(model.dimensions()), json(model.measures()),
                json(model.relationships()), model.version(), BiSupport.operatorId(),
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    /**
     * 更新相关数据，入参依次为租户标识、datasetId 入参、模型。
     *
     * @param tenantId 租户标识
     *
     * @param datasetId datasetId 入参
     *
     * @param model 模型
     */
    public void updateSemantic(String tenantId, String datasetId, SemanticModel model) {
        jdbc.update("""
                        UPDATE bi_semantic_model SET name = ?, description = ?, status = ?,
                            dimensions_json = ?, measures_json = ?, relationships_json = ?,
                            version = ?, updated_by = ?, updated_at = ?
                        WHERE tenant_id = ? AND dataset_id = ?
                        """,
                model.name(), model.description(), model.status(), json(model.dimensions()),
                json(model.measures()), json(model.relationships()), model.version(),
                BiSupport.operatorId(), Timestamp.from(Instant.now()), tenantId, datasetId);
    }

    // ---------------------------------------------------------------- 报表

    public List<Report> findReports(String tenantId, String keyword, String status, int limit,
                                    int offset) {
        List<Object> params = new ArrayList<>();
        String where = reportWhere(tenantId, keyword, status, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("""
                        SELECT r.*, d.code AS dataset_code FROM bi_report r
                        LEFT JOIN bi_dataset d ON d.tenant_id = r.tenant_id AND d.id = r.dataset_id
                        """ + where + " ORDER BY r.updated_at DESC, r.code LIMIT ? OFFSET ?",
                (rs, i) -> mapReport(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、检索关键字、状态。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int countReports(String tenantId, String keyword, String status) {
        List<Object> params = new ArrayList<>();
        String where = reportWhere(tenantId, keyword, status, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM bi_report r" + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String reportWhere(String tenantId, String keyword, String status,
                               List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        params.add(tenantId);
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND r.status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(r.code) LIKE ? OR LOWER(r.name) LIKE ?"
                    + " OR LOWER(COALESCE(r.description, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<Report> findReport(String tenantId, String id) {
        return jdbc.query("""
                        SELECT r.*, d.code AS dataset_code FROM bi_report r
                        LEFT JOIN bi_dataset d ON d.tenant_id = r.tenant_id AND d.id = r.dataset_id
                        WHERE r.tenant_id = ? AND r.id = ?
                        """, (rs, i) -> mapReport(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<Report> findReportByCode(String tenantId, String code) {
        return jdbc.query("""
                        SELECT r.*, d.code AS dataset_code FROM bi_report r
                        LEFT JOIN bi_dataset d ON d.tenant_id = r.tenant_id AND d.id = r.dataset_id
                        WHERE r.tenant_id = ? AND r.code = ?
                        """, (rs, i) -> mapReport(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为租户标识、report 入参。
     *
     * @param tenantId 租户标识
     *
     * @param report report 入参
     */
    public void insertReport(String tenantId, Report report) {
        jdbc.update("""
                        INSERT INTO bi_report (id, tenant_id, code, name, dataset_id,
                            semantic_model_id, description, definition_json, status, tags, version,
                            owner_id, owner_name, created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                report.id(), tenantId, report.code(), report.name(),
                report.datasetId(), report.semanticModelId(), report.description(),
                jsonSpec(report.definition()), report.status(), BiSupport.joinCsv(report.tags()),
                report.version(), report.ownerId(), report.ownerName(), report.createdBy(),
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    /**
     * 更新相关数据，入参依次为租户标识、report 入参。
     *
     * @param tenantId 租户标识
     *
     * @param report report 入参
     */
    public void updateReport(String tenantId, Report report) {
        jdbc.update("""
                        UPDATE bi_report SET name = ?, dataset_id = ?, semantic_model_id = ?,
                            description = ?, definition_json = ?, status = ?, tags = ?, version = ?,
                            owner_id = ?, owner_name = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                report.name(), report.datasetId(), report.semanticModelId(),
                report.description(), jsonSpec(report.definition()), report.status(),
                BiSupport.joinCsv(report.tags()), report.version(), report.ownerId(),
                report.ownerName(), Timestamp.from(Instant.now()), tenantId, report.id());
    }

    /**
     * 写入相关数据，入参依次为租户标识、run 入参。
     *
     * @param tenantId 租户标识
     *
     * @param run run 入参
     */
    public void insertRun(String tenantId, ReportRun run) {
        jdbc.update("""
                        INSERT INTO bi_report_run (id, tenant_id, report_id, schedule_id, run_no,
                            trigger_type, format, status, row_count, column_count, generated_by,
                            generated_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                run.id(), tenantId, run.reportId(), run.scheduleId(), run.runNo(),
                run.triggerType(), run.format(), run.status(), run.rowCount(), run.columnCount(),
                run.generatedBy(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、reportId 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param reportId reportId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<ReportRun> findRuns(String tenantId, String reportId, int limit) {
        return jdbc.query("""
                        SELECT id, tenant_id, report_id, schedule_id, run_no, trigger_type, format, status,
                               row_count, column_count, generated_by, generated_at, created_at FROM bi_report_run
                        WHERE tenant_id = ? AND report_id = ?
                        ORDER BY generated_at DESC LIMIT ?
                        """,
                (rs, i) -> mapRun(rs), tenantId, reportId, limit);
    }

    /**
     * 写入排班，入参依次为租户标识、排班。
     *
     * @param tenantId 租户标识
     *
     * @param schedule 排班
     */
    public void insertSchedule(String tenantId, Schedule schedule) {
        jdbc.update("""
                        INSERT INTO bi_report_schedule (id, tenant_id, report_id, name, frequency,
                            cron, format, recipients, status, next_run_at, last_run_at,
                            last_run_status, created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                schedule.id(), tenantId, schedule.reportId(), schedule.name(),
                schedule.frequency(), schedule.cron(), schedule.format(),
                BiSupport.joinCsv(schedule.recipients()), schedule.status(),
                timestamp(schedule.nextRunAt()), timestamp(schedule.lastRunAt()),
                schedule.lastRunStatus(), BiSupport.operatorId(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()));
    }

    /**
     * 查询排班，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 排班
     */
    public Optional<Schedule> findSchedule(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, report_id, name, frequency, cron, format, recipients, status, "
                + "next_run_at, last_run_at, last_run_status, created_by, created_at, "
                + "updated_at FROM bi_report_schedule WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapSchedule(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、reportId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    public List<Schedule> findSchedulesByReport(String tenantId, String reportId) {
        return jdbc.query("""
                        SELECT id, tenant_id, report_id, name, frequency, cron, format, recipients, status,
                               next_run_at, last_run_at, last_run_status, created_by, created_at,
                               updated_at FROM bi_report_schedule
                        WHERE tenant_id = ? AND report_id = ? ORDER BY created_at DESC
                        """,
                (rs, i) -> mapSchedule(rs), tenantId, reportId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<Schedule> findSchedules(String tenantId, int limit) {
        return jdbc.query("""
                        SELECT id, tenant_id, report_id, name, frequency, cron, format, recipients, status,
                               next_run_at, last_run_at, last_run_status, created_by, created_at,
                               updated_at FROM bi_report_schedule WHERE tenant_id = ?
                        ORDER BY next_run_at, id LIMIT ?
                        """,
                (rs, i) -> mapSchedule(rs), tenantId, limit);
    }

    public void updateScheduleRun(String tenantId, String id, String status, String lastStatus,
                                  Instant lastRunAt, Instant nextRunAt) {
        jdbc.update("""
                        UPDATE bi_report_schedule SET status = ?, last_run_status = ?,
                            last_run_at = ?, next_run_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                status, lastStatus, Timestamp.from(lastRunAt), Timestamp.from(nextRunAt),
                Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 取消排班，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     */
    public void cancelSchedule(String tenantId, String id) {
        jdbc.update("""
                        UPDATE bi_report_schedule SET status = 'CANCELLED', updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- 驾驶舱

    /**
     * 查询相关数据，入参依次为租户标识、检索关键字、状态。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Dashboard> findDashboards(String tenantId, String keyword, String status) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(COALESCE(description, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        where.append(" ORDER BY updated_at DESC, code");
        return jdbc.query("SELECT id, tenant_id, code, name, description, status, layout_json, filters_json, "
                + "refresh_interval_sec, version, owner_id, owner_name, last_refreshed_at, published_at, "
                + "published_by, created_by, created_at, updated_at FROM bi_dashboard" + where,
                (rs, i) -> mapDashboard(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<Dashboard> findDashboard(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, code, name, description, status, layout_json, filters_json, "
                + "refresh_interval_sec, version, owner_id, owner_name, last_refreshed_at, published_at, "
                + "published_by, created_by, created_at, updated_at FROM bi_dashboard WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapDashboard(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<Dashboard> findDashboardByCode(String tenantId, String code) {
        return jdbc.query("SELECT id, tenant_id, code, name, description, status, layout_json, filters_json, "
                + "refresh_interval_sec, version, owner_id, owner_name, last_refreshed_at, published_at, "
                + "published_by, created_by, created_at, "
                + "updated_at FROM bi_dashboard WHERE tenant_id = ? AND code = ?",
                (rs, i) -> mapDashboard(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为租户标识、dashboard 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dashboard dashboard 入参
     */
    public void insertDashboard(String tenantId, Dashboard dashboard) {
        jdbc.update("""
                        INSERT INTO bi_dashboard (id, tenant_id, code, name, description, status,
                            layout_json, filters_json, refresh_interval_sec, version, owner_id,
                            owner_name, last_refreshed_at, published_at, published_by, created_by,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                dashboard.id(), tenantId, dashboard.code(), dashboard.name(),
                dashboard.description(), dashboard.status(), json(dashboard.layout()),
                json(dashboard.filters()), dashboard.refreshIntervalSec(), dashboard.version(),
                dashboard.ownerId(), dashboard.ownerName(), timestamp(dashboard.lastRefreshedAt()),
                timestamp(dashboard.publishedAt()), dashboard.publishedBy(),
                BiSupport.operatorId(),
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    /**
     * 更新相关数据，入参依次为租户标识、dashboard 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dashboard dashboard 入参
     */
    public void updateDashboard(String tenantId, Dashboard dashboard) {
        jdbc.update("""
                        UPDATE bi_dashboard SET name = ?, description = ?, status = ?,
                            layout_json = ?, filters_json = ?, refresh_interval_sec = ?,
                            version = ?, owner_id = ?, owner_name = ?, published_at = ?,
                            published_by = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                dashboard.name(), dashboard.description(), dashboard.status(),
                json(dashboard.layout()), json(dashboard.filters()),
                dashboard.refreshIntervalSec(), dashboard.version(), dashboard.ownerId(),
                dashboard.ownerName(), timestamp(dashboard.publishedAt()),
                dashboard.publishedBy(), Timestamp.from(Instant.now()), tenantId,
                dashboard.id());
    }

    /**
     * 更新相关数据，入参依次为租户标识、主键、refreshedAt 入参。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param refreshedAt refreshedAt 入参
     */
    public void updateDashboardRefresh(String tenantId, String id, Instant refreshedAt) {
        jdbc.update("""
                        UPDATE bi_dashboard SET last_refreshed_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                Timestamp.from(refreshedAt), Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 查询相关数据，入参依次为租户标识、dashboardId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    public List<Widget> findWidgets(String tenantId, String dashboardId) {
        return jdbc.query("""
                        SELECT w.*, d.code AS dataset_code
                        FROM bi_dashboard_widget w
                        LEFT JOIN bi_dataset d ON d.tenant_id = w.tenant_id AND d.id = w.dataset_id
                        WHERE w.tenant_id = ? AND w.dashboard_id = ?
                        ORDER BY w.sort_order, w.widget_code
                        """,
                (rs, i) -> mapWidget(rs), tenantId, dashboardId);
    }

    /**
     * 删除相关数据，入参依次为租户标识、dashboardId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dashboardId dashboardId 入参
     */
    public void deleteWidgets(String tenantId, String dashboardId) {
        jdbc.update("DELETE FROM bi_dashboard_widget WHERE tenant_id = ? AND dashboard_id = ?",
                tenantId, dashboardId);
    }

    /**
     * 写入相关数据，入参依次为租户标识、dashboardId 入参、widget 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dashboardId dashboardId 入参
     *
     * @param widget widget 入参
     */
    public void insertWidget(String tenantId, String dashboardId, Widget widget) {
        jdbc.update("""
                        INSERT INTO bi_dashboard_widget (id, tenant_id, dashboard_id, widget_code,
                            title, widget_type, dataset_id, dimension_code, measure_code, aggregation,
                            unit, layout_x, layout_y, layout_w, layout_h, config_json, drill_json,
                            sort_order, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                widget.id(), tenantId, dashboardId, widget.code(), widget.title(),
                widget.type(), widget.datasetId(), widget.dimension(), widget.measure(),
                widget.aggregation(), widget.unit(), widget.x(), widget.y(), widget.w(),
                widget.h(), json(widget.config()), json(widget.drill()), widget.sortOrder(),
                Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    /**
     * 写入相关数据，入参依次为租户标识、版本号。
     *
     * @param tenantId 租户标识
     *
     * @param version 版本号
     */
    public void insertDashboardVersion(String tenantId, DashboardVersion version) {
        jdbc.update("""
                        INSERT INTO bi_dashboard_version (id, tenant_id, dashboard_id, version_no,
                            snapshot_json, change_note, published_by, published_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                version.id(), tenantId, version.dashboardId(), version.versionNo(),
                json(version.snapshot()), version.changeNote(), version.publishedBy(),
                Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、dashboardId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param dashboardId dashboardId 入参
     *
     * @return 相关数据
     */
    public List<DashboardVersion> findDashboardVersions(String tenantId, String dashboardId) {
        return jdbc.query("""
                        SELECT id, tenant_id, dashboard_id, version_no, snapshot_json, change_note, published_by,
                               published_at FROM bi_dashboard_version
                        WHERE tenant_id = ? AND dashboard_id = ?
                        ORDER BY version_no DESC
                        """,
                (rs, i) -> new DashboardVersion(rs.getString("id"),
                        rs.getString("dashboard_id"), rs.getInt("version_no"),
                        readTree(rs.getString("snapshot_json")), rs.getString("change_note"),
                        rs.getString("published_by"), BiSupport.iso(rs.getTimestamp("published_at"))),
                tenantId, dashboardId);
    }

    // ---------------------------------------------------------------- 指标

    public List<Metric> findMetrics(String tenantId, String keyword, String domain, String status,
                                    int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = metricWhere(tenantId, keyword, domain, status, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT id, tenant_id, code, name, domain, metric_type, formula, caliber, unit, "
                + "source_dataset_id, dimensions_json, status, version, owner_id, owner_name, description, "
                + "created_by, created_at, updated_at FROM bi_metric" + where
                        + " ORDER BY domain, code LIMIT ? OFFSET ?",
                (rs, i) -> mapMetric(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、检索关键字、领域、状态。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @param domain 领域
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int countMetrics(String tenantId, String keyword, String domain, String status) {
        List<Object> params = new ArrayList<>();
        String where = metricWhere(tenantId, keyword, domain, status, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM bi_metric" + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String metricWhere(String tenantId, String keyword, String domain, String status,
                               List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (domain != null && !domain.isBlank()) {
            where.append(" AND domain = ?");
            params.add(domain.trim().toUpperCase());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND status = ?");
            params.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(COALESCE(description, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<Metric> findMetric(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, code, name, domain, metric_type, formula, caliber, unit, "
                + "source_dataset_id, dimensions_json, status, version, owner_id, owner_name, description, "
                + "created_by, created_at, updated_at FROM bi_metric WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapMetric(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<Metric> findMetricByCode(String tenantId, String code) {
        return jdbc.query("SELECT id, tenant_id, code, name, domain, metric_type, formula, caliber, unit, "
                + "source_dataset_id, dimensions_json, status, version, owner_id, owner_name, description, "
                + "created_by, created_at, updated_at FROM bi_metric WHERE tenant_id = ? AND code = ?",
                (rs, i) -> mapMetric(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为租户标识、metric 入参。
     *
     * @param tenantId 租户标识
     *
     * @param metric metric 入参
     */
    public void insertMetric(String tenantId, Metric metric) {
        jdbc.update("""
                        INSERT INTO bi_metric (id, tenant_id, code, name, domain, metric_type,
                            formula, caliber, unit, source_dataset_id, dimensions_json, status,
                            version, owner_id, owner_name, description, created_by, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                metric.id(), tenantId, metric.code(), metric.name(), metric.domain(),
                metric.type(), metric.formula(), metric.caliber(), metric.unit(),
                metric.sourceDatasetId(), jsonList(metric.dimensions()), metric.status(),
                metric.version(), metric.ownerId(), metric.ownerName(), metric.description(),
                metric.ownerId(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    /**
     * 更新相关数据，入参依次为租户标识、metric 入参。
     *
     * @param tenantId 租户标识
     *
     * @param metric metric 入参
     */
    public void updateMetric(String tenantId, Metric metric) {
        jdbc.update("""
                        UPDATE bi_metric SET name = ?, domain = ?, metric_type = ?, formula = ?,
                            caliber = ?, unit = ?, source_dataset_id = ?, dimensions_json = ?,
                            status = ?, version = ?, owner_id = ?, owner_name = ?,
                            description = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                metric.name(), metric.domain(), metric.type(), metric.formula(), metric.caliber(),
                metric.unit(), metric.sourceDatasetId(), jsonList(metric.dimensions()),
                metric.status(), metric.version(), metric.ownerId(), metric.ownerName(),
                metric.description(), Timestamp.from(Instant.now()), tenantId, metric.id());
    }

    /**
     * 查询相关数据，入参依次为租户标识、metricId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    public List<MetricVersion> findMetricVersions(String tenantId, String metricId) {
        return jdbc.query("""
                        SELECT id, tenant_id, metric_id, version_no, formula, caliber, change_note, changed_by,
                               changed_at FROM bi_metric_version
                        WHERE tenant_id = ? AND metric_id = ? ORDER BY version_no DESC
                        """,
                (rs, i) -> new MetricVersion(rs.getString("id"),
                        String.valueOf(rs.getInt("version_no")), rs.getString("formula"),
                        rs.getString("caliber"), rs.getString("change_note"),
                        rs.getString("changed_by"), BiSupport.iso(rs.getTimestamp("changed_at"))),
                tenantId, metricId);
    }

    public void insertMetricVersion(String tenantId, String metricId, int versionNo, String formula,
                                    String caliber, String changeNote, String changedBy) {
        jdbc.update("""
                        INSERT INTO bi_metric_version (id, tenant_id, metric_id, version_no, formula,
                            caliber, change_note, changed_by, changed_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                BiSupport.id("mtcv"), tenantId, metricId, versionNo, formula, caliber, changeNote,
                changedBy, Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、metricId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param metricId metricId 入参
     *
     * @return 相关数据
     */
    public List<Lineage> findLineage(String tenantId, String metricId) {
        return jdbc.query("""
                        SELECT id, tenant_id, metric_id, upstream_type, upstream_id, upstream_name, relation_type,
                               created_at FROM bi_metric_lineage
                        WHERE tenant_id = ? AND metric_id = ? ORDER BY upstream_type, upstream_name
                        """,
                (rs, i) -> new Lineage(rs.getString("id"), rs.getString("upstream_type"),
                        rs.getString("upstream_id"), rs.getString("upstream_name"),
                        rs.getString("relation_type")),
                tenantId, metricId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、metricId 入参、类型、upstreamId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param metricId metricId 入参
     *
     * @param type 类型
     *
     * @param upstreamId upstreamId 入参
     *
     * @return 相关数据
     */
    public boolean lineageExists(String tenantId, String metricId, String type, String upstreamId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM bi_metric_lineage
                WHERE tenant_id = ? AND metric_id = ? AND upstream_type = ? AND upstream_id = ?
                """, Integer.class, tenantId, metricId, type, upstreamId);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为租户标识、metricId 入参、lineage 入参。
     *
     * @param tenantId 租户标识
     *
     * @param metricId metricId 入参
     *
     * @param lineage lineage 入参
     */
    public void insertLineage(String tenantId, String metricId, Lineage lineage) {
        jdbc.update("""
                        INSERT INTO bi_metric_lineage (id, tenant_id, metric_id, upstream_type,
                            upstream_id, upstream_name, relation_type, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                lineage.id(), tenantId, metricId, lineage.upstreamType(), lineage.upstreamId(),
                lineage.upstreamName(), lineage.relationType(), Timestamp.from(Instant.now()));
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<Metric> findMetricByCodeAny(String tenantId, String code) {
        return findMetricByCode(tenantId, code);
    }

    // ---------------------------------------------------------------- 数据资产

    /**
     * 查询相关数据，入参依次为租户标识、检索关键字、领域、assetType 入参。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @param domain 领域
     *
     * @param assetType assetType 入参
     *
     * @return 相关数据
     */
    public List<Asset> findAssets(String tenantId, String keyword, String domain, String assetType) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (domain != null && !domain.isBlank()) {
            where.append(" AND domain = ?");
            params.add(domain.trim().toUpperCase());
        }
        if (assetType != null && !assetType.isBlank()) {
            where.append(" AND asset_type = ?");
            params.add(assetType.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(COALESCE(table_name, '')) LIKE ?"
                    + " OR LOWER(COALESCE(field_name, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        where.append(" ORDER BY domain, asset_type, code");
        return jdbc.query("SELECT id, tenant_id, code, name, asset_type, domain, source_system, table_name, "
                + "field_name, data_type, description, owner_id, owner_name, sensitivity, status, row_count, "
                + "last_synced_at, created_at, updated_at FROM bi_data_asset" + where, (rs, i) -> mapAsset(rs),
                params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<Asset> findAsset(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, code, name, asset_type, domain, source_system, table_name, "
                + "field_name, data_type, description, owner_id, owner_name, sensitivity, status, row_count, "
                + "last_synced_at, created_at, updated_at FROM bi_data_asset WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapAsset(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<Asset> findAssetByCode(String tenantId, String code) {
        return jdbc.query("SELECT id, tenant_id, code, name, asset_type, domain, source_system, table_name, "
                + "field_name, data_type, description, owner_id, owner_name, sensitivity, status, row_count, "
                + "last_synced_at, created_at, updated_at FROM bi_data_asset WHERE tenant_id = ? AND code = ?",
                (rs, i) -> mapAsset(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、assetId 入参、状态。
     *
     * @param tenantId 租户标识
     *
     * @param assetId assetId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<QualityRule> findQualityRules(String tenantId, String assetId, String status) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        params.add(tenantId);
        if (assetId != null && !assetId.isBlank()) {
            where.append(" AND r.asset_id = ?");
            params.add(assetId.trim());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND r.status = ?");
            params.add(status.trim().toUpperCase());
        }
        where.append(" ORDER BY r.code");
        return jdbc.query("""
                        SELECT r.*, a.name AS asset_name, d.code AS dataset_code
                        FROM bi_quality_rule r
                        LEFT JOIN bi_data_asset a ON a.tenant_id = r.tenant_id AND a.id = r.asset_id
                        LEFT JOIN bi_dataset d ON d.tenant_id = r.tenant_id AND d.id = r.dataset_id
                        """ + where, (rs, i) -> mapQualityRule(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<QualityRule> findQualityRule(String tenantId, String id) {
        return jdbc.query("""
                        SELECT r.*, a.name AS asset_name, d.code AS dataset_code
                        FROM bi_quality_rule r
                        LEFT JOIN bi_data_asset a ON a.tenant_id = r.tenant_id AND a.id = r.asset_id
                        LEFT JOIN bi_dataset d ON d.tenant_id = r.tenant_id AND d.id = r.dataset_id
                        WHERE r.tenant_id = ? AND r.id = ?
                        """, (rs, i) -> mapQualityRule(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<QualityRule> findQualityRuleByCode(String tenantId, String code) {
        return jdbc.query("""
                        SELECT r.*, a.name AS asset_name, d.code AS dataset_code
                        FROM bi_quality_rule r
                        LEFT JOIN bi_data_asset a ON a.tenant_id = r.tenant_id AND a.id = r.asset_id
                        LEFT JOIN bi_dataset d ON d.tenant_id = r.tenant_id AND d.id = r.dataset_id
                        WHERE r.tenant_id = ? AND r.code = ?
                        """, (rs, i) -> mapQualityRule(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为租户标识、rule 入参。
     *
     * @param tenantId 租户标识
     *
     * @param rule rule 入参
     */
    public void insertQualityRule(String tenantId, QualityRule rule) {
        jdbc.update("""
                        INSERT INTO bi_quality_rule (id, tenant_id, asset_id, dataset_id, code, name,
                            rule_type, field_code, expression, threshold, severity, status,
                            last_result, last_checked_at, fail_count, created_by, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                rule.id(), tenantId, rule.assetId(), rule.datasetId(), rule.code(),
                rule.name(), rule.ruleType(), rule.fieldCode(), rule.expression(),
                rule.threshold(), rule.severity(), rule.status(), rule.lastResult(), null,
                rule.failCount(), BiSupport.operatorId(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()));
    }

    public void updateQualityResult(String tenantId, String id, String result, Instant checkedAt,
                                    int failCount) {
        jdbc.update("""
                        UPDATE bi_quality_rule SET last_result = ?, last_checked_at = ?,
                            fail_count = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                result, Timestamp.from(checkedAt), failCount, Timestamp.from(Instant.now()),
                tenantId, id);
    }

    /**
     * 写入相关数据，入参依次为租户标识、check 入参。
     *
     * @param tenantId 租户标识
     *
     * @param check check 入参
     */
    public void insertQualityCheck(String tenantId, QualityCheck check) {
        jdbc.update("""
                        INSERT INTO bi_quality_check (id, tenant_id, rule_id, result, total_rows,
                            failed_rows, message, checked_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                check.id(), tenantId, check.ruleId(), check.result(), check.totalRows(),
                check.failedRows(), check.message(), timestamp(check.checkedAt()),
                Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、ruleId 入参、limit 入参。
     *
     * @param tenantId 租户标识
     *
     * @param ruleId ruleId 入参
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public List<QualityCheck> findQualityChecks(String tenantId, String ruleId, int limit) {
        return jdbc.query("""
                        SELECT id, tenant_id, rule_id, result, total_rows, failed_rows, message, checked_at,
                               created_at FROM bi_quality_check
                        WHERE tenant_id = ? AND rule_id = ?
                        ORDER BY checked_at DESC LIMIT ?
                        """,
                (rs, i) -> new QualityCheck(rs.getString("id"), rs.getString("rule_id"),
                        rs.getString("result"), rs.getInt("total_rows"),
                        rs.getInt("failed_rows"), rs.getString("message"),
                        BiSupport.iso(rs.getTimestamp("checked_at"))),
                tenantId, ruleId, limit);
    }

    // ---------------------------------------------------------------- 术语表

    /**
     * 查询相关数据，入参依次为租户标识、检索关键字、领域。
     *
     * @param tenantId 租户标识
     *
     * @param keyword 检索关键字
     *
     * @param domain 领域
     *
     * @return 相关数据
     */
    public List<GlossaryTerm> findGlossary(String tenantId, String keyword, String domain) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (domain != null && !domain.isBlank()) {
            where.append(" AND domain = ?");
            params.add(domain.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(term) LIKE ?"
                    + " OR LOWER(definition) LIKE ? OR LOWER(COALESCE(synonyms, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        where.append(" ORDER BY domain, term");
        return jdbc.query("SELECT id, tenant_id, code, term, definition, domain, synonyms, related_metric_code, "
                + "owner_name, status, created_at, updated_at FROM bi_glossary_term" + where,
                (rs, i) -> mapGlossary(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<GlossaryTerm> findGlossaryTerm(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, code, term, definition, domain, synonyms, related_metric_code, "
                + "owner_name, status, created_at, updated_at FROM bi_glossary_term WHERE tenant_id = ? AND id = ?",
                (rs, i) -> mapGlossary(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<GlossaryTerm> findGlossaryByCode(String tenantId, String code) {
        return jdbc.query("SELECT id, tenant_id, code, term, definition, domain, synonyms, related_metric_code, "
                + "owner_name, status, created_at, updated_at FROM bi_glossary_term WHERE tenant_id = ? AND code = ?",
                (rs, i) -> mapGlossary(rs), tenantId, code).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为租户标识、term 入参。
     *
     * @param tenantId 租户标识
     *
     * @param term term 入参
     */
    public void insertGlossary(String tenantId, GlossaryTerm term) {
        jdbc.update("""
                        INSERT INTO bi_glossary_term (id, tenant_id, code, term, definition, domain,
                            synonyms, related_metric_code, owner_name, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                term.id(), tenantId, term.code(), term.term(), term.definition(), term.domain(),
                BiSupport.joinCsv(term.synonyms()), term.relatedMetricCode(), term.ownerName(),
                term.status(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    // ---------------------------------------------------------------- 事件投影

    /**
     * 处理投影，入参依次为事件。
     *
     * @param eventId 事件
     *
     * @return 投影
     */
    public boolean projectionExists(String eventId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bi_metric_projection WHERE event_id = ?", Integer.class,
                eventId);
        return count != null && count > 0;
    }

    public void insertProjection(String eventId, String tenantId, String metricId,
                                 String metricCode, int version, Instant occurredAt) {
        jdbc.update("""
                        INSERT INTO bi_metric_projection (event_id, tenant_id, metric_id,
                            metric_code, version, occurred_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                eventId, tenantId, metricId, metricCode, version,
                Timestamp.from(occurredAt), Timestamp.from(Instant.now()));
    }

    /**
     * 统计相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public int countProjections(String tenantId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bi_metric_projection WHERE tenant_id = ?", Integer.class,
                tenantId);
        return count == null ? 0 : count;
    }

    // ---------------------------------------------------------------- 映射

    private Dataset mapDataset(ResultSet rs) throws SQLException {
        return new Dataset(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("source_domain"), rs.getString("description"),
                rs.getString("sync_mode"), rs.getString("sync_owner"),
                BiSupport.iso(rs.getTimestamp("last_synced_at")), rs.getInt("row_count"),
                rs.getString("status"), rs.getString("owner_id"), rs.getString("owner_name"),
                List.of(), null);
    }

    private DatasetField mapField(ResultSet rs) throws SQLException {
        return new DatasetField(rs.getString("id"), rs.getString("field_code"),
                rs.getString("name"), rs.getString("role"), rs.getString("data_type"),
                rs.getString("semantic_type"), rs.getString("unit"), rs.getInt("sort_order"),
                rs.getString("description"));
    }

    private SemanticModel mapSemantic(ResultSet rs) throws SQLException {
        return new SemanticModel(rs.getString("id"), rs.getString("dataset_id"),
                rs.getString("name"), rs.getString("description"), rs.getString("status"),
                readTree(rs.getString("dimensions_json")), readTree(rs.getString("measures_json")),
                readTree(rs.getString("relationships_json")), rs.getInt("version"),
                BiSupport.iso(rs.getTimestamp("updated_at")));
    }

    private Report mapReport(ResultSet rs) throws SQLException {
        return new Report(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("dataset_id"), rs.getString("dataset_code") == null ? null
                        : rs.getString("dataset_code"), rs.getString("semantic_model_id"),
                rs.getString("description"), readSpec(rs.getString("definition_json")),
                rs.getString("status"), BiSupport.splitCsv(rs.getString("tags")),
                rs.getInt("version"), rs.getString("owner_id"), rs.getString("owner_name"),
                rs.getString("created_by"), BiSupport.iso(rs.getTimestamp("created_at")),
                BiSupport.iso(rs.getTimestamp("updated_at")));
    }

    private ReportRun mapRun(ResultSet rs) throws SQLException {
        return new ReportRun(rs.getString("id"), rs.getString("report_id"),
                rs.getString("schedule_id"), rs.getString("run_no"), rs.getString("trigger_type"),
                rs.getString("format"), rs.getString("status"), rs.getInt("row_count"),
                rs.getInt("column_count"), rs.getString("generated_by"),
                BiSupport.iso(rs.getTimestamp("generated_at")));
    }

    private Schedule mapSchedule(ResultSet rs) throws SQLException {
        return new Schedule(rs.getString("id"), rs.getString("report_id"), rs.getString("name"),
                rs.getString("frequency"), rs.getString("cron"), rs.getString("format"),
                BiSupport.splitCsv(rs.getString("recipients")), rs.getString("status"),
                BiSupport.iso(rs.getTimestamp("next_run_at")),
                BiSupport.iso(rs.getTimestamp("last_run_at")), rs.getString("last_run_status"),
                BiSupport.iso(rs.getTimestamp("created_at")));
    }

    private Dashboard mapDashboard(ResultSet rs) throws SQLException {
        return new Dashboard(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("description"), rs.getString("status"),
                readTree(rs.getString("layout_json")), readTree(rs.getString("filters_json")),
                rs.getInt("refresh_interval_sec"), rs.getInt("version"),
                rs.getString("owner_id"), rs.getString("owner_name"),
                BiSupport.iso(rs.getTimestamp("last_refreshed_at")),
                BiSupport.iso(rs.getTimestamp("published_at")), rs.getString("published_by"),
                BiSupport.iso(rs.getTimestamp("created_at")),
                BiSupport.iso(rs.getTimestamp("updated_at")), List.of());
    }

    private Widget mapWidget(ResultSet rs) throws SQLException {
        return new Widget(rs.getString("id"), rs.getString("widget_code"), rs.getString("title"),
                rs.getString("widget_type"), rs.getString("dataset_id"),
                rs.getString("dataset_code"), rs.getString("dimension_code"),
                rs.getString("measure_code"), rs.getString("aggregation"), rs.getString("unit"),
                rs.getInt("layout_x"), rs.getInt("layout_y"), rs.getInt("layout_w"),
                rs.getInt("layout_h"), readTree(rs.getString("config_json")),
                readTree(rs.getString("drill_json")), rs.getInt("sort_order"));
    }

    private Metric mapMetric(ResultSet rs) throws SQLException {
        return new Metric(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("domain"), rs.getString("metric_type"), rs.getString("formula"),
                rs.getString("caliber"), rs.getString("unit"), rs.getString("source_dataset_id"),
                readStringList(rs.getString("dimensions_json")), rs.getString("status"),
                rs.getInt("version"), rs.getString("owner_id"), rs.getString("owner_name"),
                rs.getString("description"), BiSupport.iso(rs.getTimestamp("created_at")),
                BiSupport.iso(rs.getTimestamp("updated_at")), List.of(), List.of());
    }

    private Asset mapAsset(ResultSet rs) throws SQLException {
        return new Asset(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("asset_type"), rs.getString("domain"), rs.getString("source_system"),
                rs.getString("table_name"), rs.getString("field_name"), rs.getString("data_type"),
                rs.getString("description"), rs.getString("owner_id"), rs.getString("owner_name"),
                rs.getString("sensitivity"), rs.getString("status"), rs.getLong("row_count"),
                BiSupport.iso(rs.getTimestamp("last_synced_at")),
                BiSupport.iso(rs.getTimestamp("created_at")),
                BiSupport.iso(rs.getTimestamp("updated_at")));
    }

    private QualityRule mapQualityRule(ResultSet rs) throws SQLException {
        return new QualityRule(rs.getString("id"), rs.getString("asset_id"),
                rs.getString("asset_name"), rs.getString("dataset_id"),
                rs.getString("dataset_code"), rs.getString("code"), rs.getString("name"),
                rs.getString("rule_type"), rs.getString("field_code"), rs.getString("expression"),
                rs.getString("threshold"), rs.getString("severity"), rs.getString("status"),
                rs.getString("last_result"), BiSupport.iso(rs.getTimestamp("last_checked_at")),
                rs.getInt("fail_count"));
    }

    private GlossaryTerm mapGlossary(ResultSet rs) throws SQLException {
        return new GlossaryTerm(rs.getString("id"), rs.getString("code"), rs.getString("term"),
                rs.getString("definition"), rs.getString("domain"),
                BiSupport.splitCsv(rs.getString("synonyms")),
                rs.getString("related_metric_code"), rs.getString("owner_name"),
                rs.getString("status"), BiSupport.iso(rs.getTimestamp("created_at")),
                BiSupport.iso(rs.getTimestamp("updated_at")));
    }

    // ---------------------------------------------------------------- JSON 工具

    private String json(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return node.toString();
    }

    private String jsonSpec(QuerySpec spec) {
        if (spec == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(spec);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("查询定义序列化失败", ex);
        }
    }

    private String jsonList(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values == null ? List.of() : values);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("维度序列化失败", ex);
        }
    }

    private JsonNode readTree(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 解析失败", ex);
        }
    }

    private QuerySpec readSpec(String value) {
        if (value == null || value.isBlank()) {
            return new QuerySpec(List.of(), List.of(), List.of(), List.of(), 100);
        }
        try {
            return objectMapper.readValue(value, QuerySpec.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("查询定义解析失败", ex);
        }
    }

    private List<String> readStringList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(value,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private Timestamp timestamp(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        return Timestamp.from(Instant.parse(iso));
    }
}
