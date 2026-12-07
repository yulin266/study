# Java SE 示例

对应 [Java SE 笔记](../../notes/01-java-se/README.md)。类名和包名按主题整理，所有示例均可单独阅读。

| 主题 | 入口类（study.javase. 后缀） | 笔记章节 |
| --- | --- | --- |
| oop | `oop.SingletonDemo` | 10–14 |
| oop | `oop.InnerClassDemo` | 10–14 |
| oop | `oop.InterfaceDemo` | 10–14 |
| oop | `oop.AnonymousClassDemo` | 10–14 |
| arrays | `arrays.BubbleSortDemo` | 17 |
| arrays | `arrays.SelectionSortDemo` | 17 |
| strings | `strings.StringUtilsDemo` | 18–19 |
| exceptions | `exceptions.ExceptionHandlingDemo` | 20 |
| exceptions | `exceptions.LoginExceptionDemo` | 20 |
| collections | `collections.ListDemo` | 21 |
| collections | `collections.TypeCheckDemo` | 21 |
| io | `io.FileDemo` | 22 |
| io | `io.BufferedCopyDemo` | 22 |
| threads | `threads.ThreadDemo` | 23 |
| strings | `strings.StringDemo` | 18 |

从仓库根目录进入模块后运行：

```powershell
cd examples/00-java-se
mvn compile
java -cp target/classes study.javase.arrays.BubbleSortDemo
java -cp target/classes study.javase.strings.StringDemo
java -cp target/classes study.javase.io.BufferedCopyDemo
```

IO 默认输入 `data/word.txt`，默认输出 `target/word-copy.txt`，也可以传入源文件和目标文件路径。异常示例会故意触发并捕获异常；单例示例仅演示基础懒加载，尚未讨论并发。集合中保留了原始类型与类型判断写法，便于对照泛型章节。
