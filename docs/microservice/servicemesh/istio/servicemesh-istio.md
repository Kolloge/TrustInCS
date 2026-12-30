# Istio 灰度流量如何到达新版本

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
