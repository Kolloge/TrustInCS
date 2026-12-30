# 用一个订单接口理解三类设计模式

假设订单服务要支持第二家物流商。先找变化的位置，再决定要不要引入抽象。

| 变化 | 类型 | 订单服务里的例子 |
| --- | --- | --- |
| 如何获得实例 | 创建型 | [工厂](../creational/designpattern-creational-factorypattern.md)按渠道选择客户端 |
| 如何统一接口 | 结构型 | [适配器](../structural/designpattern-structural-adapterpattern.md)转换重量单位 |
| 如何组织协作 | 行为型 | [责任链](../behavioral/designpattern-behavioral-corpattern.md)按顺序校验订单 |

可以先在单个函数里完成三步。第二个渠道上线时，若每次增加渠道都要改订单校验，就把渠道转换移入适配器。若所有渠道只差一个 URL，用配置表就够了。

---

[返回 TrustInCS 目录](../../../../README.md)
