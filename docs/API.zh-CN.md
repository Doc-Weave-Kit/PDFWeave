# PdfWeave API 参考

[中文首页](../README.zh-CN.md) · [English](API.md) · [AI 指南](AI-GUIDE.zh-CN.md) · [布局、图片裁剪与表格分页实战](LAYOUT.zh-CN.md)

[文档](#文档) · [组件](#组件) · [页面](#页面) · [富文本](#富文本) · [分叉树](#分叉树) · [表格](#表格) · [Theme](#theme) · [字体](#字体) · [图片](#图片) · [SVG](#svg) · [附件](#附件) · [流式输出](#流式输出)

示例默认导入以下类型。所有长度都以 PDF 点计，72 点为一英寸。物理页面左上角是原点，向右、向下为正。构建器可变，每个请求独立创建文档，不要在并发请求间修改共享组件。

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.Blocks.Side.*;
import java.nio.file.*;
```

## 组件 API

[流式组件](COMPONENTS.zh-CN.md) 介绍片段页眉页脚、尺寸、表格回调、绘制层、阴影、装饰线、Card、Code、词法分析、书签和页码引用。接口兼容 Java 8。原有单值圆角在面板上默认裁剪内容，可用 `.clip(false)` 关闭。字体度量取代了固定的 1.5 pt 偏移和 0.55 pt 线宽。需要保留链接又隐藏下划线时使用 `.underline(false)`。

```java
Heading review = heading(1, "review", "Review");
pdf.page(Page.a4().add(toc(review), totalPages()));
pdf.page(Page.a4().add(
    review.keepWithNext(),
    card(code("int count = 42;\nreturn count;")
        .language(Language.JAVA).theme(CodeTheme.GITHUB_LIGHT)
        .fontSize(10).lineNumbers().startLine(100).wrap(true).padding(10))
        .macos().title("Review.java").radius(10).shadow()
        .allowSplit().repeatHeader(),
    text("Invalid").underline(u -> u.wavy().color("#cc3344")
        .width(0.8).offset(0.5).amplitude(1.2).wavelength(4)),
    pageRef("review")
));
```

## 布局控制入口

[布局、图片裁剪与表格分页实战](LAYOUT.zh-CN.md) 详细说明以下方法，附四页实例和符号编号。

| 场景 | 接口 |
| --- | --- |
| 外边距 | `margin(t,r,b,l), marginX(v), marginY(v), marginTop/Right/Bottom/Left` |
| 动态排列 | `wrap(...), grid(n,...), colSpan(n), rowGap(v), columnGap(v), spacer(weight)` |
| 分页 | `ensureSpace(v), flow(...).pageDecoration(PageDecoration.CONTINUOUS)` |
| 表格 | `minRowsOnFirstPage(n), minRowsOnLastPage(n), keepFooterWithRows(n)` |
| 定位 | `Page.at(Area.BODY, Position.BOTTOM_LEFT, block), overlay(base, center(block))` |
| 自适应 | `responsive(ctx -> ctx.width() > 400 ? wide : narrow)` |
| 符号 | `Wingdings.rightArrow(), Wingdings.symbol(set,slot), rich().wingdings(set,slot)` |

## 横向布局与排版诊断

```java
// import static io.github.docweavekit.pdf.Blocks.*;
row(
    text("Regional sales").flex(1),
    text("Q4").width("25%").right()
).gap(10).alignItems(AlignItems.CENTER);
```

标签按文字自然宽度排列时用 `row`，等分或按权重分栏时用 `columns`。两者都支持固定宽度、百分比、弹性分配、对齐与间距。[ReportOptions.java](../src/test/java/io/github/docweavekit/pdf/ReportOptions.java) 生成正式 PDF、带辅助线的调试 PDF 和独立的布局 JSON，并演示数字条件样式、表尾汇总和省略号。

### 尺寸和迁移

- `row(...)` 或 `row(gap, ...)` 按一行整体排版。未指定宽度的文字优先使用自然宽度，空间不足时可收窄换行。指定宽度的图片和画布预留对应宽度。其他未分配的项共享剩余空间。`columns` 保持原有的等分或权重分配。
- 子组件用 `.basis(fixed(60))`、`.basis(percent(25))` 或 `.flex(2)`。文字可用 `.width(60)` 或 `.width("25%")` 指定横向槽位。先扣间距再算百分比，弹性项按权重共享剩余空间。无法满足宽度约束时抛出布局异常。
- `alignItems` 支持 `AlignItems.START`、`CENTER`、`END`、`BASELINE` 和 `STRETCH`。弹性宽度分配后还有空余时，可设 `justifyContent(JustifyContent.SPACE_BETWEEN)`，也支持 `START`、`CENTER`、`END`、`SPACE_AROUND`。
- `minWidth`、`maxWidth`、`minHeight` 限制外框尺寸，单位为磅。`fixedHeight` 和 `maxHeight` 会整体测量，超出默认报错。显式选择 `overflow(Overflow.CLIP)` 裁剪，文本可选 ELLIPSIS，等比缩小使用 `shrinkToFit(.75)`。需要跨页时保留普通流式排版。约束冲突会报错。
- 迁移时注意隐藏项不再占用纵向间距或列表编号，显式 `space(0)` 仍占位。fragment 改变颜色时保留父容器的间距，需要零间距时用 `flow(0, ...)`。富文本跨样式断词时考虑完整单词，在宽度允许时避免常见中文标点出现在错误的行首或行末。设置 keepWithNext 的文本可移出末尾几行与下一块同页。

### 文字排版

- Text 和 PdfStyle 支持 `firstLineIndent` 首行缩进、`hangingIndent` 续行缩进、`letterSpacing` 字距、`wordSpacing` 词距和 `paragraphGap` 段间距，均为非负磅值。`lineHeight(1.4)` 是正数倍行高。显式段落边界增加间距，页首不额外留白。
- `text(value).maxLines(2).ellipsis()` 限制两行，在末行可容纳时加省略号。省略 ellipsis 则直接截断。`justifyLastLine()` 让末行也两端对齐。`justifyLimit(3)` 将每处额外拉伸限制在 3 磅。
- `rich().strikeThrough("旧值").underline("新值").add(" m").superscript("2")` 给局部文字加删除线、下划线和上标。下标用 `subscript("2")`。Text 和 PdfStyle 上的无参版本用于整体样式。

### 表格规则

- `column("Amount", Sale::amount).right().styleIf(v -> v < 0, NEGATIVE).render(v -> text(v.toString()))` 按 getter 返回类型推断参数。直接从方法引用、lambda 或 `DataColumn.Getter<T,V>` 链式调用。null 输出空白并跳过规则和渲染器。渲染器优先于数字格式。未提供渲染器时仍可直接返回 Component。
- `columnStyle(NUMBER, 1, 3)` 使用从 0 开始的物理列号，作用于正文和汇总行。跨列单元格取起始列。依次应用主题、区域默认样式、交替底色、批量列样式、单列或单元格样式、按声明顺序匹配的条件样式。内容组件可覆盖继承的文字样式。
- `footer(cell("Total").colspan(2),cell("42"))` 只在数据末尾输出一次。汇总行组可以整体移至下一页并遵循重复表头设置。跨行不能越过表格区域。没有记录时保留表头，如设 `empty(text("No records"))` 则用一整行显示提示，省略汇总行。

### 诊断与资源

- `pdf.debug(true)` 保留默认辅助线。用 `pdf.debug(PdfWeave.Debug.BOUNDS, PdfWeave.Debug.CELLS)` 自由组合标记。其他选项有 PADDING、BASELINE、FONT、FONT_SIZE、WEIGHT、DIMENSIONS、COORDINATES、IDS、OVERFLOW 和 BREAKS。图上标签为简短 ASCII，完整标签保留在 JSON 中。
- 在首页前调用 `pdf.debugLayout(path)`，导出 UTF-8 JSON，包含物理页、换页原因、父节点编号、标签、单元格位置、字体、尺寸和纵向溢出。以左上角为原点，单位为磅。诊断元数据在关闭前保存在内存。路径须与 PDF 分开，两个文件分别发布。
- `pdf.picture("brand", () -> svg(path)).width(80)` 每次返回独立的无样式视图。同一文档内每个键首次载入的 SVG 或位图会复用，尺寸在载入后指定。关闭文档释放注册引用。主题索引与后备字体字形缓存仅在当前写入器生效。

## 共享样式与自绘组件

从 `PdfStyle` 静态导入 `style`，从 `Blocks` 静态导入 `canvas`。把样式常量放在 [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java)，各报表分别创建文档。[CanvasReport.java](../src/test/java/io/github/docweavekit/pdf/CanvasReport.java) 展示了如何绘制矢量柱状图并复用表头。

```java
public static final PdfStyle BASE = style().font("Helvetica").fontSize(11);
public static final PdfStyle HEADER = BASE.derive().bold().center()
    .background("#17365D").color("#FFFFFF");
```

```java
Component progress = () -> canvas("18mm", d -> {
    d.text("76%", 0, 0, d.width, BASE.bold());
    d.fillRoundRect(0, 24, d.width, 8, 4, "#E4EBF1");
    d.fillRoundRect(0, 24, d.width * .76, 8, 4, "#007568");
}).clip();
```

- 无参 `derive()` 可省略。每次设置都返回独立样式。`derive(other)` 按属性覆盖。支持 `bold()`、`italic()`、`wrap()` 及其布尔重载、`noWrap()`、`left()`、`center()`、`right()`。样式可传给块、`cell("Name").style(HEADER)` 和 `rich().span("Name", BASE)`。
- `BASE.font("Helvetica","Han")` 逐码点选择第一个有字形的字体。每份文档须注册所有非内置别名。逗号分隔别名。都缺字时报错。测宽、自动换行和绘制使用同一选择规则。
- `fontSize(11)` 与 `size(11)` 等价。支持 `fontSize("14px")`、`Page.fixed("210mm","297mm")`、`table(fixed("32mm"),auto()).width("90%")`、图片和树节点宽度。其他磅值参数可用 `points("4mm")`。**迁移提示** 原先按 1pt 解释的 1px 现在是 0.75pt。要保留旧尺寸，把旧值的 px 后缀换成 pt。
- `canvas(height, painter)` 占满可用宽度。`canvas("80mm","30mm", painter)` 固定外宽和内容高度，左右内边距从宽度中扣除。画布作为整体分页，超宽或无法装进单页时报错。默认允许越界，`.clip()` 只保留内容区。
- Drawing 以内容区左上为原点，向右、向下为正，单位为磅。使用 `width`、`height`、`line`、`fillRect`、`strokeRect`、`fillRoundRect`、`fillCircle`、`strokeCircle`、`text`、`image` 及 Java2D Shape。`measureText(text, style)` 计算未换行时最长一行的宽度，不含内边距。`translate`、`scale`、`rotate(角度,x,y,回调)` 和 `clip` 只影响回调内的操作。正角度为顺时针。回调结束后 Drawing 失效。

## 纵向分页与段落对齐

[FlowReport.java](../src/test/java/io/github/docweavekit/pdf/FlowReport.java) 可直接运行，生成两页报表，包含字段映射、重复表头和附件。

```java
// import static io.github.docweavekit.pdf.Blocks.*;
// import static io.github.docweavekit.pdf.PdfStyle.style;
pdf.page(Page.a4().add(flow(8,
    text("Quarterly review").style(style().size(18), style().bold()).keepWithNext(),
    rich().paragraph(style().justify())
          .add("Sales grew in ").bold("four regions").add(" during the quarter.")
          .paragraph("Finance team", style().right().italic())
          .orphans(2).widows(2),
    table(column("Region", Region::name).auto(),
          column("Sales", Region::sales).width(110).right().format("#,##0.00"))
        .rows(regions).id("sales").headerStyle(HEADER)
        .bodyStyle(style().size(10)).alternateBackground("#EFF5F8")
).padding(4)));
```

- 整个文本块可用 `text(value).justify()`。在 `rich()` 内用 `paragraph(style().justify())` 或 `paragraph(value, style().right())` 切换段落。对齐作用于整行，行内可用 span 改字体、颜色。自动换行时分配英文词间距和相邻中日韩文字的字间距。段尾、手动换行以及没有可调间隙的单词保留自然间距。
- `flow(gap, ...)` 可纵向跨页，`stack(gap, ...)` 整体移动，固定页面可用 `pageBreak()` 主动换页。带样式的 fragment 在页面正文中也保留内边距和继承的文字样式。
- 迁移提示：连续调用 `.style(...)` 现在按顺序合并，后设置的同名属性优先。若只需要最后一份样式，请去掉前面的调用。

### 排版规则

- 每个 flow 页面片段都保留内边距、背景和边框。多个 flow 可嵌套并共用当前物理页。分栏、stack、单元格、单个列表项、树和画布仍整体排版。有无样式的 fragment 都沿用父容器间距。需要指定间距时用 flow。
- `keepTogether()` 将组件整体测量并移动。`keepWithNext()` 将最后一个片段与下一个同级组件的开头放在同页，主动换页优先。开头、结尾或连续的换页符不会增加多余页面。自动高度页和整体排版的容器不接受主动换页。
- `orphans(n)` 指定段落跨页前最少保留的行数，`widows(n)` 指定跨页后最少保留的行数，均默认为 1。完整短段落不受影响。无法满足约束时抛出异常。用 `.id("sales")` 标记组件，表格行组超高时给出物理页、从 1 开始的正文行号、表头高度、所需和可用高度。
- `paragraph(...)` 新起一段，不插入空行。该段可继承的文字属性和对齐方式持续到下一段。内边距、块级装饰、额外行距和分页由外层 Text 统一控制。各段需独立背景或内边距时用多个 Text。段内可混排粗体和链接，两端对齐时点击区域与文字同步移动。
- `PdfStyle.combine(BASE, EMPHASIS)`、`block.style(BASE, EMPHASIS)`、单元格样式和行内 span 可复用定义时已解析的属性。每个单元格拥有独立的边框状态。

### 字段列和附件

- `table(column(...), ...).rows(records)` 返回普通 Table，先绑定数据再调用 Table 方法。getter 可返回组件、普通值或 null（空白）。数字格式使用 Locale.ROOT 的 DecimalFormat，其他格式可由 getter 自行处理。全不指定列宽时等分。混合宽度时最多一个省略宽度的列或一个显式 `auto()` 列占用剩余空间。
- Theme 默认值之后依次应用 `headerStyle` 或 `bodyStyle`、偶数正文行的 `alternateBackground`、列或单元格覆盖。隔行底色跨页连续计算。
- `attach(name, inputStream)` 保留调用方输入流的所有权。`attach(name, out -> exportWorkbook(out))` 接受可抛 IOException 的生成回调。回调可关闭局部输出流，不能保留该流或重入当前 PDF 写入器。文件和回调附件分块压缩，支持取消检查，长度用间接对象记录。先注册附件再创建链接。
- 进度采样包含正在排版的页面段，耗时以整毫秒计。取消回调无法中断阻塞中的数据提供方。

## 文档

| 接口 | 行为 |
| --- | --- |
| `PdfWeave.open(Path file)` | 父目录应已存在。先在同目录暂存，成功关闭后再发布。 |
| `PdfWeave.open(OutputStream out)` | 直接写入空流。关闭文档会刷新流，调用者负责关闭流。 |
| `property(String key, String value)` | 写入 PDF Info 字典。常用键有 Title、Author、Subject、Keywords、Creator。支持 Unicode 值，自定义键满足 `[A-Za-z][A-Za-z0-9_-]{0,79}`，重名覆盖。 |
| `theme(Theme)` | 追加 Java 主题，影响后续页面。 |
| `font(String alias, Path file[, int faceIndex])` | 用唯一别名注册字体，集合下标从 0 开始。 |
| `attach(Path)`、`attach(String filename, byte[] data)` | 先注册附件再创建链接。文件名唯一且不能含路径分隔符。 |
| `page(Page section)` | 立即排版并输出，返回当前文档。一个固定尺寸分节可能产生多页。 |
| `pageCount()` | 返回已写出的物理页数，包含封面。 |
| `close()` | 校验跳转目标，写入字体、目录树、属性、交叉引用及文件尾。文档至少需要一页。重复关闭安全。 |

```java
try (PdfWeave pdf = PdfWeave.open(Paths.get("daily.pdf"))) {
    pdf.property("Title", "Daily dispatch").property("CostCenter", "EU-14")
       .theme(Theme.theme().role("title", PdfStyle.style().size(22).bold(true)))
       .page(Page.auto(450).add(text("Summary").role("title")));
}
```

## 组件

`Component` 是函数式接口，方法为 `Blocks.Block<?> render()`。Java 参数承担组件属性的作用。组件可以直接返回块，也可以通过 lambda 在排版时创建一棵新组件树。没有外部布局 XML，也没有跨页面的组件状态同步。

```java
static Component tile(String team, int count) {
    return () -> stack(5, text(team).role("label"),
        text(Integer.toString(count)).role("number")).role("panel");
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
| `block.role(String classes)` | 替换类名列表，例如 `"panel dark"`。类名前不加点。适用于文字、组合、占位、图片、表格和树。 |

stack 和分栏整体排版。需要跨页的正文和表格放入 `Page.add` 或 `flow`。分栏内容不会自动续排到下一栏。

## 页面

| 方法 | 说明 |
| --- | --- |
| `Page.a4()` | 纵向 595.28 × 841.89 点。横向可调换宽高调用 fixed。 |
| `Page.fixed(double width, double height)` | 固定宽高，正文自动分页。每个方向最大 14,400 点。 |
| `Page.auto(double width)` | 按内容计算单页高度，包含页眉、页脚、页边距和浮层范围。超过限制时抛错。 |
| `margin(all)`、`margin(vertical, horizontal)`、`margin(top, right, bottom, left)` | 纸边距默认 32 pt，作用于页眉、正文和页脚。支持 `marginTop/Right/Bottom/Left` 单边覆盖。 |
| `bodyPadding(...)` | 仅缩小正文区，默认为零。参数顺序及单边写法与 margin 相同。 |
| `gap(v)`、`headerGap(v)`、`footerGap(v)` | 正文块间距默认 8 pt。页眉、页脚与正文的间距各自默认跟随 gap。显式设置后独立生效。 |
| `noHeader()`、`noFooter()`、`noHeaderFooter()` | 取消对应区域并释放其高度和间距。 |
| `fullBleed()` | 取消页眉页脚，清空页边距、正文内边距和块间距，重置页眉页脚间距。 |
| `add(Component...)` | 按顺序追加正文组件，可以多次调用。 |
| `role(String classes)` | 设置页面背景和继承的排版属性，页面几何由 Java 方法指定。 |
| `anchor(String name)` | 指向分节的第一个物理页。名称唯一、区分大小写，保留 `@` 前缀。 |
| `header(IntFunction<Component>)`、`footer(IntFunction<Component>)` | 为每一物理页调用一次，参数为从 1 开始的全局页码。未设置的属性沿用上层配置。返回 null 或空 fragment 会释放对应空间。 |
| `cover(Blocks.Picture)` | 默认居中等比铺满整张纸。可用图片的 fit 或 `cover(picture, Fit)` 覆盖。背景不增加正文高度，也不自动取消页眉页脚。 |
| `at(double x, double y, double width, Component)` | 坐标相对纸张左上角。按调用顺序叠加到正文上方，不挤开正文。 |

### 配置优先级与自动分页

`PageStyle.pageStyle()` 创建不可变配置，链式修改会返回新值。`pdf.pageStyle(style)` 替换后续分节的默认配置。每次 `pdf.page(...)` 创建一个分节，固定高度分节可能输出多个物理页。优先级由低到高为文档默认配置、`Page.style(style)`、页面直接设置。每层先应用普通属性，再按声明顺序应用命中的规则。同一属性后者覆盖前者，未设置的边沿用上层值。

- 页边距、正文内边距、间距和组件 `padding` 接受点数或带单位的字符串，例如 `"3mm"`。用 `header(n -> row(...).padding(4, 8))` 设置页眉内部留白。正文内边距不影响页眉、页脚、背景和绝对定位的浮层。
- `firstPage`、`oddPages`、`evenPages` 和 `onPage(3, ...)` 按全局页码匹配。`firstSectionPage` 匹配本分节第一页。`onPage(n -> n >= 3, p -> p.marginLeft(28))` 接收页码条件。规则不能嵌套。
- `headerContext`、`footerContext` 和 `onPageContext` 提供 `PageContext`。全局 `pageNumber()` 与分节 `sectionPageNumber()` 均从 1 开始。`width()`、`height()` 是纸张尺寸，自动高度在排版前为 0。封面也计入页码。
- 每页先解析规则，再测量正文。宽度改变时，剩余文字重新换行，表头与待排的跨行组重新测量。数据源按顺序读取一次，固定列和不可分割组件必须能放进目标页。
- `Page.lastPage(p -> p.noFooter())` 只修改当前分节末页的显示，仍保留原来的空间。替换内容不能高于已预留的区域，不能修改页边距、间距或内边距。原回调先用于测量，替换回调只在末页执行。需要回收空间时，对已知页码使用 `onPage`。

```java
import static io.github.docweavekit.pdf.Blocks.*;
import static io.github.docweavekit.pdf.PageStyle.pageStyle;

// 在报表生成方法中调用
pdf.pageStyle(pageStyle().margin("12mm", "16mm").gap(8)
    .header(n -> text("Operations").padding(4, 8))
    .footer(n -> text("Page " + n).right().paddingTop(4))
    .headerGap(12).footerGap(6)
    .onPage(3, p -> p.noHeader().marginTop(18)));

pdf.page(Page.a4().fullBleed().cover(image(coverFile).position(.5, .25), Fit.COVER));
pdf.page(Page.a4().footer(n -> text("Summary").right())
    .add(image(chartFile).size(320, 160).contain()));
```

```java
pdf.page(Page.fixed(612, 792).cover(image(Paths.get("cover.jpg")))
    .at(42, 96, 480, text("Operations").role("title")));
pdf.page(Page.a4().anchor("detail")
    .header(n -> text("Operations / EU"))
    .footer(n -> columns(10, rich().page("Cover", 1),
                         text("Page " + (n - 1)).role("right")))
    .add(text("Results")));
```

封面独立成节，正文可用 `n - 1` 从 1 重新编号。一次流式输出时还不知道最终页数。可以用 totalPages() 在关闭文档时填入总页数。背景和浮层会在本节续页重复。

## 富文本

`text(String)` 带初始文本，`rich()` 创建空文本。二者都返回 `Blocks.Text`。下列调用均追加文本片段并返回当前构建器。

| 方法 | 效果 |
| --- | --- |
| `add(String)` | 保留换行，制表符替换为四个空格。 |
| `span(String value, String classes)` | 指定局部类名，可变更字体、颜色和背景。 |
| `bold(String)` | 创建 `bold` 片段。 |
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

按空格、连字符和中日韩字符换行，超长单词按 Unicode 码点切分。跨行链接逐行生成批注。固定页段落可按行分页。暂不处理复杂文字塑形、双向排版、字素簇级断行或系统字体自动发现。

### 行间距和视觉补偿

`gap(pt)` 只增加同一段落内相邻两行的距离，取非负数。本页片段有 N 行时，只增加 `(N - 1) × gap` 点。首行基线到段首、末行到段尾的距离保持不变。单行没有额外间距，分页处也不会留下空隙。`line-height` 仍决定行框本身的高度。默认 `wrap(true)` 自动换行，`noWrap()` 等价于 `wrap(false)`，保留显式换行符，单行过宽时报错。

普通文本、富文本、图片（含 SVG 和封面）、单元格均支持 `offset(x, y)`、`offsetX(x)`、`offsetY(y)`。右移和下移为正，重复设置会替换对应轴的偏移。`span(value, classes, x, y)` 可单独微调一段文字，也可以在添加任意片段后立即用 `runOffset(x, y)`。片段背景、下划线和链接热区跟随文字移动。单元格偏移只移动内容，边框和底色保持原位。偏移不占空间，不影响分页，数值过大可能覆盖相邻内容。

```java
Blocks.Text label = rich().bold("ABC").runOffset(0, 0.6)
    .span("   12", "amount", 1, -0.5).gap(3);
Blocks.Picture icon = svg(Paths.get("examples/badge.svg")).width(18).offset(-1, 0.5);
```

## 分叉树

[Java 源码](../src/test/java/io/github/docweavekit/pdf/LayoutExamples.java) · [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java) · [三页效果对照](../examples/output/layout.pdf)

```java
Tree.Node review = node("In review", 42).noWrap()
    .incoming(c -> c.color("#a64223").width(2));
Tree flow = tree(node("Requests", review,
    node(text("Assign a service owner").gap(3)).width(100).padding(6, 9)))
    .direction(Tree.Direction.TOP_DOWN)
    .align(Tree.Align.CENTER).nodeAlign(Tree.Align.CENTER)
    .levelAlign(Tree.LevelAlign.MIDDLE)
    .levelGap(38).siblingGap(16)
    .connector(c -> c.orthogonal().radius(7).width(1.5).color("#08786b")
        .endArrow(a -> a.type(Connector.Arrow.TRIANGLE).length(10).width(9).gap(2)));
```

| API | 用法 |
| --- | --- |
| `tree(root)`、`node(label, children...)` | 树可以放入任意组件容器。用 `Node.add(...)` 追加子节点。也可以传入标签加 `Number` 或一个 `Component`。树和节点都可通过 `role(classes)` 选择样式。 |
| `direction(...)` | 默认 `TOP_DOWN`，还可以用 `BOTTOM_UP`、`LEFT_RIGHT`、`RIGHT_LEFT`。文字保持正向。 |
| `align(...)`、`nodeAlign(...)` | 前者控制整树在容器中的位置，后者控制节点在各自子树内的位置。默认都是 `CENTER`。节点的 `LEFT`、`RIGHT` 对于纵向树表示靠左、靠右，对于横向树表示靠上、靠下。 |
| `levelAlign(...)` | 在同层内沿生长方向对齐，支持 `START`、`MIDDLE`（默认）、`END`。节点内文字默认水平、垂直居中。 |
| `levelGap(pt)`、`siblingGap(pt)` | 层间距默认 30，同级子树间距默认 16。必要时自动扩展层间距容纳箭头。 |
| `nodeWidth(pt)`、`minNodeHeight(pt)` | 整树的默认宽度和最小高度。单个节点可以设 `width(pt)`、`autoWidth()`、`minWidth(pt)`、`maxWidth(pt)`、`minHeight(pt)`。宽度包含内边距，默认四边各 8。 |
| `wrap(boolean)`、`noWrap()` | 可设在树或节点上。自动宽度先测量内容，空间不足时压缩允许换行的节点，再计算高度。固定宽度会自动换行并撑高。禁止换行且一行放不下会报错。 |
| `equalNodeWidth()`、`equalNodeHeight()` | 分别使用满足全部约束的共同宽度、测量得到的最大高度。不同固定宽度无法同时满足等宽要求，会报错。 |
| `fitWidth()` | 最小宽度仍然放不下时，整棵树连同链接热区等比缩小。未开启时会报错。固定页放不下会整树移到下一页，空白页仍要能容纳整树高度。 |

`connector(c -> ...)` 设置整树连线。`Node.outgoing(...)` 覆盖到直接子节点的连线，`Node.incoming(...)` 可单独设置当前节点的入线。多条正交分支共用的主干和横线采用父节点的出线样式，各子节点控制自己的分支末段。路径和箭头均为 PDF 矢量图形。

- `orthogonal().radius(0).noArrow()` 是默认的直角分叉。正半径可画圆角。另有 `straight()` 直连、`curve()` 曲线、`none()` 隐藏。线条支持 `color(String)`、`width(pt)`、`dashed(on, off)` 和 `solid()`。
- `arrow(type)` 设置末端箭头。`startArrow` 和 `endArrow` 接受类型或回调。`arrowSize(pt)` 同时设定两端的长度和宽度。回调支持 `type`、`size`、`length`、`width`、`gap` 和 `color`。类型有 `Connector.Arrow.NONE`、`TRIANGLE`、`HOLLOW_TRIANGLE`、`OPEN`、`DIAMOND`、`HOLLOW_DIAMOND`、`CIRCLE`、`BAR`。

## 表格

`table(double... weights)` 按比例分列，例如 `table(2, 1, 1)` 第一列占可用宽度的一半。

```java
Table t = table(2, 1, 1).role("ledger").repeatHeader(true)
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
| `Cell.role(String)` | 设置表头 th 或普通格 td 的类名。 |
| `background(String)` | 覆盖背景色，transparent 清空背景。 |
| `border(boolean, Side...)` | 设置选定边的显隐，不传方向表示四边。后一次设置覆盖同一条边。 |

```java
Table rows = table(2, 1).header("Team", "Count")
    .rows(java.util.Arrays.asList("A", "B"), team -> cells(team, "100"));
Blocks.Cell fork = cell("").border(false).border(true, TOP, LEFT, RIGHT);
```

方向包括 TOP、RIGHT、BOTTOM、LEFT。相邻格仍可能画出共用边，用表格手动画分叉线时建议全部无边框起步，再逐条打开。单元格内联只提供限定方法，不接受任意 style 字符串。[查看树形示例](../src/test/java/io/github/docweavekit/pdf/Examples.java)。

等所有跨行都闭合后才能换页。表头与正文独立处理，不能跨越它们合并。重叠、缺格、跨行未闭合、单组超过空白页容量都会报错。嵌套表格会整体测量。固定页顶层表格保留当前页、表头和正在读取的行组。

### 宽度、内边距与基线

```java
Table grid = table(fixed(80), percent(25), auto(), fixed(20))
    .widthPercent(90).center().padding(5, 25).cellPadding(4, 8)
    .row(cell("West").paddingLeft(12), cell("96%").offsetY(0.5),
         cell("On schedule"), cell("A").padding(1));
Table exact = table(fixed(80), fixed(160)).width(240).row("Item", "Amount");
```

- `width(pt)` 固定表格外宽。`widthPercent(p)` 相对所在容器的可用宽度计算，取值 `0 < p <= 100`。最后一次设置生效。默认靠左，`center()` 让各页片段居中。
- 可逐列传入或传 `Column[]`。百分比的基数为扣除表格左右内边距后的网格宽。上例可用宽 500 时，表格外宽 450，内部网格宽 400，四列依次为 80、100、200、20。最多一个 `auto()`，剩余宽度必须大于零，不需要遍历数据。
- 没有 `auto()` 时各列必须恰好占满网格。纯百分比列之和必须为 100。含固定列且未指定表格宽度时，网格宽为固定列之和除以剩余比例。其余情况默认占满可用宽度。表格不能超出容器。
- 所有块、节点和单元格都支持 `padding(all)`、`padding(上下, 左右)`、`padding(上, 右, 下, 左)` 和 `paddingTop/Right/Bottom/Left(pt)`。表格的 padding 位于每页网格四周。`cellPadding(...)` 和 `cellPaddingTop/Right/Bottom/Left(pt)` 同时设置表头及正文单元格。每一边单独覆盖，优先顺序为单元格内联、表格单元格默认值、Theme。
- 默认同一行内未跨行的文字单元格对齐首行基线。行高按基线上下各自最大需求计算，计入内边距。跨行或无基线的内容默认垂直居中。可以用 Theme 的 `vertical-align` 另行指定。仅需视觉补偿时用小幅偏移。

## Theme

样式与主题均不可变。按调用顺序逐属性覆盖，后定义的主题优先。可继承的文字属性先来自父组件，再应用元素和角色定义、块内联样式及显式内边距。用 `derive` 复用样式，`bold(false)`、`wrap(false)` 可显式关闭。角色是普通名字，`within` 限定祖先角色。

```java
PdfStyle base = PdfStyle.style().color("#112f45").size(12);
Theme report = Theme.theme()
    .element("page", base)
    .role("heading", base.derive(PdfStyle.style().size(22).bold(true)))
    .within("ledger", "td", "amount", PdfStyle.style().set("text-align", "right"));
pdf.theme(report).page(Page.a4().add(text("Summary").role("heading"),
    text("Details").style(base.bold(false))));
```

| 元素 | 范围 |
| --- | --- |
| `page` | 页面背景和可继承文字属性 |
| `stack`、`columns`、`space`、`image`、`table`、`text` | 块级外观和文字样式 |
| `tree`、`node`、`connector` | 树容器、节点、连线。节点和连线均从树继承。 |
| `tr` | 作为父节点传递文字属性 |
| `th`、`td` | 表头、普通格，默认内边距 5，内部包含具体组件 |
| `span`、`bold`、`link` | 富文本片段，适用文字和背景属性 |

| 属性 | 取值 |
| --- | --- |
| `font-family` | 一个或多个按顺序排列的已注册别名，默认 Helvetica |
| `font-size`、`line-height` | 正数字号默认 11。正数行高倍数默认 1.35。 |
| `font-weight`、`font-style` | normal、bold 或 100 至 900 的整百值，600 以上含 600 为粗体。字形支持 normal 和 italic。 |
| `text-align`、`vertical-align` | left、center、right、justify。垂直方向支持 top、middle、bottom 和 baseline（单元格默认）。 |
| `color`、`background`、`background-color` | `#RGB`、`#RRGGBB`、black、white、gray、grey、red、green、blue、yellow、orange。背景可设 none 或 transparent。 |
| `padding`、`padding-{方向}`、`min-height` | CSS 顺序的一至四个长度或单边长度。最小外部高度包含内边距。 |
| `border`、`border-{方向}` | 例如 `1 solid #008877` 或 `none`。线条中心在盒子边缘。 |
| `border-style`、`border-color`、`border-width` | 单值，可指定单边如 `border-left-color`。样式支持 solid、none、hidden。只有颜色不会打开隐藏边框。 |
| `line-gap`, `white-space` | 非负行间距，换行策略为 normal 或 nowrap。 |
| `border-radius`, `min-width`, `max-width` | 圆角半径。宽度上下限适用于块和树节点。 |
| `tree` | `tree-direction`, `tree-align`, `node-align`, `level-align`, `level-gap`, `sibling-gap`, `node-width`, `min-node-height` |
| `connector` | `line-type` (orthogonal, straight, curve, none), `stroke`, `stroke-width`, `stroke-radius`, `stroke-dasharray` (none, `4 3`) |
| `connector` | `arrow-start`, `arrow-end`, `arrow-size`, `arrow-length`, `arrow-width`, `arrow-color`, `arrow-gap` |

枚举值使用小写和连字符，例如 `left-right`、`hollow-triangle`。

方向用 top、right、bottom、left。裸数字默认 pt，支持 pt、px、in、mm、cm 和 pc。1in = 72pt = 96px = 6pc。上表属性通过 PdfStyle.set 设置。

## 字体

```java
pdf.font("Body", Paths.get("Body-Regular.ttf"))
   .font("Body-Bold", Paths.get("Body-Bold.ttf"))
   .font("Han", Paths.get("NotoSansCJK-Regular.ttc"), 2)
   .theme(Theme.theme().element("page", PdfStyle.style().font("Body"))
       .role("han", PdfStyle.style().font("Han")));
pdf.page(Page.auto(520).add(rich().bold("Trend  ").span("月度趋势", "han")));
```

选择有嵌入授权的字体。具体集合的字体顺序需自行核对。TrueType 字体嵌入完整字面，包含 CID 到字形的映射及 Unicode 映射。TTC 按下标提取字体。JDK 能读取的 OpenType CFF 使用带 Unicode 映射的 Type 3 字形轮廓。内置 Helvetica 使用 WinAnsi，不嵌入文件。

用 `-Bold`、`-Oblique`、`-BoldOblique` 后缀注册对应字形，缺少变体时仍用基础字体。缺字直接报错。暂不支持模拟粗体、可变字体坐标或彩色表情。完整嵌入 TrueType 会增加文件大小。

## 图片

| 方法 | 行为 |
| --- | --- |
| `image(Path)`、`image(byte[])`、`image(BufferedImage)` | 通过 ImageIO 解码，或直接使用已有位图。覆盖 PNG、JPEG、BMP 和 GIF 首帧。透明通道使用软蒙版。 |
| `svg(Path)`、`svg(String xml)` | UTF-8 文件或 SVG 源码。默认生成可复用的 PDF 矢量表单。 |
| `svg(Path, double scale)`、`svg(String xml, double scale)` | 显式栅格化，倍率表示一个 SVG 视口单位对应的像素数。 |
| `Picture.rasterize()`、`Picture.rasterize(double scale)` | 将当前 SVG 对象一次性改为位图，默认 2 倍。保留显示尺寸和样式。对位图再次调用会抛出 IllegalStateException。 |
| `Picture.width(w)`、`height(h)` | 指定一个维度，另一个按原比例计算，受可用宽度限制。 |
| `Picture.size(w,h)` | 设置画框，超出可用宽度时画框等比缩小。单独使用保留原先的拉伸行为。 |
| `contain()`、`cover()` | 等比完整显示，可能留白，或等比铺满并裁掉多余部分。 |
| `fitWidth()`、`fitHeight()` | 按宽或高等比缩放，另一方向超出则裁剪，不足则留白。 |
| `scaleDown()`、`fit(Fit.NONE)`、`fit(Fit.FILL)` | 仅缩小以完整显示、原始尺寸、拉伸至画框。 |
| `position(x,y)` | 两个值均在 0 到 1 之间，控制裁剪和留白的位置。默认居中，`(0,0)` 靠左上，`(.5,1)` 靠底居中。 |
| `scale(factor)` | 正数倍率。无画框时等比缩放原始尺寸或指定的单边尺寸，受可用宽度限制。画框内先适配再缩放，超出部分裁剪。 |

普通图片默认等比占满可用宽度。建议用 `.size(240,120).contain()` 完整显示图表，用 `.size(240,120).cover().position(.5,0)` 保留图片顶部。所有模式均可通过 `fit(Fit.…)` 调用，封面也可使用 `Page.cover(picture, Fit.FIT_WIDTH)`。封面使用整张纸作为画框，显式传入的模式优先。只设置 `size` 和 `scale` 时先按 CONTAIN 适配。原始尺寸按位图每像素或 SVG 每视口单位 1 pt 计算。SVG 栅格化倍率只影响采样分辨率。复用图片时保持配置不变，或用 `pdf.picture` 获取独立视图。解码后统一压缩 RGB 数据，JPEG 不保留原始压缩字节。

## SVG

```java
Path file = Paths.get("examples/harbor.svg");
Blocks.Picture vector = svg(file).width(240);
Blocks.Picture bitmap = svg(file).rasterize(3).width(240);
pdf.page(Page.auto(540).margin(20).add(columns(20, vector, bitmap)));
```

默认输出 PDF Form XObject。同一 Picture 可在正文、表格和封面中复用，文档只写入一份矢量资源。单参数工厂不会因为滤镜而自动将整图转为位图。源 SVG 中的 PNG、JPEG 等嵌入图片会保留位图性质。两种模式共用解析、字形、几何和样式实现。

显式调用 `svg(xml, 2)` 与 `svg(xml).rasterize()` 等价。倍率控制源像素密度，`width` 和 `size` 控制 PDF 中的显示尺寸。例如 500 × 200 的 SVG 调用 `rasterize(3).width(240)`，得到 1500 × 600 像素的图片，显示为 240 × 96 点。构建器可变，如需对照请分别创建两个对象。

[两页示例](../examples/output/svg-modes.pdf) 使用 [harbor.svg](../examples/harbor.svg) 和 [badge.svg](../examples/badge.svg)。第一页为矢量，第二页为 1 倍栅格。放大查看虚线、文字和阴影。[示例源码](../src/test/java/io/github/docweavekit/pdf/SvgComparison.java)

| 功能 | 支持范围 |
| --- | --- |
| 视口和几何 | 嵌套 SVG、viewBox、preserveAspectRatio 对齐、meet、slice、none、百分比几何、g、rect、circle、ellipse、line、polygon、polyline 和 path |
| 路径与变换 | 相对和绝对 M L H V C S Q T A Z，包括紧凑圆弧标志。translate、scale、rotate、matrix、skewX、skewY |
| 引用和标记 | defs、symbol、use、href、xlink:href、marker-start/mid/end、auto 和 auto-start-reverse。引用必须指向本文档 ID。 |
| 样式 | SVG 内部 CSS、行内声明、元素、ID、组合类、后代及子选择器、优先级、inherit、currentColor、HEX、RGB(A)、HSL(A)、常用颜色名。与报表 Theme 独立。 |
| 绘制 | 填充与描边、evenodd、端点与连接、虚线及偏移、非缩放描边、组透明度、简单图案平铺 |
| 渐变 | 线性和焦点径向渐变、多色标和色标透明度、渐变引用、gradientTransform、对象边界及用户空间。线性渐变额外支持 repeat 和 reflect。 |
| 合成 | clipPath、亮度或透明度 mask、PDF 透明度组和软蒙版。支持本地 base64 PNG、JPEG、GIF 和 BMP。 |
| 文字 | text、简单 tspan、基线、锚点、粗斜体和字距。使用 JDK 可见的系统字体生成轮廓。SVG 文字不可搜索，需要复制的内容请使用独立的 PDF 文本组件。 |
| 阴影与模糊 | feDropShadow、CSS drop-shadow 和 blur、简化的偏移与模糊组合。矢量模式用透明轮廓逼近柔边，普通模糊按首个绘制颜色近似。栅格模式使用分离高斯卷积，标准差上限 32 输出像素。 |

复杂滤镜图、多色模糊、精确滤镜范围、复杂文本排版和部分 CSS 属性可能与浏览器有差异。栅格化无法补全未实现的 SVG 语法。脚本、动画、外部资源和样式导入不执行。未知属性可能被忽略，未知绘制元素通常报错。使用可信素材，限制输入大小。单张栅格图最多 1,600 万像素，隔离图层按深度限制为 800 万像素，单个图案最多展开 4,096 个单元。矢量视口不受位图像素限制。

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

内存包括当前页指令、测量结果、单个文本块、当前行组、图片缓冲、字体、附件压缩缓冲区、对象偏移、页引用和命名跳转。长表避免连续调用大量 `row`，参考 [LargeTable.java](../src/test/java/io/github/docweavekit/pdf/LargeTable.java)。传统交叉引用偏移最多十位十进制数。

非法尺寸、网格、链接或输入可能抛出 `IllegalArgumentException`。文件操作和关闭可能抛出 `IOException`，流写入可能抛出 `UncheckedIOException`。出错后丢弃不完整输出。推荐用 PdfWeave.write(path, report) 在业务回调失败时自动清理临时文件。关闭后的文档不能复用。

## 组件、取消与发布

已有 Java 页面和表格可以继续使用。将外部报表样式迁入 Java Theme，使用 `role("name")` 或内联 `style(PdfStyle)`。SVG 自身的内部样式保留。

```java
java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
PdfStats result = PdfWeave.write(java.nio.file.Paths.get("status.pdf"), pdf -> {
    pdf.cancellationCheck(() -> {
        if (stop.get()) throw new java.util.concurrent.CancellationException();
    });
    pdf.page(Page.a4().add(
        canvas(36, d -> d.fill(new java.awt.geom.Ellipse2D.Double(0,0,24,24), java.awt.Color.BLUE)),
        list(text("Prepare"), text("Review")).numbered(),
        each(java.util.Arrays.asList("East","West"), name -> text(name))));
});
```

- 在页面顶层用 `fragment`、`when(test, () -> component)`、`each` 逐块渲染。整体排版的容器需要一次容纳全部子组件。每次渲染提供新的数据源。页眉、页脚按实际页执行，用 totalPages() 预留固定位置，在关闭文档时填入总页数。排版回调无法提前获取最终数字。
- 用 `table(columnsOf(fixed(80), enabled ? percent(30) : null, auto()))` 或 `columnsOf(items, item -> ...)` 组合表格列。跳过 null 列，单元格数量也需相应调整。
- `list(...)` 支持嵌套组件、从 1 开始的 `numbered(i -> i + ")")`，以及 `bullet(PdfList.Bullet.STAR)`、TRIANGLE 和 DOT 矢量标记。size 不改变行高，gutter、gap、color、offset 控制预留宽度、间距、颜色和偏移。较宽编号需要预留足够空间。
- `canvas(height, painter)` 提供临时 Drawing。局部左上角为原点，单位为磅。支持 Java2D 形状填充和描边、文字、图片、裁剪和变换。作用域结束后恢复图形状态。绘制回调结束后不可继续使用 Drawing。
- 每个任务独立使用写入器。仅执行用户提供的 Runnable，是否检测中断、抛出什么异常均由调用方决定。`progress` 节流报告页面与收尾进度，关闭后用 `stats()` 查看页数、组件、资源、字节和耗时。`debug(true)` 显示组件名称、内外边界和可用的基线。
- 推荐使用 `PdfWeave.write(path, report)` 覆盖业务回调异常。手动 open 时若业务在写入器之外失败，应先 `abort()` 再关闭。路径输出在同目录暂存，最后检查后优先原子替换，不支持时普通移动。调用方的流不会被关闭，失败后需丢弃残缺内容。阻塞回调与原生解码器无法保证立即停止。停机时先停止接单，通知每个任务，再限时等待。
