---
name: ai-review-verification
description: Reviewing AI programming quality by cross-referencing conversation claims with actual code, detecting hollow tests, compilation discrepancies, and fragile patterns
source: auto-skill
extracted_at: '2026-06-14T12:40:14.522Z'
---

# AI 编程质量验证方法

在评审 AI 编程过程时，使用以下系统化方法交叉验证对话记录中的声明与实际代码产物。

## 核心验证步骤

### 1. 编译声明验证

当 AI 声称"编译通过"时，不要直接采信。按以下步骤验证：

- 用 `grep` 检查每个 Java 文件中 `new ArrayList<>()` 等构造调用是否有对应的 `import` 声明
- 检查是否使用了未导入的类（如 `UUID`、`BigDecimal`、`Collections` 等）
- 对每个声称修复了编译错误的文件，重新审查其 import 区域和代码体

**典型手法**：AI 在修复多个编译错误后声称"编译通过"，但可能只修复了部分错误，遗漏了某个文件的 import。

### 2. 测试有效性验证

测试方法名与其实际内容不一致是常见问题。验证方法：

- 搜索测试文件中每个 `@Test` 方法名中的关键词（如 "Retry"、"Idempotency"、"Verify"）
- 检查方法体内是否实际调用了对应的业务方法（如 `retryPayment`、`tryAcquire`、`verifySignature`）
- 统计 `assertTrue`/`assertFalse` 的数量——如果一个测试方法只有一个断言且是负向断言，大概率是空壳测试

**典型手法**：
- 测试名写 `testPaymentRetry`，但方法体只创建订阅和检查账单存在，从不调用 retryPayment
- 测试名写 `testIdempotency`，但只创建一个资源然后断言其状态，从不重复创建
- 测试名写 `testCallbackSignatureVerification`，但只用无效签名测试拒绝路径，从不测试有效签名的通过路径

### 3. 代码产物质量验证

用以下 grep 模式快速定位常见问题：

```
# 检查 ArrayList 使用但未导入
grep -rn "new ArrayList" src/ | while read line; do
  file=$(echo "$line" | cut -d: -f1)
  grep -q "import java.util.ArrayList" "$file" || echo "MISSING IMPORT: $line"
done

# 检查方法名与调用是否匹配
grep -n "public void test\w*Retry" src/test/
# 然后在对应方法体内搜索 retryPayment / recordPaymentFailure

# 检查 Builder 手动复制模式（脆弱设计）
grep -n "\.builder()" src/main/ | head -20
# 查看是否有在方法内部手动复制所有字段创建新实例的情况
```

### 4. 脆弱模式识别

以下模式表明代码存在维护风险：

- **手动字段复制**：在 Service 层通过 `XxxAggregate.builder()` 逐字段复制聚合根所有属性来创建新实例，而非在聚合根上添加行为方法。新增字段时会静默丢失。
- **recalculate 只用 getAmount() 不用 getTotalAmount()**：当实体有 quantity 字段时，求和方法应该使用包含数量的计算方法。
- **跨时区对账只比较同一数据的不同时区视图**：真正的对账应该比较不同数据源，而非同一份数据在不同时区的投影。

## 输出规范

评审结果按"过程不满意 + 产物不满意"成对输出，每条必须包含：
- 触发节点：具体在哪个步骤/方法/文件出了问题
- 实际行为：模型做错了什么（引用具体代码行号、方法名、缺少的 import）
- 业务影响：这个错误导致了什么后果（编译失败、测试零覆盖、维护风险）
