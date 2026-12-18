# A02 Boot

> 一个还在打磨中的 Spring Boot 3 多模块脚手架。
>
> **项目写得并不好**，所以把它开源出来，想请各位帮忙一起调整。

[![CI](https://github.com/xw19980224/a02-boot-scaffold/actions/workflows/ci.yml/badge.svg)](https://github.com/xw19980224/a02-boot-scaffold/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-17-orange)](https://adoptium.net/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.8-brightgreen)](https://spring.io/projects/spring-boot)
[![License](https://img.shields.io/badge/License-MIT-blue)](LICENSE)

## ☕ 优化悬赏：请贡献者喝咖啡

这个项目最需要的不是 Star，而是**具体的调整方案和代码**。

不管你觉得哪里有问题：

- 模块拆分不合理
- 某个 starter 设计有问题，或者根本不该存在
- 代码风格、命名、异常处理、日志写得不行
- 并发、性能、安全有隐患
- 测试太少，文档和示例缺失
- 某个实现有更简单的做法
- 甚至只是某段代码看着不顺眼

都可以提。**只要方案被采纳，我请喝一杯咖啡。**

### 参与方式

1. 开一个 Issue，标题用 `[优化提案] 简短说明`。
2. 写清楚四件事：**现在哪里不好、为什么不好、你打算怎么改、改完有什么收益或风险**。
3. 附上**完整的调整方案和代码**：PR、patch、diff、仓库链接都行。只有想法也欢迎，但咖啡优先给能落地的代码。
4. 我 review 后合并，或按你的方案落地，然后在 Issue 里联系你兑现。

### 什么不算

- 纯格式化、纯改名、没有实际收益的重构
- 为了改而改，或引入不必要的依赖
- 破坏现有兼容性、又没有迁移方案的改动
- 把项目改成另一个完全不同的东西（这种可以先开 Issue 聊）

### 小规则

- 同一提案以最早提交的 Issue/PR 为准。
- 这是个人的小额心意，不是外包报酬，金额和名额按实际情况确定。
- 最终解释权归维护者所有。

没时间写代码也没关系：点 Star、提可复现的 Bug、指出文档错误，同样感谢。

---

## 项目简介

A02 Boot 是基于 Spring Boot 3.5.8 二次开发的多模块脚手架：

- `a02-common`：通用响应、枚举、实体、工具类
- `a02-framework`：11 个 starter，覆盖 Web、校验、Sa-Token、MyBatis-Plus、Redis、幂等/限流、XXL-Job、RabbitMQ、社交登录、脱敏、链路
- `a02-app`：`a02-admin:8080`、`a02-event:8081`、`a02-portal:8082`、`a02-demo:8083`

现状：能构建，`a02-demo` 不连数据库即可启动；但 Kafka/Crypto 只有骨架，`a02-module` 还是空的，测试和文档也不完整。这些都在等你来改。

## 先跑起来

需要 JDK 17+、Maven 3.8+。

```bash
git clone https://github.com/xw19980224/a02-boot-scaffold.git
cd a02-boot-scaffold
mvn -B -ntp clean package

# 零依赖示例
java -jar a02-app/a02-demo/target/a02-demo-0.0.1.jar
curl "http://localhost:8083/demo/hello?name=A02"
```

Swagger：<http://localhost:8083/swagger-ui.html>

`a02-admin` / `a02-portal` 需要 MySQL、Redis；敏感配置全部走环境变量，见各模块 `application*.yml`，不要提交真实密钥。

构建校验：

```bash
mvn -B -ntp clean verify
```

## 批量参数校验

在请求 DTO 中，可把 core 提供的校验注解放到集合元素、Map 键或值上。例如：

```java
class BatchRequest {
    @NotEmpty
    List<@NotBlank @Mobile String> mobiles;

    Map<String, @Flag({"0", "1"}) Integer> flags;
}
```

这里的 `@Mobile`、`@Flag` 来自 `com.a02.boot.framework.core.validation`。
在控制器中用 `@Valid @RequestBody BatchRequest request` 触发校验。
`@NotEmpty` 要求列表非空，`@NotBlank` 要求每项非空白，`@Mobile` 检查每一项的格式。
校验失败时，Jakarta Validation 的违规路径中包含对应的列表下标或 Map 键。

## 自定义 MyBatis-Plus 分页

默认拦截器链包含分页和乐观锁。应用已有一条完整的 `MybatisPlusInterceptor` 链时，重复分页可能导致查询返回空页或生成两次 `LIMIT`。可在应用配置中关闭默认链。

```properties
a02.mybatis-plus.default-interceptor.enabled=false
```

该选项只关闭框架提供的整条链。应用若需乐观锁，须在自己的链中注册。审计字段填充仍生效。未设置此项时行为不变。

## License

[MIT](LICENSE) © 2026 a02-boot contributors
