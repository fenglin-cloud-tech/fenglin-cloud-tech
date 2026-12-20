// 租户侧订阅自助演示数据：字段对齐设计文档 02 表结构与 04 §2.2.2/§2.2.3/§2.1.4
const PRO_UNITS = [
  'P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8',
  'P1-1', 'P1-2', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P1-7', 'P1-8', 'P1-9',
  'P1-10', 'P1-11', 'P1-12', 'P1-13', 'P1-14', 'P1-15', 'P1-16', 'P1-17',
  'P1-18', 'P1-19', 'P1-20', 'P1-21',
  'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05', 'P2-11', 'P2-12', 'P2-13', 'P2-14'
]

const BASIC_UNITS = ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8']

export function createBillingSeed() {
  return {
    subscriptions: {
      tnt_demo: {
        subscriptionId: 'sub_tnt_demo_pro',
        tenantId: 'tnt_demo',
        productCode: 'FL-HUB',
        planCode: 'PRO',
        planVersion: 3,
        status: 'ACTIVE',
        billingCycle: 'MONTH',
        startAt: '2025-06-01T00:00:00Z',
        currentPeriodStart: '2026-12-01T00:00:00Z',
        currentPeriodEnd: '2027-01-01T00:00:00Z',
        trialEndAt: null,
        cancelAtPeriodEnd: false,
        seats: 800,
        autoRenew: true,
        source: 'SALES',
        revision: 7,
        createdAt: '2025-05-26T03:12:00Z',
        updatedAt: '2026-12-01T00:05:00Z',
        units: PRO_UNITS,
        planSnapshot: {
          planCode: 'PRO',
          planVersion: 3,
          edition: 'PRO',
          seats: 800,
          quota: { seat: 500, apiQps: 120, storageGb: 500 },
          units: PRO_UNITS
        }
      },
      tnt_second: {
        subscriptionId: 'sub_tnt_second_basic',
        tenantId: 'tnt_second',
        productCode: 'FL-HUB',
        planCode: 'BASIC',
        planVersion: 2,
        status: 'TRIAL',
        billingCycle: 'MONTH',
        startAt: '2026-12-13T00:00:00Z',
        currentPeriodStart: '2026-12-13T00:00:00Z',
        currentPeriodEnd: '2027-01-13T00:00:00Z',
        trialEndAt: '2026-12-27T00:00:00Z',
        cancelAtPeriodEnd: false,
        seats: 50,
        autoRenew: true,
        source: 'ADMIN',
        revision: 1,
        createdAt: '2026-12-13T00:00:00Z',
        updatedAt: '2026-12-13T00:00:00Z',
        units: BASIC_UNITS,
        planSnapshot: {
          planCode: 'BASIC',
          planVersion: 2,
          edition: 'BASIC',
          seats: 50,
          quota: { seat: 50, apiQps: 120, storageGb: 100 },
          units: BASIC_UNITS
        }
      }
    },
    bills: {
      tnt_demo: [
        {
          billId: 'bill_202612_demo',
          tenantId: 'tnt_demo',
          subscriptionId: 'sub_tnt_demo_pro',
          billNo: 'BILL-202612-demo-0001',
          periodStart: '2026-12-01T00:00:00Z',
          periodEnd: '2027-01-01T00:00:00Z',
          currency: 'CNY',
          subtotal: '41300.0000',
          discount: '0.0000',
          taxRate: '0.0600',
          taxAmount: '2478.0000',
          totalAmount: '43778.0000',
          paidAmount: '20000.0000',
          status: 'PARTIALLY_PAID',
          dueDate: '2026-12-15',
          issuedAt: '2026-12-01T03:02:00Z',
          paidAt: null,
          usageIncomplete: false,
          remark: ''
        },
        {
          billId: 'bill_202611_demo',
          tenantId: 'tnt_demo',
          subscriptionId: 'sub_tnt_demo_pro',
          billNo: 'BILL-202611-demo-0002',
          periodStart: '2026-11-01T00:00:00Z',
          periodEnd: '2026-12-01T00:00:00Z',
          currency: 'CNY',
          subtotal: '41300.0000',
          discount: '0.0000',
          taxRate: '0.0600',
          taxAmount: '2478.0000',
          totalAmount: '43778.0000',
          paidAmount: '43778.0000',
          status: 'PAID',
          dueDate: '2026-11-15',
          issuedAt: '2026-11-01T03:01:00Z',
          paidAt: '2026-11-12T06:20:00Z',
          usageIncomplete: false,
          remark: ''
        },
        {
          billId: 'bill_202610_demo',
          tenantId: 'tnt_demo',
          subscriptionId: 'sub_tnt_demo_pro',
          billNo: 'BILL-202610-demo-0003',
          periodStart: '2026-10-01T00:00:00Z',
          periodEnd: '2026-11-01T00:00:00Z',
          currency: 'CNY',
          subtotal: '41300.0000',
          discount: '0.0000',
          taxRate: '0.0600',
          taxAmount: '2478.0000',
          totalAmount: '43778.0000',
          paidAmount: '0.0000',
          status: 'OVERDUE',
          dueDate: '2026-10-15',
          issuedAt: '2026-10-01T03:00:00Z',
          paidAt: null,
          usageIncomplete: false,
          remark: ''
        }
      ],
      tnt_second: []
    },
    invoices: {
      tnt_demo: [
        {
          invoiceId: 'inv_202612_001',
          tenantId: 'tnt_demo',
          billId: 'bill_202612_demo',
          billNo: 'BILL-202612-demo-0001',
          invoiceNo: 'INV-202612-0001',
          invoiceType: 'VAT_SPECIAL',
          title: '丰麟云创示范集团',
          taxNo: '91310000MA1FL8X21C',
          amount: '20000.0000',
          taxAmount: '1200.0000',
          totalAmount: '21200.0000',
          status: 'ISSUED',
          appliedAt: '2026-12-05T01:10:00Z',
          issuedAt: '2026-12-06T02:30:00Z',
          sentAt: null,
          fileRef: 'mock://invoice/INV-202612-0001',
          remark: '首期款开票'
        },
        {
          invoiceId: 'inv_202611_001',
          tenantId: 'tnt_demo',
          billId: 'bill_202611_demo',
          billNo: 'BILL-202611-demo-0002',
          invoiceNo: 'INV-202611-0001',
          invoiceType: 'ELECTRONIC',
          title: '丰麟云创示范集团',
          taxNo: '91310000MA1FL8X21C',
          amount: '41300.0000',
          taxAmount: '2478.0000',
          totalAmount: '43778.0000',
          status: 'SENT',
          appliedAt: '2026-11-02T01:00:00Z',
          issuedAt: '2026-11-03T02:00:00Z',
          sentAt: '2026-11-03T02:05:00Z',
          fileRef: 'mock://invoice/INV-202611-0001',
          remark: ''
        }
      ],
      tnt_second: []
    },
    entitlements: {
      tnt_demo: {
        tenantId: 'tnt_demo',
        version: 42,
        tenantStatus: 'ACTIVE',
        planCode: 'PRO',
        subscriptionStatus: 'ACTIVE',
        subscriptionEndAt: '2027-01-01T00:00:00Z',
        seatQuota: 500,
        seatUsed: 137,
        unitCount: 38,
        units: PRO_UNITS,
        features: { 'mom.mrp.enabled': true, 'scm.reservation.enabled': true },
        routes: { '/api/mom': ['P2-01', 'P2-02'] },
        effectiveAt: '2026-12-20T00:00:00Z',
        expireAt: '2027-01-01T00:00:00Z'
      },
      tnt_second: {
        tenantId: 'tnt_second',
        version: 9,
        tenantStatus: 'ACTIVE',
        planCode: 'BASIC',
        subscriptionStatus: 'TRIAL',
        subscriptionEndAt: '2027-01-13T00:00:00Z',
        seatQuota: 50,
        seatUsed: 42,
        unitCount: 8,
        units: BASIC_UNITS,
        features: {},
        routes: {},
        effectiveAt: '2026-12-13T00:00:00Z',
        expireAt: '2026-12-27T00:00:00Z'
      }
    }
  }
}
