# Istio 灰度流量如何到达新版本

## 权重已经是 10%，为什么看板显示 18%？

先核对分母。假设 100 个逻辑请求中有 10 个进入 v2，这 10 个各重试一次且仍命中 v2。按上游尝试数统计，v2 占 20/110，约 18.2%。按逻辑请求首次命中统计仍为 10%。这只是一个可构造的偏差来源，实际重试目标取决于策略。

### 验证灰度配置的顺序

从调用方代理中查看路由、集群和端点。依次核对 host 与规则匹配顺序、目标 subset、实际就绪端点。再按请求标识去重，分别记录第一次命中、最终成功版本和尝试总数。若一个长连接只发起一条流，不能把流中的每条业务消息都当作独立抽样。

在隔离环境先关闭额外重试，再恢复重试并注入部分超时。观察权重、有效成功率和重试比例能否同时解释。回滚后还要确认新请求不再进入故障版本。

继续阅读 [ServiceMesh概念及理论](../base/servicemesh-base-one.md)。

以 sidecar 模式为例，控制面向代理下发配置，数据面代理执行路由。假设同一个 Service 选中 v1 和 v2 的 Pod，DestinationRule 按 version 标签定义两个 subset，VirtualService 在同一 host 下配置权重。

```yaml
# VirtualService 的 spec.http 片段
http:
  - route:
      - destination: {host: orders, subset: v1}
        weight: 90
      - destination: {host: orders, subset: v2}
        weight: 10
```

## 为什么 v2 没有流量？

从调用方检查请求是否经过代理、host 是否匹配、是否被前面的规则提前匹配，再检查 v2 标签和就绪端点。按版本统计请求量与错误率。十次请求中没有一次命中 v2 的概率在独立抽样下仍约为 35%，应扩大样本再判断。

[延伸阅读](https://istio.io/latest/docs/concepts/traffic-management/)

---

[返回 TrustInCS 目录](../../../../README.md)
