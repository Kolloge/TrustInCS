# Docker快速安装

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
