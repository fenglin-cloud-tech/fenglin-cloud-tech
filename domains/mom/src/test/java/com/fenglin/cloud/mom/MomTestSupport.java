package com.fenglin.cloud.mom;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 制造域测试用身份头与 JSON 构造器：字段与 mom.yaml 契约保持一致。
 */
final class MomTestSupport {

    static final String ALL_PERMISSIONS = "mom:bom:read,mom:bom:write,mom:bom:release,"
            + "mom:plan:read,mom:plan:write,mom:plan:run,"
            + "mom:execution:read,mom:execution:write,mom:execution:report,"
            + "mom:quality:read,mom:quality:write,mom:quality:inspect,"
            + "mom:equipment:read,mom:equipment:write,mom:equipment:maintain,"
            + "mom:cost:read,mom:cost:run";

    private MomTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "制造域测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }

    static String bomLine(String componentMaterialId, double quantity, double lossRate,
                          String substituteGroup, int substituteRank) {
        return """
                {"componentMaterialId":"%s","quantity":%s,"lossRate":%s,
                 "substituteGroup":%s,"substituteRank":%d}
                """.formatted(componentMaterialId, quantity, lossRate, nullable(substituteGroup),
                substituteRank);
    }

    static String bomBody(String materialId, String effectiveFrom, String... lines) {
        return """
                {"materialId":"%s","baseQty":1,"plantId":"plant_demo_001",
                 "effectiveFrom":"%s","description":"集成测试 BOM","lines":[%s]}
                """.formatted(materialId, effectiveFrom, String.join(",", lines));
    }

    static String routingBody(String materialId, String... operations) {
        return """
                {"materialId":"%s","plantId":"plant_demo_001","effectiveFrom":"2026-01-01",
                 "description":"集成测试工艺路线","operations":[%s]}
                """.formatted(materialId, String.join(",", operations));
    }

    static String operation(int seqNo, String code, String name, String workCenterId,
                            double setup, double runPerUnit, String... parameters) {
        return """
                {"seqNo":%d,"operationCode":"%s","name":"%s","workCenterId":"%s",
                 "setupMinutes":%s,"runMinutesPerUnit":%s,"queueMinutes":0,
                 "parameters":[%s]}
                """.formatted(seqNo, code, name, workCenterId, setup, runPerUnit,
                String.join(",", parameters));
    }

    static String parameter(String key, String value, String unit) {
        return """
                {"key":"%s","value":"%s","unit":%s}
                """.formatted(key, value, nullable(unit));
    }

    static String mpsBody(String name, String plantId, String materialId, String demandDate,
                          double quantity) {
        return """
                {"name":"%s","plantId":"%s","period":"2026-12","remark":"集成测试主生产计划",
                 "lines":[{"materialId":"%s","demandDate":"%s","quantity":%s,"priority":1}]}
                """.formatted(name, plantId, materialId, demandDate, quantity);
    }

    static String mpsLine(String materialId, String demandDate, double quantity) {
        return """
                {"materialId":"%s","demandDate":"%s","quantity":%s,"priority":2}
                """.formatted(materialId, demandDate, quantity);
    }

    static String ecnBody(String title, String materialId, String targetBomId, String... lines) {
        return """
                {"title":"%s","changeReason":"集成测试设计变更","changeType":"BOM",
                 "materialId":"%s","targetBomId":"%s","effectiveDate":"2027-01-01","lines":[%s]}
                """.formatted(title, materialId, targetBomId, String.join(",", lines));
    }

    static String ecnAddLine(String componentMaterialId, double quantity) {
        return """
                {"changeAction":"ADD","componentMaterialId":"%s","quantity":%s,"lossRate":0}
                """.formatted(componentMaterialId, quantity);
    }

    static String ecnUpdateLine(String bomLineId, double quantity) {
        return """
                {"changeAction":"UPDATE","bomLineId":"%s","componentMaterialId":"mat_demo_steel",
                 "quantity":%s,"lossRate":2}
                """.formatted(bomLineId, quantity);
    }

    static String ecnRemoveLine(String bomLineId) {
        return """
                {"changeAction":"REMOVE","bomLineId":"%s"}
                """.formatted(bomLineId);
    }

    static String mrpBody(String mpsId) {
        return """
                {"mpsId":"%s","remark":"集成测试 MRP 运行"}
                """.formatted(mpsId);
    }

    static String workOrderFromPlanned(String plannedOrderId) {
        return """
                {"plannedOrderId":"%s","remark":"集成测试工单"}
                """.formatted(plannedOrderId);
    }

    static String manualWorkOrder(String materialId, String plantId, double quantity,
                                  String startDate, String endDate) {
        return """
                {"materialId":"%s","plantId":"%s","quantity":%s,"plannedStartDate":"%s",
                 "plannedEndDate":"%s","remark":"集成测试手工工单"}
                """.formatted(materialId, plantId, quantity, startDate, endDate);
    }

    static String scheduleBody(String runId, String startDate) {
        return """
                {"runId":"%s","priorityRule":"DUE_DATE","startDate":"%s","horizonDays":30}
                """.formatted(runId, startDate);
    }

    static String capacityBody(String runId) {
        return """
                {"runId":"%s"}
                """.formatted(runId);
    }

    // ---------------------------------------------------------------- MOM-02 车间执行

    static String dispatchBody(String orderId, int operationSeq, String workstationId,
                               String teamId, double plannedQty) {
        return """
                {"orderId":"%s","operationSeq":%d,"workstationId":"%s","teamId":%s,
                 "plannedQty":%s,"plannedStart":"2026-12-18T08:00:00Z",
                 "plannedEnd":"2026-12-18T17:00:00Z","remark":"集成测试派工"}
                """.formatted(orderId, operationSeq, workstationId, nullable(teamId), plannedQty);
    }

    static String reportBody(String dispatchId, double goodQty, double defectQty,
                             double laborMinutes, String equipmentId, String batchNo) {
        return """
                {"dispatchId":"%s","goodQty":%s,"defectQty":%s,"laborMinutes":%s,
                 "equipmentId":%s,"batchNo":%s,"shift":"A","defectReason":"集成测试不良",
                 "remark":"集成测试报工"}
                """.formatted(dispatchId, goodQty, defectQty, laborMinutes, nullable(equipmentId),
                nullable(batchNo));
    }

    static String barcodeBody(String barcodeType, String orderId, String batchNo,
                              Integer operationSeq, double quantity) {
        return """
                {"barcodeType":"%s","orderId":"%s","batchNo":%s,"operationSeq":%s,
                 "quantity":%s,"printed":true}
                """.formatted(barcodeType, orderId, nullable(batchNo),
                operationSeq == null ? "null" : operationSeq, quantity);
    }

    static String andonBody(String orderId, String dispatchId, String callType, String level,
                            String description) {
        return """
                {"orderId":"%s","dispatchId":%s,"callType":"%s","callLevel":"%s",
                 "description":"%s"}
                """.formatted(orderId, nullable(dispatchId), callType, level, description);
    }

    // ---------------------------------------------------------------- MOM-03 质量管理

    static String inspectionBody(String inspectionType, String orderId, String materialId,
                                 String batchNo, String planId, String... items) {
        return """
                {"inspectionType":"%s","orderId":%s,"materialId":"%s","batchNo":%s,
                 "samplingPlanId":%s,"lotQty":20,"sampleQty":5,"inspector":"u_qc_test",
                 "remark":"集成测试检验","items":[%s]}
                """.formatted(inspectionType, nullable(orderId), materialId, nullable(batchNo),
                nullable(planId), String.join(",", items));
    }

    static String inspectionItem(String name, String itemType, String standard, String measured,
                                 int sampleQty, int defectQty) {
        return """
                {"itemName":"%s","itemType":"%s","standardValue":"%s","measuredValue":%s,
                 "sampleQty":%d,"defectQty":%d,"remark":"集成测试检验项"}
                """.formatted(name, itemType, standard, nullable(measured), sampleQty, defectQty);
    }

    static String ncrBody(String inspectionId, double defectQty, String description) {
        return """
                {"inspectionId":%s,"defectQty":%s,"defectType":"PROCESS","defectDesc":"%s",
                 "severity":"MAJOR","owner":"u_qc_test","remark":"集成测试 NCR"}
                """.formatted(nullable(inspectionId), defectQty, description);
    }

    static String eightDBody(String ncrId, String title) {
        return """
                {"ncrId":"%s","title":"%s","teamLeader":"u_qc_test","teamMembers":"质量/工艺/生产",
                 "d1":"成立小组","d2":"问题描述","d3":"临时措施"}
                """.formatted(ncrId, title);
    }

    static String spcBody(String itemName, String... values) {
        return """
                {"chartType":"XBAR_R","itemName":"%s","materialCode":"FG-CTRL-CAB",
                 "batchNo":"FG-CTRL-CAB-B20261218","subgroupNo":9,"sampleValues":[%s],
                 "measuredAt":"2026-12-18T12:00:00Z"}
                """.formatted(itemName, String.join(",", values));
    }

    // ---------------------------------------------------------------- MOM-04 设备与 TPM

    static String equipmentBody(String equipmentNo, String name, String eamAssetId,
                                String workCenterId) {
        return """
                {"equipmentNo":"%s","name":"%s","eamAssetId":"%s","eamAssetNo":"FL-TEST-0001",
                 "equipmentType":"MACHINE","model":"T-100","spec":"测试设备","plantId":"plant_demo_001",
                 "workCenterId":%s,"location":"集成测试工位","status":"IDLE",
                 "commissionedDate":"2025-01-01","remark":"集成测试设备"}
                """.formatted(equipmentNo, name, eamAssetId, nullable(workCenterId));
    }

    static String checkPlanBody(String equipmentId, String planType, String name,
                                String nextDueDate) {
        return """
                {"equipmentId":"%s","planType":"%s","name":"%s","cycleDays":7,
                 "standardMinutes":15,"items":"温度;振动;润滑","nextDueDate":"%s",
                 "assignee":"u_maint_test","status":"ACTIVE","remark":"集成测试计划"}
                """.formatted(equipmentId, planType, name, nextDueDate);
    }

    static String checkTaskBody(String planId, String plannedDate) {
        return """
                {"planId":"%s","plannedDate":"%s","executor":"u_maint_test","remark":"集成测试任务"}
                """.formatted(planId, plannedDate);
    }

    static String checkResultBody(String result, double consumedMinutes) {
        return """
                {"result":"%s","consumedMinutes":%s,"remark":"集成测试执行"}
                """.formatted(result, consumedMinutes);
    }

    static String maintenanceBody(String equipmentId, String faultDesc) {
        return """
                {"equipmentId":"%s","maintenanceType":"REPAIR","priority":"HIGH",
                 "faultDesc":"%s","assignedTo":"u_maint_test","remark":"集成测试维修"}
                """.formatted(equipmentId, faultDesc);
    }

    static String maintenanceCompleteBody(double downtimeMinutes) {
        return """
                {"downtimeMinutes":%s,"remark":"维修完成"}
                """.formatted(downtimeMinutes);
    }

    static String sparePartBody(String equipmentId, String maintenanceOrderId) {
        return """
                {"equipmentId":"%s","maintenanceOrderId":%s,"scmMaterialId":"scm_sp_test",
                 "materialCode":"SP-TEST-01","materialName":"测试备件","warehouseId":"wh_demo_001",
                 "quantity":2,"unit":"套","remark":"集成测试备件领用"}
                """.formatted(equipmentId, nullable(maintenanceOrderId));
    }

    static String downtimeBody(String equipmentId, String startAt, String endAt) {
        return """
                {"equipmentId":"%s","downtimeType":"UNPLANNED","reasonCode":"TEST",
                 "reason":"集成测试停机","startAt":"%s","endAt":"%s","remark":"集成测试停机记录"}
                """.formatted(equipmentId, startAt, endAt);
    }

    static String iotBody(String equipmentId, String metric, double value) {
        return """
                {"equipmentId":"%s","metric":"%s","value":%s,"unit":"℃","quality":"GOOD",
                 "source":"integration-test","collectedAt":"2026-12-18T12:00:00Z"}
                """.formatted(equipmentId, metric, value);
    }

    static String readId(MvcResult result) throws Exception {
        return new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asText();
    }

    static String readField(MvcResult result, String field) throws Exception {
        return new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .path("data").path(field).asText();
    }

    static String readPath(MvcResult result, Object... path) throws Exception {
        var node = new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .path("data");
        for (Object segment : path) {
            node = segment instanceof Integer index ? node.path(index)
                    : node.path(String.valueOf(segment));
        }
        return node.asText();
    }

    private static String nullable(String value) {
        return value == null ? "null" : '"' + value + '"';
    }
}
