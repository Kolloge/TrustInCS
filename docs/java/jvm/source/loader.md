# 类加载：同名字节码为什么无法赋值

热部署后看到 Ticket cannot be cast to Ticket，先打印两个 Class 的 getClassLoader 和 getModule。名字相同只能证明二进制名相同。运行时类型还取决于定义它的加载器。

![流程图 · 收到符号引用、查询加载记录、委派或查找、定义 InstanceKlass、验证与准备、按需解析引用](../../../figures/jvm-loader.svg)

## 从发起加载到建立约束

[HotSpot 21 · classfile/systemDictionary.cpp 第 572 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/classfile/systemDictionary.cpp#L572) · `resolve_instance_class_or_null`

普通 ClassLoader.loadClass 在加载锁下查 findLoadedClass，再尝试父加载器或启动加载器，查找失败才调用 findClass。自定义实现可以改变委派。发起请求的子加载器可能拿到父加载器定义的类型。SystemDictionary 的解析路径会查询加载记录，在需要时进入加载流程，并协调并发请求。不要把每次常量池解析都计作一次磁盘读取。

链接时验证字节码与类型安全，准备静态字段的默认值，解析把符号引用变成运行时目标。解析可以延后。跨加载器的方法签名还会产生加载约束，例如父接口声明的返回类型与子实现引用的同名类型必须一致。共享 API 放在共同父加载器中，插件实现留在各自的子加载器，可避免把私有副本暴露到公共签名。

## 从异常出现的阶段反推入口

```text
loadClass 找不到请求的类 → ClassNotFoundException
虚拟机解析依赖失败 → 可能包装为 NoClassDefFoundError
同一定义加载器重复定义 → LinkageError
两个独立副本强制转换 → ClassCastException
```

查 SystemDictionary 时分别记录请求名、发起加载器和返回 Klass 的定义加载器。只按类名聚合日志会丢掉最重要的一列。第二次主动使用初始化失败的类也会得到 NoClassDefFoundError，继续查首次错误。

## 用完全相同的 class 文件制造两个类型

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep -F 'Probe$Ticket' load.log
```

第一次通过应用加载器加载，第二次 Copy 直接 defineClass，日志可见 __JVM_DefineClass__。断言比较同名且 isAssignableFrom 为假。副本只做身份比较，不执行其访问外部类的初始化逻辑。把第二次定义换成父委派的 loadClass，预期得到原 Class，此时否定断言会失败。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
