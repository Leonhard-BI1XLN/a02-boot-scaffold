package com.a02.boot.framework.common.utils;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 树结构工具类。
 */
public final class TreeUtils {

    private TreeUtils() {
    }

    /**
     * 将平铺列表构建为树结构。
     * <p>
     * 根节点判定规则：
     * <br>1. parentId 为 null；
     * <br>2. parentId 未找到对应父节点；
     * <br>3. parentId 与当前节点 id 相同（自引用）。
     * </p>
     *
     * @param nodes          平铺节点列表
     * @param idGetter       节点 id 获取函数
     * @param parentIdGetter 节点 parentId 获取函数
     * @param childrenSetter 节点 children 赋值函数
     * @return 树结构根节点列表
     */
    public static <T, K> List<T> buildTree(
            Collection<T> nodes,
            Function<T, K> idGetter,
            Function<T, K> parentIdGetter,
            BiConsumer<T, List<T>> childrenSetter
    ) {
        return buildTree(nodes, idGetter, parentIdGetter, childrenSetter, null);
    }

    /**
     * 将平铺列表构建为树结构，并指定根节点 parentId。
     * 非空标识仅匹配指定的根节点，其他孤立或自引用节点不会成为根节点。
     *
     * @param nodes          平铺节点列表
     * @param idGetter       节点 id 获取函数
     * @param parentIdGetter 节点 parentId 获取函数
     * @param childrenSetter 节点 children 赋值函数
     * @param rootParentId   根节点 parentId 标识（例如 0L）；传 null 表示不指定
     * @return 树结构根节点列表
     */
    public static <T, K> List<T> buildTree(
            Collection<T> nodes,
            Function<T, K> idGetter,
            Function<T, K> parentIdGetter,
            BiConsumer<T, List<T>> childrenSetter,
            K rootParentId
    ) {
        Objects.requireNonNull(idGetter, "idGetter");
        Objects.requireNonNull(parentIdGetter, "parentIdGetter");
        Objects.requireNonNull(childrenSetter, "childrenSetter");

        if (nodes == null || nodes.isEmpty()) {
            return Collections.emptyList();
        }

        List<T> nodeList = new ArrayList<>(nodes);
        // 直接按父 ID 找到待填充的列表，不需要再以节点对象为键建立第二份索引。
        Map<K, List<T>> childrenById = new HashMap<>(nodeList.size() * 2);

        // 将列表转为Map，key为ID，值为对象。并且初始化对象的子节点
        for (T node : nodeList) {
            K id = idGetter.apply(node);
            if (id == null) {
                throw new IllegalArgumentException("node id can not be null: " + node);
            }
            List<T> children = new ArrayList<>();
            if (childrenById.putIfAbsent(id, children) != null) {
                // ID重复
                throw new IllegalArgumentException("duplicate node id: " + id);
            }
            childrenSetter.accept(node, children);
        }

        List<T> roots = new ArrayList<>();
        for (T node : nodeList) {
            K parentId = parentIdGetter.apply(node);

            if (Objects.equals(parentId, rootParentId)) {
                roots.add(node);
                continue;
            }
            List<T> siblings = childrenById.get(parentId);
            if (siblings != null) {
                siblings.add(node);
            } else if (rootParentId == null) {
                roots.add(node);
            }
        }

        return roots;
    }
}
