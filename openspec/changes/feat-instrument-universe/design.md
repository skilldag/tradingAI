# Design: instruments 动态成分池

## 文件格式

`{qlibRoot}/instruments/{name}.txt`，Tab 分隔三列：

```text
SH600519    2005-04-08    2005-06-30
```

| 列 | 含义 |
|----|------|
| qlibCode | SH/SZ/BJ + 6 位 |
| start | 纳入指数日（含） |
| end | 移出指数日（含） |

## 模块

| 类 | 职责 |
|----|------|
| `InstrumentIndex` | load / membersAt / listNames |
| `PoolSource` | Watchlist(path) \| Instrument(index) |
| `Universe.load` | 按 PoolSource 解析符号，hub.exists 过滤 |
| `SelectionRunner.run` | 接受 PoolSource |

## asOf 语义

| 池类型 | asOf 作用 |
|--------|-----------|
| Watchlist | 仅因子打分截止日（成员不变） |
| Instrument | **成员过滤** + 因子打分截止日 |

Instrument 且 asOf 为空 → `CalendarIndex.dayAt(size-1)` 转 `LocalDate`。

## API

```scala
InstrumentIndex.load(qlibRoot, "csi300"): Vector[Row]
InstrumentIndex.membersAt(rows, asOf: LocalDate): Vector[String]  // 六位代码，去重排序
PoolSource.fromString("csi300", watchlistPath)
Universe.load(PoolSource.Instrument("csi300"), dataRoot, Some(asOf))
```

## UI

UC2 增加 `<select id="pool">`：`watchlist` | `csi300` | `csi500` | `csi1000`，POST `pool` 字段。
