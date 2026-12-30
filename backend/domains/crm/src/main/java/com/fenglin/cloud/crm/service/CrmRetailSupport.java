package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 零售域通用口径：状态集合、展示标签、编号生成与金额/数量精度校验。
 * 复用 {@link CrmSupport} 的租户上下文、金额与时间处理，保持与客户域一致的接口口径。
 */
final class CrmRetailSupport {

    static final Set<String> STORE_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> REGISTER_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> SHIFT_STATUSES = Set.of("OPEN", "CLOSED");
    static final Set<String> POS_STATUSES =
            Set.of("PENDING_PAYMENT", "PAID", "PARTIALLY_REFUNDED", "REFUNDED", "CANCELLED");
    static final Set<String> SALES_CHANNELS = Set.of("STORE", "PICKUP", "OMNI");
    static final Set<String> POS_PAYMENT_METHODS =
            Set.of("CASH", "WECHAT", "ALIPAY", "BANK_CARD", "STORED_VALUE", "OTHER");
    static final Set<String> POS_PAYMENT_STATUSES =
            Set.of("SUCCESS", "PARTIALLY_REFUNDED", "REFUNDED");
    static final Set<String> PROMO_TYPES =
            Set.of("FULL_REDUCTION", "PERCENT_DISCOUNT", "THRESHOLD_DISCOUNT");
    static final Set<String> PROMO_STATUSES = Set.of("DRAFT", "ACTIVE", "EXPIRED", "CANCELLED");
    static final Set<String> OMNI_CHANNEL_TYPES =
            Set.of("ONLINE", "STORE", "PICKUP", "DELIVERY", "THIRD_PARTY");
    static final Set<String> OMNI_STATUSES =
            Set.of("ACCEPTED", "ROUTED", "SPLIT", "FULFILLING", "FULFILLED", "CANCELLED");
    static final Set<String> FULFILLMENT_TYPES = Set.of("SHIP", "PICKUP", "DELIVERY");
    static final Set<String> FULFILLMENT_STATUSES =
            Set.of("RESERVED", "SHIPPED", "READY", "PICKED_UP", "FULFILLED", "CANCELLED");
    static final Set<String> RECON_STATUSES = Set.of("DRAFT", "CONFIRMED");

    private CrmRetailSupport() {
    }

    static BigDecimal positiveQty(BigDecimal value, String field) {
        BigDecimal resolved = CrmSupport.qty(value);
        if (resolved.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return resolved;
    }

    static BigDecimal nonNegativeQty(BigDecimal value, String field) {
        BigDecimal resolved = CrmSupport.qty(value);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return resolved;
    }

    static BigDecimal nonNegativeAmount(BigDecimal value, String field) {
        BigDecimal resolved = CrmSupport.amount(value);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return resolved;
    }

    /** 折扣率口径为小数（0.10 = 10%），取值 0-1。 */
    static BigDecimal optionalRate(BigDecimal value, String field) {
        if (value == null) {
            return null;
        }
        return CrmSupport.rate(value, field);
    }

    static BigDecimal rateOrZero(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    /** 按比例分摊金额，最后一项吸收四舍五入尾差，保证分摊合计等于目标金额。 */
    static List<BigDecimal> allocate(BigDecimal total, List<BigDecimal> weights) {
        BigDecimal target = CrmSupport.amount(total);
        BigDecimal weightSum = weights.stream().map(CrmSupport::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (target.signum() == 0 || weightSum.signum() == 0) {
            return weights.stream().map(weight -> CrmSupport.ZERO_AMOUNT).toList();
        }
        BigDecimal remaining = target;
        ArrayList<BigDecimal> result = new ArrayList<>(weights.size());
        for (int i = 0; i < weights.size(); i++) {
            BigDecimal share;
            if (i == weights.size() - 1) {
                share = remaining;
            } else {
                BigDecimal weight = CrmSupport.amount(weights.get(i));
                share = weight.signum() == 0 ? CrmSupport.ZERO_AMOUNT
                        : target.multiply(weight).divide(weightSum, 2, RoundingMode.HALF_UP);
                if (share.compareTo(remaining) > 0) {
                    share = remaining;
                }
                remaining = remaining.subtract(share);
            }
            result.add(CrmSupport.amount(share));
        }
        return result;
    }

    static String nextNo(JdbcTemplate jdbc, String tenantId, String table, String column,
                         String prefix) {
        return nextNo(jdbc, tenantId, table, column, prefix, List.of());
    }

    static String nextNo(JdbcTemplate jdbc, String tenantId, String table, String column,
                         String prefix, Collection<String> reserved) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while ((reserved.contains(candidate) || existsNo(jdbc, tenantId, table, column, candidate))
                && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private static boolean existsNo(JdbcTemplate jdbc, String tenantId, String table, String column,
                                    String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    static Map<String, Integer> statusCounts(JdbcTemplate jdbc, String table, List<String> statuses,
                                             String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        statuses.forEach(status -> counts.put(status, 0));
        jdbc.query("SELECT status, COUNT(*) total FROM " + table + " WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    static String storeStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "营业中";
            case "INACTIVE" -> "已停业";
            default -> status;
        };
    }

    static String registerStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "可用";
            case "INACTIVE" -> "停用";
            default -> status;
        };
    }

    static String shiftStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "进行中";
            case "CLOSED" -> "已交班";
            default -> status;
        };
    }

    static String posStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING_PAYMENT" -> "待支付";
            case "PAID" -> "已支付";
            case "PARTIALLY_REFUNDED" -> "部分退款";
            case "REFUNDED" -> "已退款";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String salesChannelLabel(String channel) {
        return switch (channel == null ? "" : channel) {
            case "STORE" -> "门店收银";
            case "PICKUP" -> "门店自提";
            case "OMNI" -> "全渠道";
            default -> channel;
        };
    }

    static String paymentMethodLabel(String method) {
        return switch (method == null ? "" : method) {
            case "CASH" -> "现金";
            case "WECHAT" -> "微信支付";
            case "ALIPAY" -> "支付宝";
            case "BANK_CARD" -> "银行卡";
            case "STORED_VALUE" -> "储值卡";
            case "OTHER" -> "其他";
            default -> method;
        };
    }

    static String paymentStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "SUCCESS" -> "支付成功";
            case "PARTIALLY_REFUNDED" -> "部分退款";
            case "REFUNDED" -> "已退款";
            default -> status;
        };
    }

    static String promoTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "FULL_REDUCTION" -> "满减";
            case "PERCENT_DISCOUNT" -> "折扣";
            case "THRESHOLD_DISCOUNT" -> "阶梯折扣";
            default -> type;
        };
    }

    static String promoStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "ACTIVE" -> "已发布";
            case "EXPIRED" -> "已失效";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String channelTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "ONLINE" -> "线上商城";
            case "STORE" -> "门店";
            case "PICKUP" -> "门店自提";
            case "DELIVERY" -> "即时配送";
            case "THIRD_PARTY" -> "第三方平台";
            default -> type;
        };
    }

    static String omniStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACCEPTED" -> "已接入";
            case "ROUTED" -> "已路由";
            case "SPLIT" -> "已拆单";
            case "FULFILLING" -> "履约中";
            case "FULFILLED" -> "已履约";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String fulfillmentTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "SHIP" -> "快递发货";
            case "PICKUP" -> "门店自提";
            case "DELIVERY" -> "即时配送";
            default -> type;
        };
    }

    static String fulfillmentStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "RESERVED" -> "已锁库存";
            case "SHIPPED" -> "已发货";
            case "READY" -> "待自提";
            case "PICKED_UP" -> "已核销";
            case "FULFILLED" -> "已履约";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String pickupStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待核销";
            case "VERIFIED" -> "已核销";
            default -> status;
        };
    }

    static String reconStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "待确认";
            case "CONFIRMED" -> "已确认";
            default -> status;
        };
    }

    static String shortCode(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 10).toUpperCase();
    }
}
