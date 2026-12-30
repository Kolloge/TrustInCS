# Git 基础操作

## 索引里的文件和工作区里的文件可以不同

实验在临时仓库中先写 first 并暂存，再用 second 覆盖工作区，然后提交。用 git show HEAD:note 读取提交中的 blob，结果仍为 first。git add 捕获当时的内容，后续编辑不会自动更新索引。

| 想检查的变化 | 命令 | 比较对象 |
| --- | --- | --- |
| 尚未暂存 | git diff | 工作区与索引 |
| 下次会提交 | git diff --cached | 索引与 HEAD |
| 一次提交改了什么 | git show HEAD | 提交与父提交 |

在脚本第一次 commit 前加 git diff 和 git diff --cached，核对同一路径的两组输出。初始提交还没有 HEAD，此时 --cached 会展示准备写入的全部新内容。脚本只操作新建临时目录，退出时自动清理。

在仓库根目录运行 [实验源码](../../../labs/git-lab.sh)。环境依赖见 [实验指南](../../../labs/README.md)。

```sh
sh labs/git-lab.sh
```

继续阅读 [Git 修改提交用户账户及名称](git-change-user.md)。

已有项目从 clone 开始，新项目才需要 init。协作前用 `git fetch origin` 更新远端引用，用 `git log --oneline HEAD..origin/main` 检查差异。提交前分别检查 git diff 与 git diff --cached，后者展示下次提交内容。下文删除分支的命令按需单独执行。

### 写在前面
目前IDE上操作git是更为便捷有效的手段，此处作为基础了解，业务上还是推荐直接使用IDE。

### 创建本地仓库

- 在项目目录位置执行git初始化操作
  - ```shell
    git init -b main
    ```
- 添加项目描述文件（可选）
  - ```shell
    git add README.md
    ```
- git add 只是将文件从工作区提交到版本暂存区，需要使用commit提交到仓库区
  - ```shell
    git commit -m "project init"
    ```
- 关联远程仓库与本地仓库
  - ```shell
    git remote add origin https://github.com/Kolloge/TrustInCS.git
    ```
- 将本地仓库区内容提交到远程仓库
    - ```shell
      git push -u origin main
      ```

### 拉取远程仓库内容

- 克隆远程仓库内容，获取远端分支引用，通常只检出默认分支
    - ```shell
      git clone https://github.com/Kolloge/TrustInCS.git
      ```
- 克隆指定分支
    - ```shell
      git clone -b test https://github.com/Kolloge/TrustInCS.git
      ```
    
### 查看状态

- 查看工作区状态，可见分支等
    - ```shell
      git status
      ```
- 查看远程仓库信息
    - ```shell
      git remote -v
      ```

### 分支操作

- 切换到指定分支
    - ```shell
      git checkout develop
      ```
- 创建并切换到指定分支
    - ```shell
      git checkout -b develop
      ```
- 查看本地分支
    - ```shell
      git branch
      ```
- 查看本地和远程分支
    - ```shell
      git branch -a
      ```
- 删除本地分支
    - ```shell
      git branch -d develop
      ```
- 创建远程分支
  - ```shell
      git push origin develop
      ```
- 删除远程分支
    - ```shell
      git push origin --delete develop
      ```

---

[返回 TrustInCS 目录](../../../README.md)
