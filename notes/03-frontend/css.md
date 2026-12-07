# CSS 基础

先读 [HTML 起步](../../examples/01-frontend/02-html-starter.html)，再按编号比较新闻排版示例。

## 三种引入方式

行内样式直接写在元素上：

```html
<span style="color: gray;">发布时间</span>
```

内部样式放在页面 head 中：

```html
<style>
  .date { color: rgba(128, 128, 128, 0.5); }
</style>
<span class="date">发布时间</span>
```

外部样式使用独立文件，在 head 中引用：

```html
<link rel="stylesheet" href="css/news.css">
```

## 选择器与常见属性

| 写法 | 含义 |
| --- | --- |
| `p` | 所有 p 元素 |
| `.date` | class 包含 date 的元素 |
| `#title` | id 为 title 的元素 |
| `color` | 文字颜色，可用命名颜色、十六进制、rgb 或 rgba |
| `line-height` | 行高 |
| `text-indent` | 首行缩进，如 2em |
| `margin / padding` | 外边距 / 内边距 |

配套文件：[新闻样式表](../../examples/01-frontend/css/news.css)。观察浏览器开发者工具中的样式覆盖关系，并尝试更改颜色、行高和间距。
