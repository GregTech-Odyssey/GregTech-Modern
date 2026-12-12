# AGENTS.md

## GTO 团队规范（必须遵守）

本仓库（GregTech-Modern，GTO fork）与 GTOCore、GTO AE2 fork 属同一项目组。开始任何 Java/Kotlin 代码修改前，必须阅读并遵守 GTOCore 的权威规范：

- 编码规范：[`CODING_GUIDELINES.md`](https://github.com/GregTech-Odyssey/GTOCore-Main/blob/0.6.0/CODING_GUIDELINES.md)
- Agent 协作约定与任务路由：[`AGENTS.md`](https://github.com/GregTech-Odyssey/GTOCore-Main/blob/0.6.0/AGENTS.md)

以上使用 GitHub 上 GTOCore-Main `0.6.0` 分支的规范作为权威来源；开始编码前通过链接阅读相关章节，完成后对照实际 diff 自查。尤其遵守容器/热路径性能、异常处理、事件注册、配方逻辑，以及只依据本地 fork 实际源码的要求。

## GTM 配方双仓同步（硬性）

GTOCore **不会加载 GregTech-Modern（GTM）仓库中的配方**。因此，任何在本仓库新增的游戏配方（包括 Java 配方注册/数据生成以及相关配方资源）都必须同时在 GTOCore 仓库实现一份对应配方；只改 GTM 会导致 GTOCore 游戏内缺少该配方。两边都要检查配方语义、输入输出、条件与平衡保持一致，并分别按各自仓库的配方规范实现。

开始配方任务前，确认两个仓库工作区状态，定位两边实际的配方注册位置；GTOCore 侧按其 `AGENTS.md` 路由读取生成资源、配方逻辑等相关说明。完成后分别检查两边 diff，并核实两份配方一致。若任务明确只讨论/修复 GTM 上游通用逻辑而非新增游戏配方，不适用双仓新增要求；若无法确定是否属于游戏配方，先检查调用链并确认，不要默默遗漏 GTOCore 同步。

## 通用协作

- 动手前查看 `git status`，只改当前任务相关文件，不要覆盖其他未提交工作。
- 代码改动按 GTOCore 规范执行适用的格式与构建检查；结束时报告实际运行的检查。
- 未经明确要求，不自动提交或推送。
