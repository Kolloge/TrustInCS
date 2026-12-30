# Docker快速安装

## 把安装失败定位到客户端、守护进程或仓库

安装结束后先执行 docker context ls 和 docker context inspect，确认当前目标。远程 context 下，即使操作终端是自己的电脑，创建容器和挂载目录仍发生在远端守护进程所在环境。

### 一次只引入一个外部依赖

1. docker --version 只验证本地 CLI 能启动。
2. docker version 再验证客户端与服务端 API 通信。若失败，核对 context 和 DOCKER_HOST，不要先重装镜像。
3. docker image inspect hello-world 检查目标环境缓存。已有镜像时用 docker run --pull=never --rm hello-world 隔离仓库网络因素。
4. 若缺少镜像，再单独拉取并记录目标架构和摘要。异构开发机上遇到格式错误，先比较镜像平台与执行平台。

每步保留命令、退出码和目标 context。切换 context 后先重复第二步，避免把两个运行环境的结果拼在一起。

继续阅读 [Docker基础概念](docker-base-one.md)。

## 先确定运行位置

Linux 主机按 [Docker Engine 安装指南](https://docs.docker.com/engine/install/) 选择发行版。macOS 可使用 [Docker Desktop](https://docs.docker.com/desktop/setup/install/mac-install/)。公司设备先确认允许的运行方式。避免把旧版安装日志当成当前环境的命令清单。

## 分层验证

```sh
docker context show
docker version
docker info
docker run --rm hello-world
```

先确认 context 指向预期的本机环境。version 只有 Client 输出时先检查守护进程、套接字权限和 context。Server 正常但拉取失败时，再检查仓库地址、代理与网络。最后一步会下载镜像并创建一次性容器，退出后镜像仍保留。

Linux 上访问 Docker 套接字通常意味着较高的主机权限，不要为了消除报错而将其开放给所有用户。



---

[返回 TrustInCS 目录](../../../../README.md)
