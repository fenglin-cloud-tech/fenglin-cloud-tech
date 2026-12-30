// 教育演示数据：结构遵循 docs/vertical-prd/contracts/education.openapi.yaml
// 学期、年级、校区均从当前日期与字典推导，不在页面写死；本文件仅作为演示种子。
import {
  termOfDate,
  termRange,
  schoolYearOfTerm,
  todayText,
  nowText,
  termFromIndex,
  termIndex,
  gradeOfEnrollment
} from '../format'

function offsetDate(days) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  return todayText(date)
}

function offsetDateTime(days, hour = 10) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  date.setHours(hour, 0, 0, 0)
  return nowText(date)
}

function sequence(index, length = 4) {
  return String(index).padStart(length, '0')
}

export function createSeed() {
  const term = termOfDate()
  const index = termIndex(term)
  const previousTerm = termFromIndex(index - 1)
  const nextTerm = termFromIndex(index + 1)
  const schoolYear = schoolYearOfTerm(term)
  const startYear = Number(schoolYear.slice(0, 4))
  const grades = [startYear, startYear - 1, startYear - 2, startYear - 3].map(String)
  const currentYear = new Date().getFullYear()

  const campuses = [
    { campusId: 'c_yl', campusCode: 'YL', name: '云麓校区', city: '杭州' },
    { campusId: 'c_dh', campusCode: 'DH', name: '东湖校区', city: '绍兴' },
    { campusId: 'c_bc', campusCode: 'BC', name: '北城校区', city: '湖州' }
  ]
  const departments = [
    { departmentId: 'd_info', name: '信息工程学院' },
    { departmentId: 'd_eco', name: '数字经济学院' },
    { departmentId: 'd_edu', name: '教育学院' },
    { departmentId: 'd_art', name: '创意设计学院' }
  ]
  const majors = [
    { majorCode: 'm_cs', name: '计算机应用技术', departmentId: 'd_info', level: 'HIGHER_VOCATIONAL' },
    { majorCode: 'm_acc', name: '大数据与会计', departmentId: 'd_eco', level: 'HIGHER_VOCATIONAL' },
    { majorCode: 'm_edu', name: '学前教育', departmentId: 'd_edu', level: 'HIGHER_VOCATIONAL' },
    { majorCode: 'm_design', name: '视觉传达设计', departmentId: 'd_art', level: 'HIGHER_VOCATIONAL' }
  ]
  const teachers = [
    { teacherId: 't_wang', name: '王砚秋', departmentId: 'd_info', title: '副教授' },
    { teacherId: 't_li', name: '李慕白', departmentId: 'd_info', title: '讲师' },
    { teacherId: 't_chen', name: '陈知远', departmentId: 'd_eco', title: '副教授' },
    { teacherId: 't_zhao', name: '赵清和', departmentId: 'd_edu', title: '讲师' },
    { teacherId: 't_lin', name: '林见鹿', departmentId: 'd_art', title: '讲师' },
    { teacherId: 't_he', name: '何叙', departmentId: 'd_edu', title: '助教' }
  ]
  const rooms = [
    { roomId: 'r_yl_a101', name: '云麓 A101', campusId: 'c_yl', capacity: 60, roomType: 'LECTURE' },
    { roomId: 'r_yl_a203', name: '云麓 A203', campusId: 'c_yl', capacity: 48, roomType: 'LECTURE' },
    { roomId: 'r_yl_b302', name: '云麓 B302', campusId: 'c_yl', capacity: 40, roomType: 'SEMINAR' },
    { roomId: 'r_yl_b303', name: '云麓 B303', campusId: 'c_yl', capacity: 40, roomType: 'SEMINAR' },
    { roomId: 'r_yl_lab1', name: '云麓 实训室 1', campusId: 'c_yl', capacity: 50, roomType: 'LAB' },
    { roomId: 'r_dh_a201', name: '东湖 A201', campusId: 'c_dh', capacity: 56, roomType: 'LECTURE' },
    { roomId: 'r_dh_b102', name: '东湖 B102', campusId: 'c_dh', capacity: 36, roomType: 'SEMINAR' },
    { roomId: 'r_bc_a301', name: '北城 A301', campusId: 'c_bc', capacity: 44, roomType: 'LECTURE' }
  ]

  const feeItems = [
    {
      itemId: 'fi_tuition_cs', itemCode: 'TUITION-CS', name: '计算机类专业学费',
      feeType: 'TUITION', schoolYear, term, level: 'HIGHER_VOCATIONAL', majorCode: 'm_cs',
      amount: 6800, currency: 'CNY', invoiceType: 'FINANCIAL_RECEIPT', reductionAllowed: true,
      refundRuleCode: 'BY_COURSE_HOURS', effectiveFrom: offsetDate(-120),
      effectiveTo: offsetDate(220), status: 'ACTIVE', version: 1
    },
    {
      itemId: 'fi_tuition_edu', itemCode: 'TUITION-EDU', name: '学前教育专业学费',
      feeType: 'TUITION', schoolYear, term, level: 'HIGHER_VOCATIONAL', majorCode: 'm_edu',
      amount: 6200, currency: 'CNY', invoiceType: 'FINANCIAL_RECEIPT', reductionAllowed: true,
      refundRuleCode: 'BY_TERM_RATIO', effectiveFrom: offsetDate(-120),
      effectiveTo: offsetDate(220), status: 'ACTIVE', version: 1
    },
    {
      itemId: 'fi_tuition_acc', itemCode: 'TUITION-ACC', name: '会计专业学费',
      feeType: 'TUITION', schoolYear, term, level: 'HIGHER_VOCATIONAL', majorCode: 'm_acc',
      amount: 5800, currency: 'CNY', invoiceType: 'FINANCIAL_RECEIPT', reductionAllowed: true,
      refundRuleCode: 'BY_TERM_RATIO', effectiveFrom: offsetDate(-120),
      effectiveTo: offsetDate(220), status: 'ACTIVE', version: 1
    },
    {
      itemId: 'fi_accommodation', itemCode: 'ACCOM-STD', name: '学生公寓住宿费',
      feeType: 'ACCOMMODATION', schoolYear, term, level: 'HIGHER_VOCATIONAL', majorCode: '',
      amount: 1200, currency: 'CNY', invoiceType: 'FINANCIAL_RECEIPT', reductionAllowed: false,
      refundRuleCode: 'BY_TERM_RATIO', effectiveFrom: offsetDate(-120),
      effectiveTo: offsetDate(220), status: 'ACTIVE', version: 1
    },
    {
      itemId: 'fi_book', itemCode: 'BOOK-2026', name: '教材代收代管费',
      feeType: 'BOOK', schoolYear, term, level: 'HIGHER_VOCATIONAL', majorCode: '',
      amount: 800, currency: 'CNY', invoiceType: 'FINANCIAL_RECEIPT', reductionAllowed: false,
      refundRuleCode: 'FULL', effectiveFrom: offsetDate(-120),
      effectiveTo: offsetDate(220), status: 'ACTIVE', version: 1
    },
    {
      itemId: 'fi_exam', itemCode: 'EXAM-CERT', name: '职业技能等级考试费',
      feeType: 'EXAM', schoolYear, term, level: 'HIGHER_VOCATIONAL', majorCode: '',
      amount: 260, currency: 'CNY', invoiceType: 'FINANCIAL_RECEIPT', reductionAllowed: false,
      refundRuleCode: 'FULL', effectiveFrom: offsetDate(-90),
      effectiveTo: offsetDate(260), status: 'ACTIVE', version: 1
    }
  ]

  const plans = [
    {
      planId: 'plan_cs_fall', planNo: `PLN${schoolYear.replace('-', '')}FALL01`, schoolYear,
      batchCode: 'FALL', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      majorName: '计算机应用技术', level: 'HIGHER_VOCATIONAL', planCount: 120,
      issuedCount: 38, acceptedCount: 24, enrollCount: 18, deferredCount: 2, remaining: 58,
      status: 'PUBLISHED', feeStandardItemId: 'fi_tuition_cs', depositAmount: 5000,
      applicationStartAt: offsetDateTime(-40), applicationEndAt: offsetDateTime(30),
      examRequired: true, minScore: 180, version: 3, createdAt: offsetDateTime(-60)
    },
    {
      planId: 'plan_edu_fall', planNo: `PLN${schoolYear.replace('-', '')}FALL02`, schoolYear,
      batchCode: 'FALL', campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      majorName: '学前教育', level: 'HIGHER_VOCATIONAL', planCount: 80,
      issuedCount: 22, acceptedCount: 16, enrollCount: 12, deferredCount: 1, remaining: 42,
      status: 'PUBLISHED', feeStandardItemId: 'fi_tuition_edu', depositAmount: 4500,
      applicationStartAt: offsetDateTime(-30), applicationEndAt: offsetDateTime(40),
      examRequired: false, minScore: 0, version: 2, createdAt: offsetDateTime(-50)
    },
    {
      planId: 'plan_acc_spring', planNo: `PLN${nextTerm.slice(0, 9).replace('-', '')}SPR01`,
      schoolYear: schoolYearOfTerm(nextTerm), batchCode: 'SPRING', campusId: 'c_bc',
      departmentId: 'd_eco', majorCode: 'm_acc', majorName: '大数据与会计',
      level: 'HIGHER_VOCATIONAL', planCount: 60, issuedCount: 0, acceptedCount: 0,
      enrollCount: 0, deferredCount: 0, remaining: 60, status: 'DRAFT',
      feeStandardItemId: 'fi_tuition_acc', depositAmount: 4000,
      applicationStartAt: offsetDateTime(30), applicationEndAt: offsetDateTime(120),
      examRequired: false, minScore: 0, version: 1, createdAt: offsetDateTime(-8)
    },
    {
      planId: 'plan_design_prev', planNo: `PLN${startYear - 1}${startYear}FALL04`,
      schoolYear: `${startYear - 1}-${startYear}`, batchCode: 'FALL', campusId: 'c_bc',
      departmentId: 'd_art', majorCode: 'm_design', majorName: '视觉传达设计',
      level: 'HIGHER_VOCATIONAL', planCount: 40, issuedCount: 40, acceptedCount: 36,
      enrollCount: 34, deferredCount: 1, remaining: 0, status: 'CLOSED',
      feeStandardItemId: 'fi_tuition_cs', depositAmount: 4000,
      applicationStartAt: offsetDateTime(-400), applicationEndAt: offsetDateTime(-320),
      examRequired: false, minScore: 0, version: 5, createdAt: offsetDateTime(-420)
    }
  ]

  const applications = [
    {
      applicationId: 'app_1001', applicationNo: `APL${currentYear}000101`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '顾青禾', idCardMasked: '3301**********2417',
      gender: 'FEMALE', birthDate: `${startYear - 3}-04-12`, phoneMasked: '138****6214',
      channel: 'ONLINE', firstChoiceMajor: 'm_cs', secondChoiceMajor: 'm_acc',
      status: 'SUBMITTED', paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-2),
      reviewDeadline: offsetDateTime(3), version: 1
    },
    {
      applicationId: 'app_1002', applicationNo: `APL${currentYear}000102`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '江照', idCardMasked: '3302**********5412',
      gender: 'MALE', birthDate: `${startYear - 3}-09-03`, phoneMasked: '139****8832',
      channel: 'PARTNER', firstChoiceMajor: 'm_cs', status: 'SUBMITTED',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-1), reviewDeadline: offsetDateTime(4),
      version: 1
    },
    {
      applicationId: 'app_1003', applicationNo: `APL${currentYear}000103`, planId: 'plan_edu_fall',
      campusId: 'c_dh', departmentId: 'd_edu', applicantName: '许南枝', idCardMasked: '3306**********1288',
      gender: 'FEMALE', birthDate: `${startYear - 3}-02-19`, phoneMasked: '137****4091',
      channel: 'ONLINE', firstChoiceMajor: 'm_edu', status: 'UNDER_REVIEW',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-4), reviewDeadline: offsetDateTime(2),
      version: 1
    },
    {
      applicationId: 'app_1004', applicationNo: `APL${currentYear}000104`, planId: 'plan_edu_fall',
      campusId: 'c_dh', departmentId: 'd_edu', applicantName: '温言', idCardMasked: '3305**********7602',
      gender: 'MALE', birthDate: `${startYear - 3}-11-21`, phoneMasked: '136****7150',
      channel: 'ONSITE', firstChoiceMajor: 'm_edu', status: 'RETURNED',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-6), reviewDeadline: offsetDateTime(1),
      version: 2
    },
    {
      applicationId: 'app_1005', applicationNo: `APL${currentYear}000105`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '陆星野', idCardMasked: '3301**********0934',
      gender: 'MALE', birthDate: `${startYear - 3}-07-08`, phoneMasked: '135****2287',
      channel: 'CRM_LEAD', crmLeadId: 'lead_8821', firstChoiceMajor: 'm_cs',
      status: 'REVIEW_PASSED', paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-8),
      version: 2
    },
    {
      applicationId: 'app_1006', applicationNo: `APL${currentYear}000106`, planId: 'plan_edu_fall',
      campusId: 'c_dh', departmentId: 'd_edu', applicantName: '叶知秋', idCardMasked: '3306**********3320',
      gender: 'FEMALE', birthDate: `${startYear - 3}-12-01`, phoneMasked: '138****9902',
      channel: 'ONLINE', firstChoiceMajor: 'm_edu', status: 'REVIEW_PASSED',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-7), version: 2
    },
    {
      applicationId: 'app_1007', applicationNo: `APL${currentYear}000107`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '白露', idCardMasked: '3303**********6155',
      gender: 'FEMALE', birthDate: `${startYear - 3}-05-16`, phoneMasked: '137****3618',
      channel: 'ONLINE', firstChoiceMajor: 'm_cs', examId: 'aex_1001', examScore: 86,
      interviewScore: 91, totalScore: 177, qualified: true, status: 'EXAM_SCHEDULED',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-12), version: 2
    },
    {
      applicationId: 'app_1008', applicationNo: `APL${currentYear}000108`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '程亦然', idCardMasked: '3304**********8471',
      gender: 'MALE', birthDate: `${startYear - 3}-03-28`, phoneMasked: '134****6620',
      channel: 'ONSITE', firstChoiceMajor: 'm_cs', status: 'REVIEW_REJECTED',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-15), version: 2
    },
    {
      applicationId: 'app_1009', applicationNo: `APL${currentYear}000109`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '韩序', idCardMasked: '3301**********4108',
      gender: 'MALE', birthDate: `${startYear - 3}-08-09`, phoneMasked: '139****1176',
      channel: 'ONLINE', firstChoiceMajor: 'm_cs', examId: 'aex_1001', examScore: 92,
      interviewScore: 88, totalScore: 180, qualified: true, status: 'OFFERED',
      paymentStatus: 'UNPAID', offerId: 'offer_1001', billId: 'bill_adv_1001',
      submittedAt: offsetDateTime(-20), version: 3
    },
    {
      applicationId: 'app_1010', applicationNo: `APL${currentYear}000110`, planId: 'plan_edu_fall',
      campusId: 'c_dh', departmentId: 'd_edu', applicantName: '苏晚', idCardMasked: '3306**********2021',
      gender: 'FEMALE', birthDate: `${startYear - 3}-10-30`, phoneMasked: '136****7854',
      channel: 'ONLINE', firstChoiceMajor: 'm_edu', status: 'CONFIRMED',
      paymentStatus: 'PAID', offerId: 'offer_1002', billId: 'bill_adv_1002',
      submittedAt: offsetDateTime(-26), confirmedAt: offsetDateTime(-12), version: 3
    },
    {
      applicationId: 'app_1011', applicationNo: `APL${currentYear}000111`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '秦川', idCardMasked: '3301**********0733',
      gender: 'MALE', birthDate: `${startYear - 3}-01-14`, phoneMasked: '138****0349',
      channel: 'ONSITE', firstChoiceMajor: 'm_cs', examScore: 95, interviewScore: 90,
      totalScore: 185, qualified: true, status: 'CHECKED_IN', paymentStatus: 'PAID',
      offerId: 'offer_1003', studentId: 'stu_1001', billId: 'bill_adv_1003',
      submittedAt: offsetDateTime(-35), confirmedAt: offsetDateTime(-22),
      checkedInAt: offsetDateTime(-20), version: 4
    },
    {
      applicationId: 'app_1012', applicationNo: `APL${currentYear}000112`, planId: 'plan_edu_fall',
      campusId: 'c_dh', departmentId: 'd_edu', applicantName: '林疏', idCardMasked: '3305**********9510',
      gender: 'FEMALE', birthDate: `${startYear - 3}-06-06`, phoneMasked: '135****4471',
      channel: 'PARTNER', firstChoiceMajor: 'm_edu', status: 'CANCELLED',
      paymentStatus: 'UNPAID', submittedAt: offsetDateTime(-18), version: 1
    },
    {
      applicationId: 'app_1013', applicationNo: `APL${currentYear}000113`, planId: 'plan_cs_fall',
      campusId: 'c_yl', departmentId: 'd_info', applicantName: '周聿', idCardMasked: '3301**********6689',
      gender: 'MALE', birthDate: `${startYear - 3}-04-25`, phoneMasked: '137****5528',
      channel: 'ONLINE', firstChoiceMajor: 'm_cs', status: 'CONFIRMED',
      paymentStatus: 'PAID', offerId: 'offer_1004', billId: 'bill_adv_1004',
      submittedAt: offsetDateTime(-24), confirmedAt: offsetDateTime(-10), version: 3
    }
  ]

  const admissionExams = [
    {
      examId: 'aex_1001', examNo: `AEX${currentYear}0001`, planId: 'plan_cs_fall',
      campusId: 'c_yl', examType: 'WRITTEN', examDate: offsetDate(6), startTime: '09:00',
      endTime: '11:00', venueRoomId: 'r_yl_a101', venueText: '云麓 A101', capacity: 120,
      applicantCount: 64, invigilatorIds: ['t_wang', 't_li'], status: 'PUBLISHED'
    },
    {
      examId: 'aex_1002', examNo: `AEX${currentYear}0002`, planId: 'plan_cs_fall',
      campusId: 'c_yl', examType: 'INTERVIEW', examDate: offsetDate(8), startTime: '13:30',
      endTime: '17:00', venueRoomId: 'r_yl_b302', venueText: '云麓 B302', capacity: 60,
      applicantCount: 42, invigilatorIds: ['t_zhao'], status: 'PLANNED'
    }
  ]

  const offers = [
    {
      offerId: 'offer_1001', offerNo: `OFR${currentYear}0001`, applicationId: 'app_1009',
      planId: 'plan_cs_fall', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      level: 'HIGHER_VOCATIONAL', acceptDeadline: offsetDateTime(9), depositAmount: 5000,
      paidAmount: 0, billId: 'bill_adv_1001', status: 'ISSUED', issuedAt: offsetDateTime(-4),
      version: 1
    },
    {
      offerId: 'offer_1002', offerNo: `OFR${currentYear}0002`, applicationId: 'app_1010',
      planId: 'plan_edu_fall', campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      level: 'HIGHER_VOCATIONAL', acceptDeadline: offsetDateTime(5), depositAmount: 4500,
      paidAmount: 4500, billId: 'bill_adv_1002', paymentId: 'pay_adv_1002',
      status: 'ACCEPTED', issuedAt: offsetDateTime(-16), acceptedAt: offsetDateTime(-12),
      version: 2
    },
    {
      offerId: 'offer_1003', offerNo: `OFR${currentYear}0003`, applicationId: 'app_1011',
      planId: 'plan_cs_fall', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      level: 'HIGHER_VOCATIONAL', acceptDeadline: offsetDateTime(-2), depositAmount: 5000,
      paidAmount: 5000, billId: 'bill_adv_1003', paymentId: 'pay_adv_1003',
      status: 'ACCEPTED', issuedAt: offsetDateTime(-26), acceptedAt: offsetDateTime(-22),
      version: 2
    },
    {
      offerId: 'offer_1004', offerNo: `OFR${currentYear}0004`, applicationId: 'app_1013',
      planId: 'plan_cs_fall', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      level: 'HIGHER_VOCATIONAL', acceptDeadline: offsetDateTime(7), depositAmount: 5000,
      paidAmount: 5000, billId: 'bill_adv_1004', paymentId: 'pay_adv_1004',
      status: 'ACCEPTED', issuedAt: offsetDateTime(-14), acceptedAt: offsetDateTime(-10),
      version: 2
    }
  ]

  const enrollments = [
    {
      enrollmentId: 'enr_1001', enrollmentNo: `ENR${currentYear}0001`, offerId: 'offer_1003',
      applicationId: 'app_1011', studentId: 'stu_1001', studentNo: '2026YL010001',
      campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs', classId: 'cls_adm_2601',
      checkinAt: offsetDateTime(-20), status: 'CHECKED_IN', term, billId: 'bill_1001'
    },
    {
      enrollmentId: 'enr_1002', enrollmentNo: `ENR${currentYear}0002`, offerId: 'offer_1002',
      applicationId: 'app_1010', studentId: 'stu_1002', studentNo: '2026DH020001',
      campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu', classId: 'cls_adm_2602',
      checkinAt: '', status: 'PENDING', term, billId: 'bill_1002'
    },
    {
      enrollmentId: 'enr_1003', enrollmentNo: `ENR${currentYear}0003`, offerId: 'offer_1004',
      applicationId: 'app_1013', studentId: '', studentNo: '', campusId: 'c_yl',
      departmentId: 'd_info', majorCode: 'm_cs', classId: '', checkinAt: '',
      status: 'PENDING', term, billId: 'bill_adv_1004'
    }
  ]

  const classSeeds = [
    {
      classId: 'cls_adm_2601', classNo: 'XZ-2026-CS-01', className: '2026 级计算机 1 班',
      classType: 'ADMIN', term, campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      grade: grades[0], headTeacherId: 't_wang', capacity: 45, status: 'PUBLISHED',
      publishStatus: 'PUBLISHED', version: 2
    },
    {
      classId: 'cls_adm_2602', classNo: 'XZ-2026-EDU-01', className: '2026 级学前 1 班',
      classType: 'ADMIN', term, campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      grade: grades[0], headTeacherId: 't_zhao', capacity: 42, status: 'PUBLISHED',
      publishStatus: 'PUBLISHED', version: 1
    },
    {
      classId: 'cls_adm_2501', classNo: 'XZ-2025-CS-01', className: '2025 级计算机 1 班',
      classType: 'ADMIN', term, campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      grade: grades[1], headTeacherId: 't_li', capacity: 45, status: 'PUBLISHED',
      publishStatus: 'PUBLISHED', version: 1
    },
    {
      classId: 'cls_adm_2502', classNo: 'XZ-2025-ACC-01', className: '2025 级会计 1 班',
      classType: 'ADMIN', term, campusId: 'c_yl', departmentId: 'd_eco', majorCode: 'm_acc',
      grade: grades[1], headTeacherId: 't_chen', capacity: 48, status: 'PUBLISHED',
      publishStatus: 'PUBLISHED', version: 1
    },
    {
      classId: 'cls_adm_2401', classNo: 'XZ-2024-DES-01', className: '2024 级设计 1 班',
      classType: 'ADMIN', term, campusId: 'c_bc', departmentId: 'd_art', majorCode: 'm_design',
      grade: grades[2], headTeacherId: 't_lin', capacity: 40, status: 'PUBLISHED',
      publishStatus: 'PUBLISHED', version: 1
    },
    {
      classId: 'cls_adm_2402', classNo: 'XZ-2024-ACC-01', className: '2024 级会计 1 班',
      classType: 'ADMIN', term, campusId: 'c_bc', departmentId: 'd_eco', majorCode: 'm_acc',
      grade: grades[2], headTeacherId: 't_chen', capacity: 44, status: 'CLOSED',
      publishStatus: 'PUBLISHED', version: 2
    }
  ]

  const students = [
    {
      studentId: 'stu_1001', studentNo: '2026YL010001', name: '秦川', gender: 'MALE',
      birthDate: `${startYear - 3}-01-14`, idCardMasked: '3301**********0733',
      phoneMasked: '138****0349', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      majorName: '计算机应用技术', classId: 'cls_adm_2601', className: '2026 级计算机 1 班',
      grade: grades[0], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: offsetDate(-20), expectedGraduationDate: `${startYear + 3}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'REGISTERED',
      sourceType: 'ADMISSION', version: 1, createdAt: offsetDateTime(-20)
    },
    {
      studentId: 'stu_1002', studentNo: '2026DH020001', name: '苏晚', gender: 'FEMALE',
      birthDate: `${startYear - 3}-10-30`, idCardMasked: '3306**********2021',
      phoneMasked: '136****7854', campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      majorName: '学前教育', classId: 'cls_adm_2602', className: '2026 级学前 1 班',
      grade: grades[0], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: offsetDate(-12), expectedGraduationDate: `${startYear + 3}-06-30`,
      status: 'ENROLLED', feeStatus: 'PARTIAL', term, registrationStatus: 'REGISTERED',
      sourceType: 'ADMISSION', version: 2, createdAt: offsetDateTime(-12)
    },
    {
      studentId: 'stu_1003', studentNo: '2026YL010003', name: '周聿', gender: 'MALE',
      birthDate: `${startYear - 3}-04-25`, idCardMasked: '3301**********6689',
      phoneMasked: '137****5528', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      majorName: '计算机应用技术', classId: '', className: '',
      grade: grades[0], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: offsetDate(-10), expectedGraduationDate: `${startYear + 3}-06-30`,
      status: 'ENROLLED', feeStatus: 'ARREARS', term, registrationStatus: 'UNREGISTERED',
      sourceType: 'ADMISSION', version: 1, createdAt: offsetDateTime(-10)
    },
    {
      studentId: 'stu_1004', studentNo: '2025YL010004', name: '顾青禾', gender: 'FEMALE',
      birthDate: `${startYear - 4}-04-12`, idCardMasked: '3301**********2417',
      phoneMasked: '138****6214', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      majorName: '计算机应用技术', classId: 'cls_adm_2501', className: '2025 级计算机 1 班',
      grade: grades[1], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 1}-09-01`, expectedGraduationDate: `${startYear + 2}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'REGISTERED',
      sourceType: 'IMPORT', version: 1, createdAt: offsetDateTime(-300)
    },
    {
      studentId: 'stu_1005', studentNo: '2025YL020005', name: '江照', gender: 'MALE',
      birthDate: `${startYear - 4}-09-03`, idCardMasked: '3302**********5412',
      phoneMasked: '139****8832', campusId: 'c_yl', departmentId: 'd_eco', majorCode: 'm_acc',
      majorName: '大数据与会计', classId: 'cls_adm_2502', className: '2025 级会计 1 班',
      grade: grades[1], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 1}-09-01`, expectedGraduationDate: `${startYear + 2}-06-30`,
      status: 'SUSPENDED', feeStatus: 'PARTIAL', term, registrationStatus: 'DEFERRED',
      sourceType: 'IMPORT', version: 3, createdAt: offsetDateTime(-290)
    },
    {
      studentId: 'stu_1006', studentNo: '2025DH030006', name: '许南枝', gender: 'FEMALE',
      birthDate: `${startYear - 4}-02-19`, idCardMasked: '3306**********1288',
      phoneMasked: '137****4091', campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      majorName: '学前教育', classId: 'cls_adm_2602', className: '2026 级学前 1 班',
      grade: grades[1], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 1}-09-01`, expectedGraduationDate: `${startYear + 2}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'REGISTERED',
      sourceType: 'IMPORT', version: 1, createdAt: offsetDateTime(-280)
    },
    {
      studentId: 'stu_1007', studentNo: '2024BC040007', name: '温言', gender: 'MALE',
      birthDate: `${startYear - 5}-11-21`, idCardMasked: '3305**********7602',
      phoneMasked: '136****7150', campusId: 'c_bc', departmentId: 'd_art', majorCode: 'm_design',
      majorName: '视觉传达设计', classId: 'cls_adm_2401', className: '2024 级设计 1 班',
      grade: grades[2], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 2}-09-01`, expectedGraduationDate: `${startYear + 1}-06-30`,
      status: 'ENROLLED', feeStatus: 'ARREARS', term, registrationStatus: 'REGISTERED',
      sourceType: 'IMPORT', version: 2, createdAt: offsetDateTime(-640)
    },
    {
      studentId: 'stu_1008', studentNo: '2024YL010008', name: '陆星野', gender: 'MALE',
      birthDate: `${startYear - 5}-07-08`, idCardMasked: '3301**********0934',
      phoneMasked: '135****2287', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      majorName: '计算机应用技术', classId: 'cls_adm_2501', className: '2025 级计算机 1 班',
      grade: grades[2], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 2}-09-01`, expectedGraduationDate: `${startYear + 1}-06-30`,
      status: 'WITHDRAWN', feeStatus: 'ARREARS', term, registrationStatus: 'UNREGISTERED',
      sourceType: 'IMPORT', version: 4, createdAt: offsetDateTime(-650)
    },
    {
      studentId: 'stu_1009', studentNo: '2023DH030009', name: '叶知秋', gender: 'FEMALE',
      birthDate: `${startYear - 6}-12-01`, idCardMasked: '3306**********3320',
      phoneMasked: '138****9902', campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      majorName: '学前教育', classId: '', className: '',
      grade: grades[3], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 3}-09-01`, expectedGraduationDate: `${startYear}-06-30`,
      actualGraduationDate: `${startYear}-06-28`, status: 'GRADUATED', feeStatus: 'CLEAR',
      term, registrationStatus: 'REGISTERED', sourceType: 'IMPORT', version: 5,
      createdAt: offsetDateTime(-1000)
    },
    {
      studentId: 'stu_1010', studentNo: '2024BC020010', name: '白露', gender: 'FEMALE',
      birthDate: `${startYear - 5}-05-16`, idCardMasked: '3303**********6155',
      phoneMasked: '137****3618', campusId: 'c_bc', departmentId: 'd_eco', majorCode: 'm_acc',
      majorName: '大数据与会计', classId: 'cls_adm_2402', className: '2024 级会计 1 班',
      grade: grades[2], level: 'HIGHER_VOCATIONAL', studyForm: 'PART_TIME',
      enrollmentDate: `${startYear - 2}-09-01`, expectedGraduationDate: `${startYear + 1}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'REGISTERED',
      sourceType: 'IMPORT', version: 1, createdAt: offsetDateTime(-620)
    },
    {
      studentId: 'stu_1011', studentNo: '2025YL040011', name: '程亦然', gender: 'MALE',
      birthDate: `${startYear - 4}-03-28`, idCardMasked: '3304**********8471',
      phoneMasked: '134****6620', campusId: 'c_yl', departmentId: 'd_art', majorCode: 'm_design',
      majorName: '视觉传达设计', classId: 'cls_adm_2401', className: '2024 级设计 1 班',
      grade: grades[1], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 1}-09-01`, expectedGraduationDate: `${startYear + 2}-06-30`,
      status: 'ENROLLED', feeStatus: 'PARTIAL', term, registrationStatus: 'REGISTERED',
      sourceType: 'IMPORT', version: 1, createdAt: offsetDateTime(-310)
    },
    {
      studentId: 'stu_1012', studentNo: '2026YL010012', name: '沈砚', gender: 'MALE',
      birthDate: `${startYear - 3}-08-09`, idCardMasked: '3301**********4108',
      phoneMasked: '139****1176', campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs',
      majorName: '计算机应用技术', classId: 'cls_adm_2601', className: '2026 级计算机 1 班',
      grade: grades[0], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: offsetDate(-8), expectedGraduationDate: `${startYear + 3}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'REGISTERED',
      sourceType: 'ADMISSION', version: 1, createdAt: offsetDateTime(-8)
    },
    {
      studentId: 'stu_1013', studentNo: '2025DH030013', name: '林疏', gender: 'FEMALE',
      birthDate: `${startYear - 4}-06-06`, idCardMasked: '3305**********9510',
      phoneMasked: '135****4471', campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu',
      majorName: '学前教育', classId: 'cls_adm_2602', className: '2026 级学前 1 班',
      grade: grades[1], level: 'HIGHER_VOCATIONAL', studyForm: 'ONLINE',
      enrollmentDate: `${startYear - 1}-09-01`, expectedGraduationDate: `${startYear + 2}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'UNREGISTERED',
      sourceType: 'IMPORT', version: 1, createdAt: offsetDateTime(-260)
    },
    {
      studentId: 'stu_1014', studentNo: '2023BC020014', name: '何知微', gender: 'FEMALE',
      birthDate: `${startYear - 6}-02-11`, idCardMasked: '3303**********7015',
      phoneMasked: '138****3306', campusId: 'c_bc', departmentId: 'd_eco', majorCode: 'm_acc',
      majorName: '大数据与会计', classId: 'cls_adm_2402', className: '2024 级会计 1 班',
      grade: grades[3], level: 'HIGHER_VOCATIONAL', studyForm: 'FULL_TIME',
      enrollmentDate: `${startYear - 3}-09-01`, expectedGraduationDate: `${startYear}-06-30`,
      status: 'ENROLLED', feeStatus: 'CLEAR', term, registrationStatus: 'REGISTERED',
      sourceType: 'IMPORT', version: 2, createdAt: offsetDateTime(-980)
    }
  ]

  const statusChanges = [
    {
      statusChangeId: 'chg_1001', changeNo: `STC${currentYear}0001`, studentId: 'stu_1005',
      studentNo: '2025YL020005', changeType: 'SUSPEND', applyDate: offsetDate(-30),
      effectiveDate: offsetDate(-20), effectiveAt: offsetDateTime(-20), term,
      fromStatus: 'ENROLLED', toStatus: 'SUSPENDED', fromMajor: 'm_acc', toMajor: 'm_acc',
      fromClassId: 'cls_adm_2502', toClassId: 'cls_adm_2502', approvalStatus: 'EFFECTIVE',
      suspendReason: '健康原因', expectedResumeDate: offsetDate(180),
      reason: '因健康原因申请休学一学期，附三甲医院证明。',
      approvalChain: [
        { node: '院系初审', approverId: 't_chen', approverName: '陈知远', decision: 'APPROVED', comment: '情况属实', at: offsetDateTime(-26) },
        { node: '学籍终审', approverId: 'edu_reg', approverName: '学籍管理员', decision: 'APPROVED', comment: '同意休学', at: offsetDateTime(-22) }
      ],
      version: 3
    },
    {
      statusChangeId: 'chg_1002', changeNo: `STC${currentYear}0002`, studentId: 'stu_1004',
      studentNo: '2025YL010004', changeType: 'MAJOR_TRANSFER', applyDate: offsetDate(-3),
      effectiveDate: offsetDate(10), effectiveAt: offsetDateTime(10), term,
      fromStatus: 'ENROLLED', toStatus: 'ENROLLED', fromMajor: 'm_cs', toMajor: 'm_acc',
      fromDepartmentId: 'd_info', toDepartmentId: 'd_eco',
      fromClassId: 'cls_adm_2501', toClassId: 'cls_adm_2502', approvalStatus: 'PENDING',
      reason: '对会计专业方向更感兴趣，已通过转专业笔试。', approvalChain: [], version: 1
    },
    {
      statusChangeId: 'chg_1003', changeNo: `STC${currentYear}0003`, studentId: 'stu_1008',
      studentNo: '2024YL010008', changeType: 'WITHDRAW', applyDate: offsetDate(-12),
      effectiveDate: offsetDate(-5), effectiveAt: offsetDateTime(-5), term,
      fromStatus: 'ENROLLED', toStatus: 'WITHDRAWN', fromMajor: 'm_cs', toMajor: 'm_cs',
      fromClassId: 'cls_adm_2501', toClassId: '', approvalStatus: 'EFFECTIVE',
      withdrawReason: 'PERSONAL', reason: '个人原因申请退学，家长已签字确认。',
      approvalChain: [
        { node: '班主任', approverId: 't_li', approverName: '李慕白', decision: 'APPROVED', comment: '已沟通', at: offsetDateTime(-9) },
        { node: '学籍终审', approverId: 'edu_reg', approverName: '学籍管理员', decision: 'APPROVED', comment: '同意退学', at: offsetDateTime(-6) }
      ],
      version: 4
    },
    {
      statusChangeId: 'chg_1004', changeNo: `STC${currentYear}0004`, studentId: 'stu_1002',
      studentNo: '2026DH020001', changeType: 'CLASS_ADJUST', applyDate: offsetDate(-1),
      effectiveDate: offsetDate(3), effectiveAt: offsetDateTime(3), term,
      fromStatus: 'ENROLLED', toStatus: 'ENROLLED', fromMajor: 'm_edu', toMajor: 'm_edu',
      fromClassId: 'cls_adm_2602', toClassId: 'cls_adm_2602', approvalStatus: 'PENDING',
      reason: '调整至走读班级管理。', approvalChain: [], version: 1
    }
  ]

  const courses = [
    {
      courseId: 'crs_cs101', courseCode: 'CS101', name: '程序设计基础', credits: 4,
      totalHours: 64, theoryHours: 48, practiceHours: 16, courseType: 'REQUIRED',
      assessmentType: 'EXAM', departmentId: 'd_info', isActive: true, version: 2
    },
    {
      courseId: 'crs_cs201', courseCode: 'CS201', name: '数据结构与算法', credits: 4,
      totalHours: 64, theoryHours: 40, practiceHours: 24, courseType: 'REQUIRED',
      assessmentType: 'EXAM', departmentId: 'd_info', isActive: true, version: 1
    },
    {
      courseId: 'crs_cs301', courseCode: 'CS301', name: 'Web 应用开发', credits: 3,
      totalHours: 48, theoryHours: 16, practiceHours: 32, courseType: 'PRACTICE',
      assessmentType: 'CHECK', departmentId: 'd_info', isActive: true, version: 1
    },
    {
      courseId: 'crs_acc101', courseCode: 'ACC101', name: '基础会计', credits: 4,
      totalHours: 64, theoryHours: 48, practiceHours: 16, courseType: 'REQUIRED',
      assessmentType: 'EXAM', departmentId: 'd_eco', isActive: true, version: 1
    },
    {
      courseId: 'crs_acc201', courseCode: 'ACC201', name: '智能财务核算', credits: 3,
      totalHours: 48, theoryHours: 32, practiceHours: 16, courseType: 'REQUIRED',
      assessmentType: 'EXAM', departmentId: 'd_eco', isActive: true, version: 1
    },
    {
      courseId: 'crs_edu101', courseCode: 'EDU101', name: '学前教育学', credits: 3,
      totalHours: 48, theoryHours: 40, practiceHours: 8, courseType: 'REQUIRED',
      assessmentType: 'EXAM', departmentId: 'd_edu', isActive: true, version: 1
    },
    {
      courseId: 'crs_des101', courseCode: 'DES101', name: '设计素描', credits: 3,
      totalHours: 48, theoryHours: 12, practiceHours: 36, courseType: 'PRACTICE',
      assessmentType: 'CHECK', departmentId: 'd_art', isActive: true, version: 1
    },
    {
      courseId: 'crs_pub101', courseCode: 'PUB101', name: '大学英语', credits: 2,
      totalHours: 32, theoryHours: 32, practiceHours: 0, courseType: 'PUBLIC',
      assessmentType: 'EXAM', departmentId: 'd_edu', isActive: true, version: 1
    },
    {
      courseId: 'crs_pub102', courseCode: 'PUB102', name: '体育与健康', credits: 1,
      totalHours: 32, theoryHours: 4, practiceHours: 28, courseType: 'PUBLIC',
      assessmentType: 'CHECK', departmentId: 'd_edu', isActive: true, version: 1
    },
    {
      courseId: 'crs_old101', courseCode: 'OLD101', name: '办公自动化（停用）', credits: 2,
      totalHours: 32, theoryHours: 16, practiceHours: 16, courseType: 'ELECTIVE',
      assessmentType: 'CHECK', departmentId: 'd_info', isActive: false, version: 2
    }
  ]

  const teachingPlans = [
    {
      planId: 'tp_cs101_2601', planNo: `TP${currentYear}0001`, term, schoolYear,
      courseId: 'crs_cs101', courseName: '程序设计基础', departmentId: 'd_info',
      majorCode: 'm_cs', grade: grades[0], credits: 4, totalHours: 64, weeklyHours: 4,
      startWeek: 1, endWeek: 16, weekPattern: 'ALL', teacherId: 't_wang', teacherName: '王砚秋',
      status: 'ACTIVE', version: 2
    },
    {
      planId: 'tp_cs201_2501', planNo: `TP${currentYear}0002`, term, schoolYear,
      courseId: 'crs_cs201', courseName: '数据结构与算法', departmentId: 'd_info',
      majorCode: 'm_cs', grade: grades[1], credits: 4, totalHours: 64, weeklyHours: 4,
      startWeek: 1, endWeek: 16, weekPattern: 'ALL', teacherId: 't_li', teacherName: '李慕白',
      status: 'APPROVED', version: 1
    },
    {
      planId: 'tp_cs301_2401', planNo: `TP${currentYear}0003`, term, schoolYear,
      courseId: 'crs_cs301', courseName: 'Web 应用开发', departmentId: 'd_info',
      majorCode: 'm_cs', grade: grades[2], credits: 3, totalHours: 48, weeklyHours: 4,
      startWeek: 1, endWeek: 12, weekPattern: 'ODD', teacherId: 't_wang', teacherName: '王砚秋',
      status: 'PENDING', version: 1
    },
    {
      planId: 'tp_acc101_2501', planNo: `TP${currentYear}0004`, term, schoolYear,
      courseId: 'crs_acc101', courseName: '基础会计', departmentId: 'd_eco',
      majorCode: 'm_acc', grade: grades[1], credits: 4, totalHours: 64, weeklyHours: 4,
      startWeek: 1, endWeek: 16, weekPattern: 'ALL', teacherId: 't_chen', teacherName: '陈知远',
      status: 'ACTIVE', version: 1
    },
    {
      planId: 'tp_edu101_2601', planNo: `TP${currentYear}0005`, term, schoolYear,
      courseId: 'crs_edu101', courseName: '学前教育学', departmentId: 'd_edu',
      majorCode: 'm_edu', grade: grades[0], credits: 3, totalHours: 48, weeklyHours: 4,
      startWeek: 1, endWeek: 12, weekPattern: 'ALL', teacherId: 't_zhao', teacherName: '赵清和',
      status: 'ACTIVE', version: 1
    },
    {
      planId: 'tp_des101_2401', planNo: `TP${currentYear}0006`, term, schoolYear,
      courseId: 'crs_des101', courseName: '设计素描', departmentId: 'd_art',
      majorCode: 'm_design', grade: grades[2], credits: 3, totalHours: 48, weeklyHours: 4,
      startWeek: 1, endWeek: 12, weekPattern: 'ALL', teacherId: 't_lin', teacherName: '林见鹿',
      status: 'DRAFT', version: 1
    },
    {
      planId: 'tp_pub101_2601', planNo: `TP${currentYear}0007`, term, schoolYear,
      courseId: 'crs_pub101', courseName: '大学英语', departmentId: 'd_edu',
      majorCode: '', grade: grades[0], credits: 2, totalHours: 32, weeklyHours: 2,
      startWeek: 1, endWeek: 16, weekPattern: 'ALL', teacherId: 't_he', teacherName: '何叙',
      status: 'APPROVED', version: 1
    },
    {
      planId: 'tp_pub102_2601', planNo: `TP${currentYear}0008`, term, schoolYear,
      courseId: 'crs_pub102', courseName: '体育与健康', departmentId: 'd_edu',
      majorCode: '', grade: grades[0], credits: 1, totalHours: 32, weeklyHours: 2,
      startWeek: 1, endWeek: 16, weekPattern: 'ALL', teacherId: 't_he', teacherName: '何叙',
      status: 'PENDING', version: 1
    }
  ]

  const classes = [
    ...classSeeds,
    {
      classId: 'cls_tp_cs101', classNo: `JX-${term}-CS101-01`, className: '程序设计基础 · 26 计算机 1 班',
      classType: 'TEACHING', term, courseId: 'crs_cs101', courseName: '程序设计基础',
      teachingPlanId: 'tp_cs101_2601', teacherId: 't_wang', teacherName: '王砚秋',
      campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs', grade: grades[0],
      capacity: 45, studentCount: 40, status: 'OPEN', publishStatus: 'UNPUBLISHED', version: 1
    },
    {
      classId: 'cls_tp_cs201', classNo: `JX-${term}-CS201-01`, className: '数据结构 · 25 计算机 1 班',
      classType: 'TEACHING', term, courseId: 'crs_cs201', courseName: '数据结构与算法',
      teachingPlanId: 'tp_cs201_2501', teacherId: 't_li', teacherName: '李慕白',
      campusId: 'c_yl', departmentId: 'd_info', majorCode: 'm_cs', grade: grades[1],
      capacity: 45, studentCount: 42, status: 'OPEN', publishStatus: 'PUBLISHED', version: 1
    },
    {
      classId: 'cls_tp_acc101', classNo: `JX-${term}-ACC101-01`, className: '基础会计 · 25 会计 1 班',
      classType: 'TEACHING', term, courseId: 'crs_acc101', courseName: '基础会计',
      teachingPlanId: 'tp_acc101_2501', teacherId: 't_chen', teacherName: '陈知远',
      campusId: 'c_yl', departmentId: 'd_eco', majorCode: 'm_acc', grade: grades[1],
      capacity: 48, studentCount: 46, status: 'OPEN', publishStatus: 'PUBLISHED', version: 1
    },
    {
      classId: 'cls_tp_edu101', classNo: `JX-${term}-EDU101-01`, className: '学前教育学 · 26 学前 1 班',
      classType: 'TEACHING', term, courseId: 'crs_edu101', courseName: '学前教育学',
      teachingPlanId: 'tp_edu101_2601', teacherId: 't_zhao', teacherName: '赵清和',
      campusId: 'c_dh', departmentId: 'd_edu', majorCode: 'm_edu', grade: grades[0],
      capacity: 42, studentCount: 38, status: 'OPEN', publishStatus: 'UNPUBLISHED', version: 1
    }
  ]

  const scheduleSeeds = [
    ['sch_1001', 'cls_tp_cs101', 1, 1, 2], ['sch_1002', 'cls_tp_cs201', 1, 3, 4],
    ['sch_1003', 'cls_tp_acc101', 2, 1, 2], ['sch_1004', 'cls_tp_edu101', 2, 3, 4],
    ['sch_1005', 'cls_tp_cs101', 2, 3, 4], ['sch_1006', 'cls_tp_cs201', 3, 1, 2],
    ['sch_1007', 'cls_tp_acc101', 3, 3, 4], ['sch_1008', 'cls_tp_edu101', 3, 3, 4],
    ['sch_1009', 'cls_tp_cs101', 4, 5, 6], ['sch_1010', 'cls_tp_cs201', 4, 7, 8],
    ['sch_1011', 'cls_tp_acc101', 5, 1, 2], ['sch_1012', 'cls_tp_edu101', 5, 3, 4]
  ]
  const schedules = scheduleSeeds.map(([scheduleId, classId, weekday, periodStart, periodEnd], index) => {
    const klass = classes.find(item => item.classId === classId)
    const room = rooms.find(item => item.campusId === klass.campusId)
    const weekPattern = index === 7 ? 'EVEN' : index === 6 ? 'ODD' : 'ALL'
    return {
      scheduleId,
      scheduleNo: `SCH-${term}-${sequence(index + 1)}`,
      term, classId, className: klass.className, courseId: klass.courseId,
      courseName: klass.courseName, teacherId: klass.teacherId, teacherName: klass.teacherName,
      campusId: klass.campusId, roomId: room?.roomId || '', roomName: room?.name || '',
      roomCapacity: room?.capacity || 0, weekday, periodStart, periodEnd,
      weekStart: 1, weekEnd: 16, weekPattern, weekSet: [],
      status: index === 9 ? 'ADJUSTED' : 'PUBLISHED',
      conflictStatus: 'NONE', supersedesScheduleId: '', supersededBy: index === 9 ? 'sch_1013' : '',
      adjustReason: '', publishedAt: offsetDateTime(-15), version: 1
    }
  })
  // 教师冲突示例：同一教师、同一时段、周次重叠 → DETECTED
  const conflictBase = schedules.find(item => item.scheduleId === 'sch_1004')
  const conflictCopy = schedules.find(item => item.scheduleId === 'sch_1005')
  conflictBase.teacherId = 't_zhao'
  conflictBase.teacherName = '赵清和'
  conflictBase.conflictStatus = 'DETECTED'
  conflictCopy.teacherId = 't_zhao'
  conflictCopy.teacherName = '赵清和'
  conflictCopy.conflictStatus = 'DETECTED'
  // EAM 不可用示例：仅填写文字教室，允许发布但需人工确认
  const skipped = schedules.find(item => item.scheduleId === 'sch_1012')
  skipped.roomId = ''
  skipped.roomName = ''
  skipped.roomText = '东湖报告厅（待 EAM 校验）'
  skipped.conflictStatus = 'SKIPPED_EAM_UNAVAILABLE'
  schedules.push({
    scheduleId: 'sch_1013', scheduleNo: `SCH-${term}-0013`, term,
    classId: 'cls_tp_cs201', className: '数据结构 · 25 计算机 1 班', courseId: 'crs_cs201',
    courseName: '数据结构与算法', teacherId: 't_li', teacherName: '李慕白', campusId: 'c_yl',
    roomId: 'r_yl_a203', roomName: '云麓 A203', roomCapacity: 48, weekday: 4,
    periodStart: 7, periodEnd: 8, weekStart: 1, weekEnd: 16, weekPattern: 'ALL',
    weekSet: [], status: 'PUBLISHED', conflictStatus: 'NONE',
    supersedesScheduleId: 'sch_1010', supersededBy: '', adjustReason: '教师出差，调整至周四 7-8 节',
    publishedAt: offsetDateTime(-2), version: 2
  })

  const academicExams = [
    {
      examId: 'exam_1001', examNo: `EXM${currentYear}0001`, term, courseId: 'crs_cs101',
      courseName: '程序设计基础', classId: 'cls_tp_cs101', className: '程序设计基础 · 26 计算机 1 班',
      examType: 'FINAL', examDate: offsetDate(45), startTime: '09:00', endTime: '11:00',
      roomId: 'r_yl_a101', roomText: '云麓 A101', invigilatorIds: ['t_li', 't_he'],
      studentCount: 40, status: 'PUBLISHED'
    },
    {
      examId: 'exam_1002', examNo: `EXM${currentYear}0002`, term, courseId: 'crs_acc101',
      courseName: '基础会计', classId: 'cls_tp_acc101', className: '基础会计 · 25 会计 1 班',
      examType: 'MIDTERM', examDate: offsetDate(20), startTime: '14:00', endTime: '16:00',
      roomId: 'r_yl_b302', roomText: '云麓 B302', invigilatorIds: ['t_chen'],
      studentCount: 46, status: 'PLANNED'
    },
    {
      examId: 'exam_1003', examNo: `EXM${currentYear}0003`, term, courseId: 'crs_edu101',
      courseName: '学前教育学', classId: 'cls_tp_edu101', className: '学前教育学 · 26 学前 1 班',
      examType: 'FINAL', examDate: offsetDate(50), startTime: '09:00', endTime: '11:00',
      roomId: 'r_dh_a201', roomText: '东湖 A201', invigilatorIds: ['t_zhao'],
      studentCount: 38, status: 'PLANNED'
    }
  ]

  const billSpecs = [
    ['bill_1001', 'stu_1001', 'PAID', 8000, 8000, 0],
    ['bill_1002', 'stu_1002', 'PARTIALLY_PAID', 7400, 4000, 0],
    ['bill_1003', 'stu_1003', 'OVERDUE', 7600, 0, 0],
    ['bill_1004', 'stu_1004', 'PAID', 8000, 8000, 0],
    ['bill_1005', 'stu_1005', 'PARTIALLY_PAID', 7000, 3500, 0],
    ['bill_1006', 'stu_1006', 'PAID', 7400, 7400, 0],
    ['bill_1007', 'stu_1007', 'OVERDUE', 6600, 0, 0],
    ['bill_1008', 'stu_1008', 'PARTIALLY_REFUNDED', 8000, 8000, 3000],
    ['bill_1009', 'stu_1009', 'PAID', 7400, 7400, 0],
    ['bill_1010', 'stu_1010', 'PAID', 7000, 7000, 0],
    ['bill_1011', 'stu_1011', 'PARTIALLY_PAID', 8000, 2000, 0],
    ['bill_1012', 'stu_1012', 'PAID', 8000, 8000, 0],
    ['bill_1013', 'stu_1013', 'ISSUED', 7400, 0, 0],
    ['bill_1014', 'stu_1014', 'PAID', 7000, 7000, 0],
    ['bill_adv_1001', '', 'ISSUED', 5000, 0, 0],
    ['bill_adv_1002', 'stu_1002', 'PAID', 4500, 4500, 0],
    ['bill_adv_1003', 'stu_1001', 'PAID', 5000, 5000, 0],
    ['bill_adv_1004', 'stu_1003', 'PAID', 5000, 5000, 0]
  ]

  const bills = billSpecs.map(([billId, studentId, status, total, paid, refunded], index) => {
    const student = students.find(item => item.studentId === studentId)
    const isAdvance = billId.startsWith('bill_adv')
    const payable = total
    const tuition = isAdvance ? total : total - 1200
    const lines = [
      {
        billLineId: `${billId}_l1`, lineNo: 1, feeItemId: isAdvance ? 'fi_tuition_cs' : 'fi_tuition_cs',
        itemName: isAdvance ? '录取定金' : '专业学费', feeType: 'TUITION',
        quantity: 1, unitPrice: tuition, amount: tuition, reductionAmount: 0,
        payableAmount: tuition, refundRuleCode: 'BY_COURSE_HOURS'
      }
    ]
    if (!isAdvance) {
      lines.push({
        billLineId: `${billId}_l2`, lineNo: 2, feeItemId: 'fi_accommodation',
        itemName: '学生公寓住宿费', feeType: 'ACCOMMODATION', quantity: 1,
        unitPrice: 1200, amount: 1200, reductionAmount: 0, payableAmount: 1200,
        refundRuleCode: 'BY_TERM_RATIO'
      })
    }
    return {
      billId,
      billNo: `TBL${currentYear}${sequence(index + 1, 5)}`,
      studentId: studentId || '',
      studentNo: student?.studentNo || '',
      applicantRef: isAdvance ? `offer_${sequence(index - 13)}` : '',
      campusId: student?.campusId || 'c_yl',
      departmentId: student?.departmentId || 'd_info',
      majorCode: student?.majorCode || 'm_cs',
      grade: student?.grade || grades[0],
      term,
      billType: isAdvance ? 'ONE_TIME' : 'TERM',
      totalAmount: total,
      reductionAmount: 0,
      payableAmount: payable,
      paidAmount: paid,
      refundedAmount: refunded,
      status,
      paymentStatus: status === 'PAID' ? 'PAID' : status === 'PARTIALLY_PAID' ? 'PARTIALLY_PAID'
        : status === 'PARTIALLY_REFUNDED' ? 'PARTIALLY_REFUNDED'
          : status === 'REFUNDED' ? 'REFUNDED' : 'UNPAID',
      dueDate: offsetDate(isAdvance ? 5 : 15),
      issuedAt: offsetDateTime(isAdvance ? -5 : -25),
      batchNo: isAdvance ? '' : `BB${schoolYear.replace('-', '')}`,
      sourceType: isAdvance ? 'ADMISSION' : 'TERM',
      arInvoiceId: '',
      arSyncStatus: 'SYNCED',
      currency: 'CNY',
      version: 2,
      lines,
      studentName: student?.name || '招生考生'
    }
  })

  const payments = [
    {
      paymentId: 'pay_1001', paymentNo: `TPY${currentYear}0001`, billId: 'bill_1001',
      studentId: 'stu_1001', studentNo: '2026YL010001', amount: 8000, currency: 'CNY',
      channel: 'POS', channelTradeNo: 'POS202612200001', paidAt: offsetDateTime(-18),
      status: 'SUCCESS', batchNo: '', receiptNo: `FS${currentYear}0001`,
      receiptStatus: 'ISSUED', operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_1002', paymentNo: `TPY${currentYear}0002`, billId: 'bill_1004',
      studentId: 'stu_1004', studentNo: '2025YL010004', amount: 8000, currency: 'CNY',
      channel: 'BANK_TRANSFER', channelTradeNo: 'BANK202612200002', paidAt: offsetDateTime(-16),
      status: 'SUCCESS', batchNo: '', receiptNo: '', receiptStatus: 'NONE',
      operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_1003', paymentNo: `TPY${currentYear}0003`, billId: 'bill_1006',
      studentId: 'stu_1006', studentNo: '2025DH030006', amount: 7400, currency: 'CNY',
      channel: 'AGGREGATE', channelTradeNo: 'AGG202612200003', paidAt: offsetDateTime(-15),
      status: 'SUCCESS', batchNo: '', receiptNo: `FS${currentYear}0003`,
      receiptStatus: 'ISSUED', operatorName: '聚合支付'
    },
    {
      paymentId: 'pay_adv_1002', paymentNo: `TPY${currentYear}0010`, billId: 'bill_adv_1002',
      studentId: 'stu_1002', studentNo: '2026DH020001', amount: 4500, currency: 'CNY',
      channel: 'POS', channelTradeNo: 'POS202612200010', paidAt: offsetDateTime(-12),
      status: 'SUCCESS', batchNo: '', receiptNo: '', receiptStatus: 'NONE',
      operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_adv_1003', paymentNo: `TPY${currentYear}0011`, billId: 'bill_adv_1003',
      studentId: 'stu_1001', studentNo: '2026YL010001', amount: 5000, currency: 'CNY',
      channel: 'BANK_TRANSFER', channelTradeNo: 'BANK202612200011', paidAt: offsetDateTime(-22),
      status: 'SUCCESS', batchNo: '', receiptNo: '', receiptStatus: 'NONE',
      operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_adv_1004', paymentNo: `TPY${currentYear}0012`, billId: 'bill_adv_1004',
      studentId: 'stu_1003', studentNo: '2026YL010003', amount: 5000, currency: 'CNY',
      channel: 'POS', channelTradeNo: 'POS202612200012', paidAt: offsetDateTime(-10),
      status: 'SUCCESS', batchNo: '', receiptNo: '', receiptStatus: 'NONE',
      operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_1004', paymentNo: `TPY${currentYear}0004`, billId: 'bill_1002',
      studentId: 'stu_1002', studentNo: '2026DH020001', amount: 4000, currency: 'CNY',
      channel: 'POS', channelTradeNo: 'POS202612200004', paidAt: offsetDateTime(-9),
      status: 'SUCCESS', batchNo: '', receiptNo: '', receiptStatus: 'NONE',
      operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_1005', paymentNo: `TPY${currentYear}0005`, billId: 'bill_1005',
      studentId: 'stu_1005', studentNo: '2025YL020005', amount: 3500, currency: 'CNY',
      channel: 'BATCH_DEDUCT', channelTradeNo: 'BD202612200005', paidAt: offsetDateTime(-8),
      status: 'SUCCESS', batchNo: `BD${schoolYear.replace('-', '')}01`, receiptNo: '',
      receiptStatus: 'NONE', operatorName: '批量代扣'
    },
    {
      paymentId: 'pay_1006', paymentNo: `TPY${currentYear}0006`, billId: 'bill_1008',
      studentId: 'stu_1008', studentNo: '2024YL010008', amount: 8000, currency: 'CNY',
      channel: 'CASH', channelTradeNo: '', paidAt: offsetDateTime(-60),
      status: 'SUCCESS', batchNo: '', receiptNo: `FS${currentYear}0006`,
      receiptStatus: 'RED_FLUSHED', operatorName: '收费员 · 陈露'
    },
    {
      paymentId: 'pay_1007', paymentNo: `TPY${currentYear}0007`, billId: 'bill_1011',
      studentId: 'stu_1011', studentNo: '2025YL040011', amount: 2000, currency: 'CNY',
      channel: 'AGGREGATE', channelTradeNo: 'AGG202612200007', paidAt: offsetDateTime(-7),
      status: 'SUCCESS', batchNo: '', receiptNo: '', receiptStatus: 'NONE',
      operatorName: '聚合支付'
    },
    {
      paymentId: 'pay_1008', paymentNo: `TPY${currentYear}0008`, billId: 'bill_1003',
      studentId: 'stu_1003', studentNo: '2026YL010003', amount: 7600, currency: 'CNY',
      channel: 'BATCH_DEDUCT', channelTradeNo: 'BD202612200008', paidAt: offsetDateTime(-6),
      status: 'FAILED', batchNo: `BD${schoolYear.replace('-', '')}01`,
      failCode: 'INSUFFICIENT_FUNDS', failReason: '银行卡余额不足', receiptNo: '',
      receiptStatus: 'NONE', operatorName: '批量代扣'
    }
  ]

  const refunds = [
    {
      refundId: 'ref_1001', refundNo: `TRF${currentYear}0001`, billId: 'bill_1008',
      studentId: 'stu_1008', studentNo: '2024YL010008', term, refundType: 'WITHDRAW',
      calcMode: 'BY_TERM_RATIO', baseAmount: 8000, consumedHours: 0, totalHours: 320,
      refundRatio: 0.375, refundAmount: 3000, deductedAmount: 5000,
      effectiveDate: offsetDate(-5), status: 'PAID',
      approvalChain: [
        { level: 1, node: '财务复核', approverId: 'fin_lead', approverName: '财务主任 · 沈岚', decision: 'APPROVED', comment: '折算无误', at: offsetDateTime(-7) },
        { level: 2, node: '校领导审批', approverId: 'edu_vp', approverName: '分管副校长 · 顾行', decision: 'APPROVED', comment: '同意', at: offsetDateTime(-6) }
      ],
      originalPaymentId: 'pay_1006', payeeChannel: 'ORIGINAL',
      payeeAccountMasked: '**** **** **** 6621', invoiceAction: 'RED_FLUSH',
      invoiceNo: `FS${currentYear}0006`, paidAt: offsetDateTime(-4), voucherNo: `RF${currentYear}0001`,
      version: 4
    },
    {
      refundId: 'ref_1002', refundNo: `TRF${currentYear}0002`, billId: 'bill_1002',
      studentId: 'stu_1002', studentNo: '2026DH020001', term, refundType: 'COURSE_DROP',
      calcMode: 'BY_COURSE_HOURS', baseAmount: 7400, consumedHours: 40, totalHours: 320,
      refundRatio: 0.875, refundAmount: 1750, deductedAmount: 250,
      effectiveDate: offsetDate(-1), status: 'PENDING_APPROVAL',
      approvalChain: [], originalPaymentId: 'pay_1004', payeeChannel: 'ORIGINAL',
      payeeAccountMasked: '**** **** **** 3310', invoiceAction: 'NONE', invoiceNo: '',
      paidAt: '', voucherNo: '', version: 1
    },
    {
      refundId: 'ref_1003', refundNo: `TRF${currentYear}0003`, billId: 'bill_1005',
      studentId: 'stu_1005', studentNo: '2025YL020005', term, refundType: 'SUSPEND',
      calcMode: 'FULL', baseAmount: 3500, consumedHours: 0, totalHours: 320,
      refundRatio: 1, refundAmount: 3500, deductedAmount: 0,
      effectiveDate: offsetDate(-2), status: 'APPROVED',
      approvalChain: [
        { level: 1, node: '财务复核', approverId: 'fin_lead', approverName: '财务主任 · 沈岚', decision: 'APPROVED', comment: '休学全额退', at: offsetDateTime(-3) }
      ],
      originalPaymentId: 'pay_1005', payeeChannel: 'BANK_TRANSFER',
      payeeAccountMasked: '**** **** **** 8890', invoiceAction: 'NONE', invoiceNo: '',
      paidAt: '', voucherNo: '', version: 2
    }
  ]

  const reductions = [
    {
      reductionId: 'red_1001', reductionNo: `RDC${currentYear}0001`, studentId: 'stu_1002',
      studentNo: '2026DH020001', billId: 'bill_1002', feeItemId: 'fi_tuition_edu', term,
      reductionType: 'GRANT', amount: 800, ratio: 0, deferToDate: '',
      status: 'APPLIED', reason: '国家助学金春季批次',
      approvalChain: [
        { approverId: 'fin_lead', approverName: '财务主任 · 沈岚', decision: 'APPROVED', comment: '材料齐全', at: offsetDateTime(-11) }
      ],
      version: 2
    },
    {
      reductionId: 'red_1002', reductionNo: `RDC${currentYear}0002`, studentId: 'stu_1007',
      studentNo: '2024BC040007', billId: 'bill_1007', feeItemId: 'fi_accommodation', term,
      reductionType: 'EXEMPTION', amount: 1200, ratio: 0, deferToDate: '',
      status: 'PENDING_APPROVAL', reason: '低保家庭住宿费减免',
      approvalChain: [], version: 1
    },
    {
      reductionId: 'red_1003', reductionNo: `RDC${currentYear}0003`, studentId: 'stu_1011',
      studentNo: '2025YL040011', billId: 'bill_1011', feeItemId: 'fi_tuition_cs', term,
      reductionType: 'DEFER', amount: 0, ratio: 0, deferToDate: offsetDate(30),
      status: 'APPROVED', reason: '缓缴至下月 15 日',
      approvalChain: [
        { approverId: 'fin_lead', approverName: '财务主任 · 沈岚', decision: 'APPROVED', comment: '同意缓缴', at: offsetDateTime(-5) }
      ],
      version: 2
    }
  ]

  const invoices = [
    {
      invoiceId: 'inv_1001', paymentId: 'pay_1001', invoiceType: 'FINANCIAL_RECEIPT',
      invoiceNo: `FS${currentYear}0001`, status: 'ISSUED', issuedAt: offsetDateTime(-18),
      redFlushedAt: '', failReason: ''
    },
    {
      invoiceId: 'inv_1003', paymentId: 'pay_1003', invoiceType: 'FINANCIAL_RECEIPT',
      invoiceNo: `FS${currentYear}0003`, status: 'ISSUED', issuedAt: offsetDateTime(-15),
      redFlushedAt: '', failReason: ''
    }
  ]

  const billBatches = [
    {
      batchNo: `BB${schoolYear.replace('-', '')}`, term, total: 14, succeeded: 13,
      skipped: 1, failed: 0, totalAmount: 110400, elapsedMs: 3820, status: 'COMPLETED',
      createdAt: offsetDateTime(-25), dueDate: offsetDate(15),
      feeItemIds: ['fi_tuition_cs', 'fi_accommodation']
    }
  ]

  const deductBatches = [
    {
      batchNo: `BD${schoolYear.replace('-', '')}01`, term, total: 2, submitted: 2,
      succeeded: 1, failed: 1, successRate: 0.5, totalAmount: 11100,
      status: 'PARTIAL_FAILED', createdAt: offsetDateTime(-8),
      failedItems: [
        { studentNo: '2026YL010003', billId: 'bill_1003', failCode: 'INSUFFICIENT_FUNDS', failReason: '银行卡余额不足' }
      ]
    }
  ]

  // 教学班名单从学生专业/校区派生，保持演示数据中的 studentCount 与名单一致
  classes.filter(item => item.classType === 'TEACHING').forEach(klass => {
    klass.memberIds = students
      .filter(student => student.campusId === klass.campusId && student.majorCode === klass.majorCode)
      .slice(0, klass.studentCount)
      .map(student => student.studentId)
  })

  return {
    meta: {
      currentTerm: term,
      terms: termRange(term, 3, 2).map(item => ({ term: item, schoolYear: schoolYearOfTerm(item) })),
      campuses,
      departments,
      majors,
      grades: grades.map(grade => ({ value: grade, label: `${grade} 级` })),
      teachers,
      rooms,
      schoolYears: [schoolYear, schoolYearOfTerm(previousTerm), schoolYearOfTerm(nextTerm)],
      levels: ['SECONDARY_VOCATIONAL', 'HIGHER_VOCATIONAL', 'UNDERGRADUATE', 'TRAINING'],
      batches: ['FALL', 'SPRING', 'SUMMER']
    },
    plans,
    applications,
    admissionExams,
    offers,
    enrollments,
    students,
    statusChanges,
    courses,
    teachingPlans,
    classes,
    schedules,
    academicExams,
    feeItems,
    bills,
    payments,
    refunds,
    reductions,
    invoices,
    billBatches,
    deductBatches
  }
}
