# 商品标题的全文检索与精确筛选

## 文档已经写入，为什么搜索结果仍然为空？

Elasticsearch 在写入确认、实时 GET、搜索可见和持久化之间有不同的边界。先在下文创建的测试索引中写入第二个文档，再对比按 ID 获取与通过搜索查询。

```http
PUT trust-products-demo/_doc/2?refresh=false
{"title":"Green Coffee Cup","brand":"ACME"}

GET trust-products-demo/_doc/2

GET trust-products-demo/_search
{"query":{"ids":{"values":["2"]}}}

POST trust-products-demo/_refresh

GET trust-products-demo/_search
{"query":{"ids":{"values":["2"]}}}
```

首轮搜索可能已经命中，后台刷新可以发生在两次操作之间。refresh=false 只是不要求本次写入主动刷新。若 ID 查询始终命中，按词搜索却没有结果，再对照分词器和字段映射，避免把词项不匹配误判为刷新延迟。

显式刷新只用于隔离实验。大量小批次频繁刷新会增加段管理与合并成本。业务确实需要写完再搜时，比较批量写入并等待刷新与直接按 ID 读取的延迟差异。

继续阅读 [Elasticsearch集群相关内容](elasticsearch-cluster.md)。

标题需要按词搜索，品牌编码需要精确过滤。用一个测试索引观察两条路径，在 Kibana Dev Tools 中执行。

```http
PUT trust-products-demo
{"mappings":{"properties":{"title":{"type":"text"},"brand":{"type":"keyword"}}}}

POST trust-products-demo/_doc/1?refresh=wait_for
{"title":"Blue Coffee Cup","brand":"ACME"}

GET trust-products-demo/_search
{"query":{"bool":{"must":[{"match":{"title":"coffee"}}],"filter":[{"term":{"brand":"ACME"}}]}}}

GET trust-products-demo/_analyze
{"field":"title","text":"Blue Coffee Cup"}
```

默认标准分析器将标题拆成小写词项。把品牌改为 acme 后再查，默认 keyword 保留大小写，预期不命中。品牌聚合也应使用 keyword。若要按完整标题排序，可在建索引时给标题增加 keyword 子字段。

[延伸阅读](https://www.elastic.co/guide/en/elasticsearch/reference/current/text.html)

---

[返回 TrustInCS 目录](../../../../README.md)
