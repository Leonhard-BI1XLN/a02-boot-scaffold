package com.a02.boot.framework.mybatisplus.model;

import cn.hutool.core.collection.CollUtil;
import com.a02.boot.framework.common.utils.ObjectUtils;
import com.a02.boot.framework.common.utils.SqlUtil;
import com.a02.boot.framework.common.utils.StringUtils;
import com.a02.boot.framework.core.exception.BizException;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 分页VO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageQuery implements Serializable {

    /**
     *
     */
    public static final String ASC = "asc";
    /**
     *
     */
    public static final String DESC = "desc";
    /**
     *
     */
    public static final int DEFAULT_PAGE_NUMBER = 1;
    /**
     *
     */
    public static final int DEFAULT_PAGE_SIZE = Integer.MAX_VALUE;

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 页码
     */
    private Integer pageNumber;
    /**
     * 每页条数
     */
    private Integer pageSize;
    /**
     * 排序字段
     */
    private String orderField;
    /**
     * 排序方式
     */
    private String orderBy;

    public <T> Page<T> build() {
        Integer pageNumber = ObjectUtils.defaultIfNull(getPageNumber(), DEFAULT_PAGE_NUMBER);
        Integer pageSize = ObjectUtils.defaultIfNull(getPageSize(), DEFAULT_PAGE_SIZE);
        if (pageNumber <= 0) {
            pageNumber = DEFAULT_PAGE_NUMBER;
        }
        Page<T> page = new Page<>(pageNumber, pageSize);
        List<OrderItem> orderItems = buildOrderItems();
        if (CollUtil.isNotEmpty(orderItems)) {
            page.addOrder(orderItems);
        }
        return page;
    }

    /**
     * 构建排序
     * <p>
     * 支持的用法如下:
     * {@code orderField="id,createTime", orderBy="asc"} → id asc, create_time asc
     * <br>
     * {@code orderField="id,createTime", orderBy="asc,desc"} → id asc, create_time desc
     */
    private List<OrderItem> buildOrderItems() {
        if (StringUtils.isBlank(orderField) || StringUtils.isBlank(orderBy)) {
            return List.of();
        }
        String orderColumn = SqlUtil.escapeOrderBySql(orderField);
        String[] orderFieldArr = orderColumn.split(StringUtils.SEPARATOR, -1);
        String[] orderArr = orderBy.split(StringUtils.SEPARATOR, -1);
        if (orderArr.length != 1 && orderArr.length != orderFieldArr.length) {
            throw new BizException("排序参数有误");
        }

        List<OrderItem> list = new ArrayList<>();
        // 每个字段各自排序
        for (int i = 0; i < orderFieldArr.length; i++) {
            String column = StringUtils.toUnderScoreCase(orderFieldArr[i].trim());
            if (StringUtils.isBlank(column)) {
                throw new BizException("排序参数有误");
            }
            String direction = orderArr[orderArr.length == 1 ? 0 : i].trim();
            list.add(switch (direction) {
                case ASC, "ascending" -> OrderItem.asc(column);
                case DESC, "descending" -> OrderItem.desc(column);
                default -> throw new BizException("排序参数有误");
            });
        }
        return list;
    }

    public PageQuery(Integer pageNumber, Integer pageSize) {
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
    }
}
