package com.a02.boot.framework.mybatisplus.model;

import com.a02.boot.framework.core.exception.BizException;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 *
 */
public class PageQueryTest {

    private List<OrderItem> orders(String fields, String directions) {
        return new PageQuery(1, 20, fields, directions).build().orders();
    }

    @Test
    void usesTheColumnInsteadOfTheDirection() {
        var items = orders("createTime", "desc");
        assertEquals(1, items.size());
        assertEquals("create_time", items.get(0).getColumn());
        assertFalse(items.get(0).isAsc());
    }

    @Test
    void appliesOneDirectionToAllColumns() {
        var items = orders("id,createTime", "ascending");
        assertEquals(List.of("id", "create_time"), items.stream().map(OrderItem::getColumn).toList());
        assertTrue(items.stream().allMatch(OrderItem::isAsc));
    }

    @Test
    void pairsDirectionsInFieldOrder() {
        var items = orders("id, updateTime", "asc, descending");
        assertEquals(List.of("id", "update_time"), items.stream().map(OrderItem::getColumn).toList());
        assertTrue(items.get(0).isAsc());
        assertFalse(items.get(1).isAsc());
    }

    @Test
    void rejectsMismatchedCountsAndEmptyParts() {
        assertThrows(BizException.class, () -> orders("id", "asc,desc"));
        assertThrows(BizException.class, () -> orders("id,", "asc"));
        assertThrows(BizException.class, () -> orders("id,createTime", "asc,"));
        assertThrows(BizException.class, () -> orders("id", "other"));
    }

    @Test
    void leavesAnIncompleteSortUnset() {
        assertTrue(orders(null, "asc").isEmpty());
        assertTrue(orders("id", " ").isEmpty());
    }
}
