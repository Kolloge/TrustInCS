# Git 修改提交用户账户及名称

在目标仓库中先查生效值与来源，再按仓库设置提交身份。以下邮箱为示例，公开提交时可使用 GitHub 提供的 noreply 地址。

```sh
git config --show-origin --get user.name
git config --show-origin --get user.email
git config --local user.name "Example Contributor"
git config --local user.email "contributor@example.org"
git var GIT_AUTHOR_IDENT
```

修改只影响后续提交。若推送被拒绝，应检查远端地址、登录身份和仓库写权限。提交作者与认证账号可以不同。



---

[返回 TrustInCS 目录](../../../README.md)
