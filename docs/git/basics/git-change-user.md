# Git 修改提交用户账户及名称

## 为什么改完配置，历史提交仍然显示旧作者？

在临时仓库里连续创建两次提交，只在第二次之前改变本地 user.name。运行后先看到 Lab B update，再看到 Lab A init。用 git cat-file -p HEAD 和 git cat-file -p HEAD~1 查看 author 与 committer 两行，名字和邮箱已固定在各自提交对象中。

在协作场景，author 通常指原始改动作者，committer 指创建当前提交对象的人。应用他人补丁时二者可以不同。排查署名问题先查 git var GIT_AUTHOR_IDENT，再对比 git var GIT_COMMITTER_IDENT，并检查环境变量是否覆盖仓库配置。

不要为了调整之后的显示名而改写已共享历史。修改历史对象会改变提交标识，并影响以它为祖先的后续提交。

在仓库根目录运行 [实验源码](../../../labs/git-lab.sh)。环境依赖见 [实验指南](../../../labs/README.md)。

```sh
sh labs/git-lab.sh
```

继续阅读 [Git 基础操作](git-base-op-one.md)。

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
