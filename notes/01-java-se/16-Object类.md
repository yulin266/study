# Object 类

`java.lang.Object` 是所有 Java 类继承层次的根。未显式声明父类的类默认继承 Object。

| 方法 | 含义 |
| --- | --- |
| `toString()` | 对象的文字表示；默认形式由类名、@ 和哈希值的十六进制表示组成，不是内存地址接口 |
| `equals(Object)` | 默认判断是否为同一对象引用，业务类可以重写为内容比较 |
| `hashCode()` | 返回哈希值，不保证不同对象得到不同值 |
| `getClass()` | 返回对象运行时类型对应的 Class 对象 |

重写 equals 时应同时重写 hashCode：equals 相等的两个对象，hashCode 必须相等；hashCode 相同不代表 equals 相等。

联系 [类、对象与属性](07-类对象与属性.md)、[字符串](18-字符串.md) 和 [HashSet](21-04-HashSet.md) 阅读。
