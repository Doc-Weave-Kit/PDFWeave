# 布局、图片与表格实战

[中文 API](API.zh-CN.md) · [English](LAYOUT.md) · [四页示例源码](../src/test/java/io/github/docweavekit/pdf/LayoutGuideReport.java) · [页面与封面示例](../src/test/java/io/github/docweavekit/pdf/PageControlReport.java)

执行下列命令，得到 `target/examples/layout-guide.pdf` 和 `target/examples/symbols.pdf`。两份示例都自带图形和符号资源，不依赖系统字体。下面的片段使用相同的静态导入，分别在打开的 `pdf` 上调用。

```sh
mvn test
```

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;
import static io.github.docweavekit.pdf.PdfStyle.style;
import java.nio.file.*;
import java.util.*;
```

## 1. 从页面到组件

### 先算正文的可用空间

示例第一页宽 420 pt，左右边距各 24 pt，正文宽度为 372 pt。若再设置 `bodyPadding(0,10)`，正文可用宽度变成 352 pt，页眉和页脚仍为 372 pt。页面四边参数顺序为上、右、下、左，双参数为上下、左右，数值单位是 pt，1 英寸等于 72 pt。支持绝对长度的接口可以写 `"12mm"`，其余接口可以传 `points("12mm")`。

正文高度由纸张高度扣除上下边距、正文上下内边距、实际测量的页眉和页脚高度、对应间距得到。页眉组件自己的 padding 已计入测量高度。`gap` 控制正文兄弟块的间距。没有单独设置 `headerGap` 和 `footerGap` 时，两者跟随 gap。

```java
pdf.pageStyle(pageStyle().margin(24).gap(12)
    .header(n -> text("Operations").padding(4, 8))
    .footerContext(c -> text("Page " + c.pageNumber()
        + " / Section page " + c.sectionPageNumber()).right())
    .headerGap(14).footerGap(8)
    .evenPages(p -> p.marginLeft(32)));

pdf.page(Page.a4().fullBleed().cover(image(Paths.get("cover.png")), Fit.COVER));
pdf.page(Page.a4().firstSectionPage(p -> p.noHeader())
    .onPage(3, p -> p.bodyPadding(0, 10))
    .lastPage(p -> p.noFooter())
    .add(text("Summary"), pageBreak(), text("Details")));
```

封面计为第 1 页。`fullBleed()` 同时清空页眉页脚、页边距、正文内边距和间距。只去掉页眉页脚用 `noHeaderFooter()`。第二次调用 `pdf.page` 开始新的分节，该节第一页是全局第 2 页。第 3 页同时是该节末页。普通 `noFooter()` 回收高度，`lastPage` 只能改变预留区的显示，不能改变分页。

覆盖顺序为文档 PageStyle、分节 `Page.style(...)`、Page 直接设置。每一层先算普通属性，再按声明顺序匹配规则。PageStyle 不可变，保存链式调用的返回值。

### 选择容器

| 要完成的布局 | 写法 | 空间不足时 |
| --- | --- | --- |
| 一组内容整体移动 | `stack(8, a, b)` | 整体换页，空白页仍放不下则报错 |
| 标题、正文和表格连续排版 | `flow(8, a, b)` | 可跨页，子项按自身规则分页 |
| 左侧标题，右侧状态 | `row(a, spacer(), b)` | 文字可在槽内换行，整行不可拆 |
| 两栏比例 2 比 1 | `columns(new double[]{2,1}, 12, a, b)` | 两栏作为一个整体，不能自动串栏 |
| 标签或图例 | `wrap(a,b,c).columnGap(8).rowGap(4)` | 放不下的项另起一行，按整行分页 |
| 指标卡片 | `grid(3, a,b,c).gap(8)` | 每行三个轨道，跨列卡片整体移动 |
| 不可见的条件项 | `when(show, () -> a)` | false 时不调用工厂，不预留普通间距 |

### 分配宽度、间距与对齐

```java
pdf.page(Page.fixed(420, 496).margin(24).add(
    row(text("Requests").flex(1).minWidth(110),
        text("Q4").width(52).right(),
        text("88%").style(style().size(20)).right().flex(1).maxWidth(84))
        .gap(8).alignItems(AlignItems.BASELINE),
    grid(3, text("West").colSpan(2).padding(10), text("East").padding(10))
        .gap(8).alignItems(AlignItems.STRETCH),
    wrap(text("Pending").padding(4, 8), text("Reviewed").padding(4, 8))
        .columnGap(6).rowGap(4),
    spacer(),
    text("Approved").right()
));
```

- Row 先减掉两个 8 pt 间距和 52 pt 固定槽，剩下 304 pt。两个等权槽原本各 152 pt。右侧上限为 84 pt，剩余 68 pt 还给左侧，最终宽度为 220、52、84。百分比槽按扣除 gap 后的宽度计算。若所有最小宽度之和超出容器则报错。
- Grid 的单轨宽为 `(372 - 2 × 8) / 3`。跨两轨的组件还占中间的一个 gap。用 `colSpan(2)`，不要与表格单元格的小写 `colspan(2)` 混用。Grid 暂无跨行。Wrap 按文字、指定尺寸的图片或画布的自然宽度排布，复杂组件可用 `basis(fixed(96))` 明确宽度。
- `BASELINE` 对齐有基线的文字，适合大小数字与单位。`STRETCH` 让可伸展的外框等高，不拉伸文字，固定高度和最大高度仍生效。`justifyContent(SPACE_BETWEEN)` 只分配弹性槽用完后剩余的空间，枚举全名为 `JustifyContent.SPACE_BETWEEN`。
- `marginTop(12).marginX(6)` 在边框外留白，`padding(8)` 在边框里留白。相邻外边距直接相加，容器 gap 另算。固定页面正文起始处省去首块上外边距。要保留页首留白，用页面的 `bodyPaddingTop`。
- 横向 `spacer(2)` 参与弹性权重分配。纵向 spacer 放在固定高度页面的正文顶层，分配当前页剩余高度，不会把内容推过页脚。自动高度页面没有预设剩余空间。

### 分页、溢出和分层

```java
pdf.page(Page.a4()
    .at(Area.BODY, Position.BOTTOM_LEFT, text("Internal")).offset(0, -2)
    .add(ensureSpace(96),
         text("Findings").keepWithNext(),
         flow(6, text("First paragraph"), text("Second paragraph"))
             .padding(8).pageDecoration(PageDecoration.CONTINUOUS),
         responsive(ctx -> ctx.width() >= 420
             ? row(text("Trend"), spacer(), text("Q4"))
             : stack(4, text("Trend"), text("Q4"))),
         overlay(space(80).style(style().background("#ECF5F4")),
             center(text("Preview")), bottomRight(text("Draft")).offset(-8, -6))));
```

`ensureSpace(96)` 在固定页剩余高度不足时请求换页，不预留空白，不保证后续整段同页。标题用 `keepWithNext()`，需要整体移动的小块用 `keepTogether()`。多页 flow 默认 `CLONE`，每页有完整边框和内边距。`CONTINUOUS` 在中间断开处省去上下边框和相应内边距。文本段首段尾的最少行数用 `orphans(2).widows(2)`。

绝对浮层可选 `Area.PAGE` 纸面、`Area.MARGIN` 页边距内框、`Area.BODY` 正文区。九个 Position 从 TOP_LEFT 到 BOTTOM_RIGHT，向右和向下为正。局部 overlay 只由底层决定尺寸，上层按声明顺序绘制，必须在底层范围内。浮层不占正文空间，底部签名需要避让正文时用 spacer 或 footer。responsive 返回整体排版的组件，换页后宽度变化可能再次调用，工厂应无副作用，避免在里面消费一次性游标。

| 需要的效果 | 选择 |
| --- | --- |
| 金额、条款必须完整 | 默认 `Overflow.ERROR`，取消高度限制让内容参与分页 |
| 截取固定高度的装饰块 | `.fixedHeight(72).overflow(Overflow.CLIP)`，链接热区也裁剪 |
| 只保留完整的摘要行 | `.maxHeight(48).overflow(Overflow.ELLIPSIS)`，至少容纳一行。固定行数可用 `.maxLines(2).ellipsis()` |
| 缩小整体内容 | `.maxHeight(100).shrinkToFit(.75)`，所需倍率低于 75% 时报错 |

**迁移提示** 旧代码依赖 fixedHeight 或 maxHeight 自动裁剪时，请显式设置 CLIP。两种高度限制都会使组件整体测量。

## 2. 图片、SVG 与封面

### 先确定画框，再选缩放方式

图片有三个尺寸。源尺寸是位图的像素数或 SVG 视口大小。画框决定布局占位。绘制尺寸由 fit 决定，可以大于画框，超出的部分会裁掉。普通图片默认等比占满可用宽度。只想缩放且保留比例，优先指定一边或使用 `scale`。固定卡片里的照片需要两个尺寸和适配模式。

```java
Path photo = Paths.get("photo.png");
Path logo = Paths.get("logo.svg");
pdf.page(Page.auto(420).margin(24).add(
    image(photo).width("45mm"),
    image(photo).height(64),
    svg(logo).scale(.5),
    image(photo).size(240,120).contain(),
    image(photo).size(240,120).cover().position(.5,0)
));
pdf.page(Page.a4().fullBleed()
    .cover(image(photo).position(.75,.25), Fit.COVER)
    .at(Area.PAGE, Position.BOTTOM_LEFT, text("Field notes")).offset(30,-30));
```

### 阅读样张第 2 页

源图 160 × 80，画框 180 × 136，宽度倍率 1.125，高度倍率 1.7。下表使用居中锚点。浅灰色代表画框内未被图片覆盖的区域。

| 模式 | 绘制尺寸 | 结果与用途 |
| --- | --- | --- |
| `contain()` | 180 × 90 | 上下各留 23 pt，适合图表、Logo 和截图 |
| `cover()` | 272 × 136 | 左右各裁 46 pt，适合照片和满版背景 |
| `fitWidth()` | 180 × 90 | 横向铺满，较高的原图会在上下被裁 |
| `fitHeight()` | 272 × 136 | 纵向铺满，较窄的原图会留左右空白 |
| `fit(Fit.NONE)` | 160 × 80 | 保持原尺寸，较大的原图会被裁剪 |
| `scaleDown()` | 160 × 80 | 原图放得下就保持尺寸，过大才按 CONTAIN 缩小 |
| `fit(Fit.FILL)` | 180 × 136 | 横纵缩放倍率不同，圆会变成椭圆 |
| `cover().position(1,.5)` | 272 × 136 | 保留右侧，左侧裁掉 92 pt |

该样张中，按宽与完整显示的效果相同，按高与铺满的效果相同。换成竖版照片时，两组关系可能互换。只有 `size(w,h)` 没有显式 fit 或 scale 的旧写法会沿用拉伸行为。单独 `width` 或 `height` 会替代之前设置的尺寸。画框宽度超过父容器时，两个维度一起缩小。

### 裁剪、定位与复用

```java
Path asset = Paths.get("brand.svg");
Picture first = pdf.picture("brand", () -> svg(asset))
    .size(170, 90).contain();
Picture second = pdf.picture("brand", () -> svg(asset))
    .size(170, 90).cover().position(1, .5);
pdf.page(Page.auto(420).margin(24).add(columns(12, first, second)));
```

- `position(x,y)` 的取值均为 0 到 1，分别控制横向和纵向。左上角位移为 `(框宽 - 绘制宽) × x`、`(框高 - 绘制高) × y`。裁剪时为负值，留白时为正值。它不检测人物或主体。`offset` 是额外的绘制偏移，不改变占位。
- `scale(.5)` 表示缩至一半。没有画框时按原始尺寸或指定单边缩放，受父容器宽度限制。有画框时先适配再缩放。仅有 size 和 scale 时按 CONTAIN 起算。`svg(asset).rasterize(3)` 改变采样密度，通常用来提高滤镜效果，显示大小仍由布局控制。
- `pdf.picture` 每个文档每个键只加载一次源文件，返回独立的无样式视图。不同文件要用不同键。放在表格里的重复图标尤其适合复用。
- `Page.cover` 的画框恒为整页，默认为居中 COVER，显式 Fit 参数优先于图片自身设置。背景不占正文高度，不会自动取消页眉页脚。只放背景的封面应使用固定页。普通图片则参与正文分页。

## 3. 表格

### 先选列宽模型

| 场景 | 定义 | 计算方式 |
| --- | --- | --- |
| 全部按权重 | `table(2,1,1)` | 内宽的 50%、25%、25% |
| 固定列与弹性列 | `table(fixed(80),percent(25),auto())` | 内宽 400 时依次为 80、100、220 |
| 纯百分比 | `table(percent(60),percent(40))` | 无固定列和 auto 时必须合计 100% |
| 全固定列 | `table(fixed(100),fixed(180)).center()` | 自然内宽 280，在父容器中居中 |
| 每条记录有 Java 字段 | `table(column(...), column(...)).rows(records)` | 用 getter、条件样式和自定义渲染器 |

外框使用 `width(300)`、`width("120mm")`、`width("90%")` 或 `widthPercent(90)`。从实际外框中扣除左右外边距、左右 padding 才得到列内宽。`cellPadding` 则在每个单元格内部继续扣除。示例中容器可用 500 pt，表格宽 84% 得到 420 pt，两侧各 10 pt 内边距后内宽为 400 pt。

```java
Table summary = table(fixed(80), percent(25), auto())
    .width("84%").center().padding(0,10).cellPadding(5,8)
    .header(cell("Team").rowspan(2), cell("Requests").colspan(2))
    .header("Closed", "Open")
    .row(cell("West").rowspan(2), cell("36"), cell("4"))
    .row("21", "2")
    .footer(cell("Total").colspan(2), cell("63"))
    .headerStyle(style().background("#123448").color("white").bold())
    .columnStyle(style().right(),1,2);
pdf.page(Page.fixed(548,360).margin(24).add(summary));
```

`auto()` 只允许一列，它接收剩余空间，不扫描数据。没有 auto 时，固定列与百分比列必须恰好填满内宽。例如 `fixed(100),percent(50)` 的自然内宽为 200。显式要求内宽 300 时列总宽只有 250，会报错。表格百分比宽度相对父容器，列百分比相对表格内宽。

### 合并、样式和数据映射

上例第一行的 Team 占两行，因此第二行只写两个表头。West 的下一行也只传两列。不要为空位传字符串占位。跨行链条组成一个不可拆的行组。行组不能跨过表头、正文和汇总的边界。每个物理行都要恰好覆盖网格，不允许重叠。

下例可直接使用 Java 8 的 Integer 列表。样张第 3、4 页用相同思路渲染 15 行，实际数据受业务模型控制。

```java
List<Integer> values = Arrays.asList(12, -3, 7);
Table ledger = table(
    column("Change", (Integer n) -> n).width(92).right()
        .format("#,##0").styleIf(n -> n < 0, style().color("#B8481F").bold()),
    column("Review", (Integer n) -> n).auto()
        .render(n -> n < 0 ? text("Check") : rich().wingdings(1,0xD8).add(" Accepted")))
    .rows(values)
    .cellPadding(5,8).alternateBackground("#EBF4F5")
    .repeatHeader(true).empty(text("No records").center())
    .footer("16", "Net change")
    .minRowsOnFirstPage(3).minRowsOnLastPage(2).keepFooterWithRows(2);

pdf.page(Page.a4().add(ensureSpace(110), text("Adjustments").keepWithNext(), ledger));
```

- getter 返回原值。条件样式按原值判断。数字使用 DecimalFormat 的 ROOT 区域格式，自定义 render 优先。null 生成空单元格并跳过条件和渲染器。比率 0.88 用 `format("0%")` 显示为 88%。
- 多列统一应用 `columnStyle(style,1,2)`，物理列索引从 0 开始。合并列按起始列选取样式。常见优先级为主题、表头或正文默认、交替底色、列样式、单元格样式。内层文本的显式样式还可覆盖继承值。
- 数据源可以是 `Iterable`。手工映射可用 `.rows(records, r -> cells(...))`。流式数据放在固定页的 `Page.add` 或 `flow`。资源由调用方在 `pdf.page` 返回后关闭，不要把同一个只读一次的迭代器用于两份报表。

### 页尾控制与冲突处理

| 方法 | 实际效果 |
| --- | --- |
| `repeatHeader(true)` | 默认开启，跨页时重新放置完整表头，配合至少一个可放下的行组 |
| `minRowsOnFirstPage(3)` | 开始位置只能放两行且能够换页时，把表格开头移到下一页 |
| `minRowsOnLastPage(2)` | 在结尾预看两行，尽量避免最后一页只有一行数据 |
| `keepFooterWithRows(2)` | 有 footer 时，尽量将汇总和末两条数据放在一起 |
| `empty(component)` | 无数据时保留表头，输出跨所有列的提示，省略汇总 |

三个行数参数都按正文物理行计算，不含表头和汇总。0 表示关闭，负数报错。末页与汇总要求都开启时按较大的行数考虑。引擎只向前读取，预看窗口可能延伸至整个跨行组。窗口越大，越多数据会在落页前被读取。若保留行数与实际高度冲突，优先保持行组完整并保证分页推进。单个行组连同必须重复的表头在空白页也放不下时仍报错。

### 排查布局问题

在第一页前启用 `pdf.debug(true).debugLayout(Paths.get("layout.json"))`。给表格加 `.id("teams")`，在 JSON 中查看页码、换页原因、组件尺寸和单元格索引。宽度报错先检查父容器实际内宽和固定列总宽。高度报错检查图片、跨行组合计高度和重复表头。大表外面不要包 stack、fixedHeight 或 keepTogether。

## 4. Wingdings 字符位置与按需嵌入

[对照样张源码](../src/test/java/io/github/docweavekit/pdf/SymbolReport.java) 生成五种向右符号。最常用的半实心箭头是第一套的十六进制 0xD8，十进制 216，对应 Unicode U+2B9A。带横杆且下边加深的是第三套的 0x5B，上边加深用 0x5D。

```java
pdf.page(Page.auto(360).add(
    Wingdings.rightArrow().style(style().size(24).color("#087775")),
    rich().add("Pending  ").wingdings(1, 0xD8).add("  Approved"),
    Wingdings.symbol(3, 0x5B),
    text(Wingdings.code(0x52)).style(style().font("Wingdings 2"))
));
```

默认使用基于 Noto 字形制作的三套兼容字体，具体外观与微软原版有差别。[来源与许可](../src/main/resources/pdfweave/NOTICE.txt) 随 JAR 分发。按需加载字体，只有实际绘制的字库才随 PDF 嵌入，每个用到的 TrueType 字库整套嵌入。代码使用 1、2、3 选择符号集，支持传统槽位和 0xF000 加槽位的写法，未定义的槽位可能报缺字。

如果拥有允许服务器使用和文档嵌入的原版授权，在使用任何符号前调用 `pdf.wingdings(Paths.get("private-fonts"))`，目录内按需提供 `wingding.ttf`、`wingdng2.ttf`、`wingdng3.ttf`。显式指定目录后，缺少被调用的文件会报错。也可在有分发授权的私有类路径 `/pdfweave/` 提供同名文件。不要将原版字体提交到公开仓库。

## 片段排版和绘制顺序

[PanelReport](../src/test/java/io/github/docweavekit/pdf/PanelReport.java) 将仪表盘、分区表格、重复卡片标题和分页小计组合成[完整报表](../examples/output/enterprise.pdf)。先扣除物理页页眉页脚，再扣除容器内外边距、片段标题和页脚，表格再预留表头及小计高度。多行合并的单元格整组放置。小计过高会报错。长表格和 Code 直接放在 `card(...).allowSplit()` 下。

阴影先于渐变或纯色填充，圆角路径裁剪子元素，恢复裁剪后绘制外边框。给阴影留外边距，给圆角附近的文字留内边距。装饰线不参与测量。参见[组件指南](COMPONENTS.zh-CN.md)和[阴影对照](../examples/output/panel-comparison.pdf)。
