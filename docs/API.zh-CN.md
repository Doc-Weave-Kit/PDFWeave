# PdfWeave API 参考

[中文首页](../README.zh-CN.md) · [English](API.md) · [AI 指南](AI-GUIDE.zh-CN.md)

[文档](#文档) · [组件](#组件) · [页面](#页面) · [富文本](#富文本) · [表格](#表格) · [SCSS](#scss) · [字体](#字体) · [图片](#图片) · [SVG](#svg) · [附件](#附件) · [流式输出](#流式输出)

示例默认导入以下类型。所有长度都以 PDF 点计，72 点为一英寸。物理页面左上角是原点，向右、向下为正。构建器可变，每个请求独立创建文档，不要在并发请求间修改共享组件。

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Blocks.Side.*;
import java.nio.file.*;
```

## 文档

| 接口 | 行为 |
| --- | --- |
| `PdfWeave.open(Path file)` | 新建或覆盖文件。父目录应已存在。文档管理并关闭文件流。 |
| `PdfWeave.open(OutputStream out)` | 直接写入空流。关闭文档会刷新流，调用者负责关闭流。 |
| `property(String key, String value)` | 写入 PDF Info 字典。常用键有 Title、Author、Subject、Keywords、Creator。支持 Unicode 值，自定义键满足 `[A-Za-z][A-Za-z0-9_-]{0,79}`，重名覆盖。 |
| `scss(Path)`、`scss(String source)` | 追加 UTF-8 外部样式文件或源码，影响后续页面。 |
| `font(String alias, Path file[, int faceIndex])` | 用唯一别名注册字体，集合下标从 0 开始。 |
| `attach(Path)`、`attach(String filename, byte[] data)` | 先注册附件再创建链接。文件名唯一且不能含路径分隔符。 |
| `page(Page section)` | 立即排版并输出，返回当前文档。一个固定尺寸分节可能产生多页。 |
| `pageCount()` | 返回已写出的物理页数，包含封面。 |
| `close()` | 校验跳转目标，写入字体、目录树、属性、交叉引用及文件尾。文档至少需要一页。重复关闭安全。 |

```java
try (PdfWeave pdf = PdfWeave.open(Paths.get("daily.pdf"))) {
    pdf.property("Title", "Daily dispatch").property("CostCenter", "EU-14")
       .scss(Paths.get("examples/report.scss"))
       .page(Page.auto(450).add(text("Summary").css("title")));
}
```

## 组件

`Component` 是函数式接口，方法为 `Blocks.Block<?> render()`。Java 参数承担组件属性的作用。组件可以直接返回块，也可以通过 lambda 在排版时创建一棵新组件树。没有外部布局 XML，也没有跨页面的组件状态同步。

```java
static Component tile(String team, int count) {
    return () -> stack(5, text(team).css("label"),
        text(Integer.toString(count)).css("number")).css("panel");
}

static Component dashboard() {
    return () -> stack(16,
        columns(new double[]{2, 1}, 12, tile("North", 80), tile("West", 40)),
        columns(10, tile("A", 12), tile("B", 13), tile("C", 15)),
        table(2, 1).header("All teams", "Total").row("Requests", "120"));
}
```

| 工厂方法 | 布局 |
| --- | --- |
| `stack(double gap, Component... children)` | 纵向排列，高度为所有子项高度与间隔之和。 |
| `columns(double gap, Component... children)` | 任意数量等宽栏，顶部对齐，高度取最高栏。后面的正文块恢复整行宽度。 |
| `columns(double[] weights, double gap, Component... children)` | 先减去栏间距，再按正权重分配剩余宽度。每栏对应一个权重。 |
| `space(double height)` | 占位空间，与所在容器的间距叠加。 |
| `block.css(String classes)` | 替换类名列表，例如 `"panel dark"`。类名前不加点。适用于文字、组合、占位、图片和表格。 |

组合块整体排版。长文本和长表直接放进 `Page.add`，才能自动跨页。分栏内容不会自动续排到下一栏。

## 页面

| 方法 | 说明 |
| --- | --- |
| `Page.a4()` | 纵向 595.28 × 841.89 点。横向可调换宽高调用 fixed。 |
| `Page.fixed(double width, double height)` | 固定宽高，正文自动分页。每个方向最大 14,400 点。 |
| `Page.auto(double width)` | 按内容计算单页高度，包含页眉、页脚、页边距和浮层范围。超过限制时抛错。 |
| `margin(double)`、`gap(double)` | 统一页边距默认 32，块间距默认 8，均可设为 0。 |
| `add(Component...)` | 按顺序追加正文组件，可以多次调用。 |
| `css(String classes)` | 设置页面背景和继承的排版属性，页面几何由 Java 方法指定。 |
| `anchor(String name)` | 指向分节的第一个物理页。名称唯一、区分大小写，保留 `@` 前缀。 |
| `header(IntFunction<Component>)`、`footer(IntFunction<Component>)` | 为每一物理页调用一次，参数为从 1 开始的全局页码。自动测量和预留空间，省略即不显示。 |
| `cover(Blocks.Picture)` | 图片等比缩放铺满，超出部分居中裁切。背景自身不增加正文高度。 |
| `at(double x, double y, double width, Component)` | 坐标相对纸张左上角。按调用顺序叠加到正文上方，不挤开正文。 |

```java
pdf.page(Page.fixed(612, 792).cover(image(Paths.get("cover.jpg")))
    .at(42, 96, 480, text("Operations").css("title")));
pdf.page(Page.a4().anchor("detail")
    .header(n -> text("Operations / EU"))
    .footer(n -> columns(10, rich().page("Cover", 1),
                         text("Page " + (n - 1)).css("right")))
    .add(text("Results")));
```

封面独立成节，正文可用 `n - 1` 从 1 重新编号。一次流式输出时还不知道最终页数。如需印刷总页数，应预先计算。背景和浮层会在本节续页重复。

## 富文本

`text(String)` 带初始文本，`rich()` 创建空文本。二者都返回 `Blocks.Text`。下列调用均追加文本片段并返回当前构建器。

| 方法 | 效果 |
| --- | --- |
| `add(String)` | 保留换行，制表符替换为四个空格。 |
| `span(String value, String classes)` | 指定局部类名，可变更字体、颜色和背景。 |
| `bold(String)` | 创建 `span.bold` 片段。 |
| `link(String label, String url)` | 有主机名的 HTTP 或 HTTPS 绝对地址。 |
| `jump(String label, String name)` | 文档内部命名跳转，可先引用后声明。 |
| `page(String label, int pageNumber)` | 从 1 开始的物理页码。内容可能增减时优先使用命名锚点。 |
| `attachment(String label, String filename)` | 引用先前注册的附件。 |

```java
pdf.page(Page.auto(400).anchor("index").add(
    rich().bold("01  ").jump("Detail", "detail").add("  /  ")
          .link("Source", "https://example.org/")));
pdf.page(Page.auto(560).anchor("detail").add(rich().jump("Contents", "index")));
```

按空格、连字符和中日韩字符换行，超长单词按 Unicode 码点切分。跨行链接逐行生成批注。固定页段落可按行分页。暂不处理复杂文字塑形、双向排版、字素簇级断行或自动字体回退。

## 表格

`table(double... weights)` 按比例分列，例如 `table(2, 1, 1)` 第一列占可用宽度的一半。

```java
Table t = table(2, 1, 1).css("ledger").repeatHeader(true)
    .header(cell("Team").rowspan(2), cell("Requests").colspan(2))
    .header("Closed", "Open")
    .row(cell("Service"), cell("30"), cell("2").background("#ffead7"))
    .row(cell("Total").colspan(2), cell("32").border(true, TOP));
pdf.page(Page.a4().add(t));
```

| 接口 | 用法 |
| --- | --- |
| `header(String...)`、`header(Cell...)` | 追加表头行。多行表头整体测量。 |
| `repeatHeader(boolean)` | 默认 true。设为 false 时只在首段显示。表头与第一组数据一起排版。 |
| `row(String...)`、`row(Cell...)` | 保存一行数据，适合小表。 |
| `rows(Iterable<Cell[]>)` | 按需读取。需重复渲染时每次返回新的迭代器。 |
| `rows(Iterable<T>, Function<? super T, Cell[]>)` | 延迟映射业务对象，数据库游标由调用方关闭。 |
| `cells(String...)` | 返回 `Blocks.Cell[]`，适合在映射器里使用。 |
| `cell(String)`、`cell(Component)` | 单元格可以容纳文字、图片、嵌套表格或组合组件。 |
| `colspan(int)`、`rowspan(int)` | 正整数，包含当前格。后续行跳过已经占用的列。 |
| `Cell.css(String)` | 设置表头 th 或普通格 td 的类名。 |
| `background(String)` | 覆盖背景色，transparent 清空背景。 |
| `border(boolean, Side...)` | 设置选定边的显隐，不传方向表示四边。后一次设置覆盖同一条边。 |

```java
Table rows = table(2, 1).header("Team", "Count")
    .rows(java.util.Arrays.asList("A", "B"), team -> cells(team, "100"));
Blocks.Cell fork = cell("").border(false).border(true, TOP, LEFT, RIGHT);
```

方向包括 TOP、RIGHT、BOTTOM、LEFT。相邻格仍可能画出共用边，画分叉树时建议全部无边框起步，再逐条打开。单元格内联只提供限定方法，不接受任意 style 字符串。[查看树形示例](../src/test/java/io/github/docweavekit/pdf/Examples.java)。

等所有跨行都闭合后才能换页。表头与正文独立处理，不能跨越它们合并。重叠、缺格、跨行未闭合、单组超过空白页容量都会报错。嵌套表格会整体测量。固定页顶层表格保留当前页、表头和正在读取的行组。

## SCSS

`scss(Paths.get("report.scss"))` 加载 UTF-8 文件。字符串重载接收源码。变量在当前文档中生效，先定义后引用。支持单行和块注释、逗号列表、嵌套后代选择器、`&`、通配符、元素和多个类名。类优先于元素，同等优先级后写覆盖，最后应用单元格内联属性。

```scss
$rule: #cad9d7;
.ledger {
  td, th { padding: 6 8; border: 0.5 solid $rule; }
  th { background-color: #10334a; color: white; }
  td {
    &.total { font-weight: bold; text-align: right; }
    &.branch { border-style: none; border-top-style: solid; }
  }
}
```

| 选择器 | 范围 |
| --- | --- |
| `page` | 页面背景和可继承文字属性 |
| `stack`、`columns`、`space`、`image`、`table`、`text` | 块级外观和文字样式 |
| `tr` | 作为父节点传递文字属性 |
| `th`、`td` | 表头、普通格，默认内边距 5，内部包含具体组件 |
| `span`、`span.bold`、`span.link` | 富文本片段，适用文字和背景属性 |

| 属性 | 取值 |
| --- | --- |
| `font-family` | 单个已注册别名，默认 Helvetica |
| `font-size`、`line-height` | 正数字号默认 11。正数行高倍数默认 1.35。 |
| `font-weight`、`font-style` | normal、bold 或 100 至 900 的整百值，600 以上含 600 为粗体。字形支持 normal 和 italic。 |
| `text-align`、`vertical-align` | left、center、right。剩余垂直空间按 top、middle、bottom 对齐。 |
| `color`、`background`、`background-color` | `#RGB`、`#RRGGBB`、black、white、gray、grey、red、green、blue、yellow、orange。背景可设 none 或 transparent。 |
| `padding`、`padding-{方向}`、`min-height` | CSS 顺序的一至四个长度或单边长度。最小外部高度包含内边距。 |
| `border`、`border-{方向}` | 例如 `1 solid #008877` 或 `none`。线条中心在盒子边缘。 |
| `border-style`、`border-color`、`border-width` | 单值，可指定单边如 `border-left-color`。样式支持 solid、none、hidden。只有颜色不会打开隐藏边框。 |

方向用 top、right、bottom、left。裸数字、pt 和 px 按同一数值处理。当前不支持通用 Sass 编译、导入、混入、函数、计算、伪类、媒体查询或 CSS 布局。

## 字体

```java
pdf.font("Body", Paths.get("Body-Regular.ttf"))
   .font("Body-Bold", Paths.get("Body-Bold.ttf"))
   .font("Han", Paths.get("NotoSansCJK-Regular.ttc"), 2)
   .scss("page { font-family: Body; } span.han { font-family: Han; }");
pdf.page(Page.auto(520).add(rich().bold("Trend  ").span("月度趋势", "han")));
```

选择有嵌入授权的字体。具体集合的字体顺序需自行核对。TrueType 字体嵌入完整字面，包含 CID 到字形的映射及 Unicode 映射。TTC 按下标提取字体。JDK 能读取的 OpenType CFF 使用带 Unicode 映射的 Type 3 字形轮廓。内置 Helvetica 使用 WinAnsi，不嵌入文件。

用 `-Bold`、`-Oblique`、`-BoldOblique` 后缀注册对应字形，缺少变体时仍用基础字体。缺字直接报错。暂不支持模拟粗体、可变字体坐标或彩色表情。完整嵌入 TrueType 会增加文件大小。

## 图片

| 方法 | 行为 |
| --- | --- |
| `image(Path)`、`image(byte[])`、`image(BufferedImage)` | 通过 ImageIO 解码，或直接使用已有位图。覆盖 PNG、JPEG、BMP 和 GIF 首帧。透明通道使用软蒙版。 |
| `svg(Path)`、`svg(String xml)` | UTF-8 文件或内联 SVG，默认 2 倍栅格化。 |
| `svg(String xml, double scale)` | 指定栅格化倍率，小图标放大时可提高倍率。 |
| `Picture.width(double)` | 设置显示宽度并保留原始比例。 |
| `Picture.size(double width, double height)` | 指定宽高比例，超出可用宽度时一起缩小。 |

默认占满可用宽度。重复图标应复用同一张不再修改的图片。解码后统一压缩 RGB 数据，JPEG 不保留原始压缩字节。

## SVG

通过 Java2D 渲染透明位图。浮在图片上的 PDF 文本可选择，SVG 内文字使用系统字体并成为图片的一部分。SVG 内部 CSS 与报表 SCSS 独立。

| 功能 | 范围 |
| --- | --- |
| 几何 | viewBox、数值宽高、分组、圆角矩形、圆、椭圆、线、多边形、折线、路径、简单文字 |
| 路径 | 绝对和相对的 M L H V C S Q T A Z |
| 引用 | 本地 defs、`use href="#id"`、xlink:href、symbol 内容。拒绝外部引用和循环引用。 |
| 绘制 | 填充、描边、线宽、端点、连接、透明度、evenodd、简单元素、类和 ID 规则、SVG 内部 style 声明 |
| 渐变 | 线性或中心径向渐变，至少两个不同位置的色标，支持颜色及透明度。默认以对象边界为基准，用户空间使用数值坐标。 |
| 阴影 | feDropShadow，或模糊、偏移、填色的简化阴影组合。模糊标准差上限为输出图像的 32 像素。 |
| 变换 | translate、scale、rotate、matrix、skewX、skewY |

参考 [badge.svg](../examples/badge.svg)。不支持任意滤镜图、嵌入图片、外部样式、脚本、动画、裁切路径和蒙版。部分未知属性会被忽略。单图上限为 1,600 万像素，带滤镜或透明度图层的上限为 400 万像素。使用可信资源，并在解码前限制输入大小。

## 附件

```java
pdf.attach(Paths.get("appendix.pdf")).attach(Paths.get("data.xlsx"));
pdf.page(Page.auto(480).add(rich()
    .attachment("Appendix", "appendix.pdf").add("   ")
    .attachment("Spreadsheet", "data.xlsx")));
```

PDF 使用 GoToE 指向内嵌文件第一页。其他扩展名使用覆盖在标签上的 FileAttachment 批注。所有文件也会登记在附件列表。如果点击无效，可以从阅读器的附件面板打开或另存。Excel 和 ZIP 能否直接打开，取决于阅读器、本地程序及企业安全策略。参见 [Adobe 附件说明](https://helpx.adobe.com/acrobat/desktop/edit-documents/use-links-and-attachments/open-attachment.html)。

## 流式输出

```java
response.setContentType("application/pdf");
response.setHeader("Content-Disposition", "attachment; filename=\"report.pdf\"");
try (PdfWeave pdf = PdfWeave.open(response.getOutputStream())) {
    pdf.page(Page.a4().add(table(1, 1).header("Item", "Count").row("A", "20")));
}
```

无需回退输出流，也无需预先计算 Content-Length。关闭文档时才写入传统交叉引用，不支持线性化渐进预览。文件和响应缓冲可能延迟实际字节到达。已发出的内容无法撤回。

内存包括当前页指令、测量结果、单个段落、当前行组、图片缓冲、字体、压缩中的附件、对象偏移、页引用和命名跳转。长表避免连续调用大量 `row`，参考 [LargeTable.java](../src/test/java/io/github/docweavekit/pdf/LargeTable.java)。传统交叉引用偏移最多十位十进制数。

非法尺寸、网格、链接或输入可能抛出 `IllegalArgumentException`。文件操作和关闭可能抛出 `IOException`，流写入可能抛出 `UncheckedIOException`。出错后丢弃不完整输出。要求完整发布时先写临时文件，成功关闭后再改名。关闭后的文档不能复用。
