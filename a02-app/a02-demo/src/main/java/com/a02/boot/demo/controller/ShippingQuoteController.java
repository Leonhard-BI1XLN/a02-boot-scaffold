package com.a02.boot.demo.controller;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.a02.boot.module.shipping.ShippingCalculator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/** 演示如何在应用层校验请求并调用独立的业务模块。 */
@RestController
@RequiredArgsConstructor
public class ShippingQuoteController {

    private final ShippingCalculator calculator;

    /** 试算单件包裹运费，不创建订单。 */
    @PostMapping("/demo/shipping/quote")
    public ApiResponse<ShippingCalculator.Quote> quote(@Valid @RequestBody QuoteRequest request) {
        return ApiResponse.success(calculator.quote(request.weightKg()));
    }

    /** @param weightKg 包裹重量（公斤） */
    public record QuoteRequest(
            @NotNull(message = "重量不能为空")
            @Positive(message = "重量必须大于 0")
            @Max(value = ShippingCalculator.MAX_KG, message = "重量不能超过 {value} 公斤")
            BigDecimal weightKg) {
    }
}
