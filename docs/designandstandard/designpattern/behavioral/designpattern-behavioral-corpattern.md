# 责任链的短路与副作用

订单提交依次检查地址、配送范围、库存。每个规则返回首个拒绝原因或空结果，由调用方决定是否继续。

```java
for (Rule rule : rules) {
    var failure = rule.check(order);
    if (failure.isPresent()) return failure;
}
return Optional.empty();
```

## 如何验证顺序

用记录调用次数的假库存服务。地址缺失时断言库存调用次数为零，所有条件通过时断言调用一次。若页面需要一次展示全部错误，应收集独立规则的结果。

库存查询通过后，别的订单仍可能抢先扣减。实际扣减要做条件更新并检查影响行数。避免把扣减放在校验链中间，否则后续拒绝还要补偿。

---

[返回 TrustInCS 目录](../../../../README.md)
