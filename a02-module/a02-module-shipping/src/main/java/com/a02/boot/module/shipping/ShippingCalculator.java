package com.a02.boot.module.shipping;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 运费试算示例。计费使用整公斤，金额使用分。 */
public class ShippingCalculator {

    /** 示例允许的单件包裹重量上限（公斤）。 */
    public static final int MAX_KG = 30;

    private static final int FIRST_KG_FEN = 800;
    private static final int EXTRA_KG_FEN = 200;

    /**
     * 首公斤 8 元，每续重 1 公斤加 2 元，不足 1 公斤按 1 公斤计。
     *
     * @param weightKg 包裹重量（公斤）
     * @return 计费重量与运费
     * @throws IllegalArgumentException 重量为空、非正或超过单件重量上限
     */
    public Quote quote(BigDecimal weightKg) {
        if (weightKg == null || weightKg.signum() <= 0 || weightKg.compareTo(BigDecimal.valueOf(MAX_KG)) > 0) {
            throw new IllegalArgumentException("包裹重量必须大于 0 且不超过 " + MAX_KG + " 公斤");
        }
        int billableKg = weightKg.setScale(0, RoundingMode.CEILING).intValueExact();
        return new Quote(billableKg, FIRST_KG_FEN + (billableKg - 1) * EXTRA_KG_FEN);
    }

    /**
     * @param billableKg 计费重量（整公斤）
     * @param feeFen 运费（分）
     */
    public record Quote(int billableKg, int feeFen) {
    }
}
