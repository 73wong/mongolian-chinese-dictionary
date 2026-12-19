# 离线词库复核

常规模式只用 Python 标准库和项目已有的本地词典快照。命令在仓库根目录运行。原始词库、App 覆盖层与 reviewed-ids.json 均不由本工具写入。

## 生成清单

更新本地数据库或外典后，先刷新 leads.tsv。首次运行不传 --cache。若指定 --scope，文件应为这次待处理的稳定 ID 数组，冷启动会检查覆盖范围。

```sh
d=verification/current-review
python3 -B tools/audit_lexicon.py --output "$d"
python3 -B tools/lexicon_packets.py "$d/packets" --leads "$d/leads.tsv"
python3 -B tools/lexicon_packets.py "$d/packets" --page 1
```

先读 summary.json，再按页取 queue.txt，每页最多 24 条。短 ID 仅在本次目录中有效。以下命令使用首行短 ID 示范三种查看方式，实际操作只取需要的层级。

```sh
p="$d/packets"
code=$(awk 'NR==2 {print $1}' "$p/index.tsv")
python3 -B tools/lexicon_packets.py "$p" --show "$code" --delta
python3 -B tools/lexicon_packets.py "$p" --show "$code"
python3 -B tools/lexicon_packets.py "$p" --show "$code" --raw
```

- 同一会话已看过初筛行时用 --delta。独立查看时用 --show。完整词条、例句、同形条和证据键用 --raw，多个短 ID 可一并传入。
- 摘要会省略例句，省略号表示截短。修订前核对传统词头、完整义项、词性及例句。标题、同形、义项数量和模型分数只用于分流。参见提案还需核对页码、词性、指向与汉译。
- 所有页面都需覆盖。输出优先级不能当作跳过阈值。若需要新例证，保留 deferred。
- 记录结论时使用 index.tsv 中完整 id 和 key。决策文件为 JSON 数组，每条含 id、key、status、reason。只接受明确的 kept 与 deferred。实际修改仍走项目原有覆盖层、建库与测试流程。

```sh
python3 -B tools/lexicon_packets.py "$p" --record "$d/decisions.json" --cache "$d/cache.json"
python3 -B tools/lexicon_packets.py "$d/next" --leads "$d/leads.tsv" --cache "$d/cache.json"
```

相同证据的保留项和待补证项留在 index.tsv，不再写进新清单。需要主动重查时，在新目录中用待补证 ID 作为 --scope，不传缓存。审计上游排除的项目不会自动重新出现。新增纸本照片、外部判断依据或规则升级时应主动重开受影响的 ID。不要将一次没有新提示视为整库已校对完毕。

## 历史回放

```sh
python3 -B tools/benchmark_lexicon.py verification/lexicon-097 verification/bench-097
```

需要本地 before/dictionary.db、对应版本摘要、before/leads.tsv、before/priority.csv、scope.json 和 results.csv。冷启动使用修改前数据库和本地详解，完成排序后才加载历史判定。旧批次涉及的规则此前已被开发者查看，因此这是回归测试。独立语言准确率须通过新样本盲审测量。

可选 --after-db 指向同批修改后数据库，配合 after/leads.tsv 和 cache.json 验证缓存。--vocab 指向本地 o200k_base.tiktoken，需 tiktoken。--model 指向包含 tokenizer.json 和 model_quantized.onnx 的本地文件夹，需 numpy、tokenizers 和 onnxruntime。脚本校验固定模型版本的文件哈希，不执行模型仓库代码。日常默认不启用模型。输入计数仅覆盖传给模型的文本，不含对话历史、输出和工具开销。
