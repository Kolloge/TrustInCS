# 商品标题的全文检索与精确筛选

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
