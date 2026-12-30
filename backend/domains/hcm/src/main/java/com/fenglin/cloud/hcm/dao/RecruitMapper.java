package com.fenglin.cloud.hcm.dao;

import com.fenglin.cloud.hcm.dto.HcmDtos.Attachment;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Candidate;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Interview;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Offer;
import com.fenglin.cloud.hcm.dto.RecruitDtos.Requisition;
import com.fenglin.cloud.hcm.service.HcmLookup;
import com.fenglin.cloud.hcm.service.RecruitSupport;

/**
 * 招聘行记录到接口出参的统一映射，保证 OpenAPI 契约字段稳定。
 */
public final class RecruitMapper {

    private RecruitMapper() {
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Requisition requisition(RecruitRepository.RequisitionRow row, HcmLookup.Snapshot lookup) {
        return new Requisition(row.id(), row.requisitionNo(), row.title(), row.departmentId(),
                departmentName(row.departmentId(), lookup), row.positionId(),
                positionName(row.positionId(), lookup), row.headcount(), row.filledCount(),
                row.employmentType(), row.status(), row.ownerEmployeeId(),
                employeeName(row.ownerEmployeeId(), lookup), row.description(),
                RecruitSupport.iso(row.openedAt()), RecruitSupport.iso(row.closedAt()),
                row.createdBy(), RecruitSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param requisitionNo requisitionNo 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Candidate candidate(RecruitRepository.CandidateRow row, String requisitionNo,
                               HcmLookup.Snapshot lookup) {
        Attachment resume = row.resumeFileName() == null ? null
                : new Attachment(row.resumeFileName(), row.resumeContentType(),
                row.resumeSizeBytes(), row.resumeStorageKey());
        return new Candidate(row.id(), row.requisitionId(), requisitionNo, row.name(), row.mobile(),
                row.email(), row.source(), row.stage(), row.currentCompany(),
                row.expectedSalary(), resume, row.ownerEmployeeId(),
                employeeName(row.ownerEmployeeId(), lookup), row.employeeId(), row.rejectReason(),
                RecruitSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Interview interview(RecruitRepository.InterviewRow row, HcmLookup.Snapshot lookup) {
        return new Interview(row.id(), row.candidateId(), row.roundNo(), row.roundName(),
                row.interviewerEmployeeId(), employeeName(row.interviewerEmployeeId(), lookup),
                RecruitSupport.iso(row.scheduledAt()), row.durationMinutes(), row.mode(),
                row.status(), row.feedback(), row.score(), RecruitSupport.iso(row.createdAt()));
    }

    /**
     * 构造相关数据。
     *
     * @param row row 入参
     * @param candidateName candidateName 入参
     * @param requisitionNo requisitionNo 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Offer offer(RecruitRepository.OfferRow row, String candidateName, String requisitionNo,
                       HcmLookup.Snapshot lookup) {
        return new Offer(row.id(), row.candidateId(), candidateName, row.requisitionId(),
                requisitionNo, row.baseSalary(), row.bonus(), row.currency(), row.status(),
                row.approverEmployeeId(), employeeName(row.approverEmployeeId(), lookup),
                RecruitSupport.iso(row.approvedAt()), row.approvalComment(),
                RecruitSupport.iso(row.acceptedAt()), RecruitSupport.iso(row.declinedAt()),
                row.declineReason(), RecruitSupport.iso(row.expiresOn()), row.createdBy(),
                RecruitSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param departmentId departmentId 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static String departmentName(String departmentId, HcmLookup.Snapshot lookup) {
        if (departmentId == null) {
            return null;
        }
        HcmRepository.DepartmentRow department = lookup.departments().get(departmentId);
        return department == null ? null : department.name();
    }

    /**
     * 处理相关数据。
     *
     * @param positionId positionId 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static String positionName(String positionId, HcmLookup.Snapshot lookup) {
        if (positionId == null) {
            return null;
        }
        HcmRepository.PositionRow position = lookup.positions().get(positionId);
        return position == null ? null : position.name();
    }

    /**
     * 处理相关数据。
     *
     * @param employeeId employeeId 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static String employeeName(String employeeId, HcmLookup.Snapshot lookup) {
        if (employeeId == null) {
            return null;
        }
        HcmRepository.EmployeeNameRow employee = lookup.employees().get(employeeId);
        return employee == null ? null : employee.name();
    }
}
