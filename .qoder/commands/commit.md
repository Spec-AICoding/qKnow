---
description: 依据 commit-pr 规范生成提交信息
---
分析当前 `$ARGUMENTS` 改动，按规范生成 commit message：
- 格式 `<type>(<scope>): <subject>`，subject ≤50 字符、首字母小写、句尾无句号
- type ∈ feature/fix/docs/style/refactor/test
先只输出提交信息文案。输出后，询问用户是否代为执行 `git add` / `git commit`；只有在用户确认后，才复述将要执行的具体命令并运行。未经确认绝不自动提交。
提交成功后，先询问用户是否运行安全扫描（`security-scan` 技能的深度审查）；确认后可执行扫描并展示结果。
无论是否扫描，扫描结束后再单独询问用户是否 `git push` 到远程；同样需确认后才执行，且绝不 force push 到 main/master，只推当前分支。
