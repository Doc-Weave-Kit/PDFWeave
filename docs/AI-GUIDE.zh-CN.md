# PdfWeave AI 开发指南

[中文首页](../README.zh-CN.md) · [English](AI-GUIDE.md) · [API 参考](API.zh-CN.md) · [布局、图片裁剪与表格分页实战](LAYOUT.zh-CN.md)

## 生成报表

1. 导入 `io.github.docweavekit.pdf.*` 和 `import static io.github.docweavekit.pdf.Blocks.*;`。公开类型包括 PdfWeave、Page、PageStyle、PageContext、Component、Table、DataTable、DataColumn、Column、Tree、Connector、Padded 和 Blocks 内的嵌套类型。先核对 [AnnualReport.java](../src/test/java/io/github/docweavekit/pdf/AnnualReport.java) 的实际方法。
2. 用 try-with-resources 管理文档。在使用字体、样式和附件之前完成注册。HTTP 先设置响应头，再把响应流直接交给 PdfWeave。由容器负责关闭响应流。
3. 将重复布局提取为返回 Component 的 Java 函数，使用普通参数传递数据。内容、页面尺寸和条件判断留在 Java，共享外观放进[ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java)。
4. 汇总页用 `Page.auto(width)`。用 `pdf.pageStyle(PageStyle.pageStyle().margin(24).gap(8).header(...).footer(...))` 共享设置。封面用 `Page.a4().fullBleed().cover(image(path), Fit.COVER)`。仅隐藏页眉页脚用 `noHeaderFooter()`。按物理页覆盖用 `onPage`，末页 `lastPage` 只在分节已留空间内替换。图表使用 `.size(w,h).contain()` 保持比例。 [PageControlReport.java](../src/test/java/io/github/docweavekit/pdf/PageControlReport.java)
5. 数据库游标可通过 `Page.a4().add(table(...).rows(cursor, row -> cells(...)))` 消费。调用方管理游标生命周期，不要为统计页数先收集所有数据。stack 和分栏整体排版，flow 可以跨页，跨行组应能放入单页，下一行省略已占列。
6. 目录用稳定的 anchor 和 jump。分页可变时避免硬编码页码。关闭时所有链接都要能解析。内嵌文件用 attachment，网页用 link。
7. 对 WinAnsi 之外的文本注册有嵌入授权的字体，用类名明确选择多语言片段的字体。用真实文本检查缺字。SVG 默认通过 `svg(file)` 或 `svg(xml)` 绘制矢量路径。明确要求位图或滤镜效果需要时才用 `.rasterize(scale)`。重复图标复用同一对象。SVG 文字使用系统字体并转为轮廓。

8. 分叉图用 `tree(node(...))`。按 [LayoutExamples.java](../src/test/java/io/github/docweavekit/pdf/LayoutExamples.java) 区分整树、父节点出线和子节点入线。整棵树需放入一页。等宽时检查每个节点的宽度限制。
9. 先扣除表格左右 padding，再计算百分比列和固定列，最后分配唯一的 `auto()` 列。文字视觉补偿用 `offsetY`，富文本单片段用 `runOffset`。只增大相邻行的距离用 `gap`。

## 维护库

| 范围 | 代码 | 需要保持的行为 |
| --- | --- | --- |
| PDF 对象 | PdfOutput、PdfWeave、Canvas | 每个对象只分配和写入一次，按字节计算偏移。用户文本使用 Unicode 字符串，字典键必须校验。不要回退或关闭传入的流。 |
| 布局 | Blocks、Box、Flow、Page | 测量与绘制使用相同字体和宽度。画布统一转换左上角坐标。分页循环每次都要消费数据、输出已有内容或明确失败。 |
| 树 | Tree、TreeLayout、TreeEdges、Connector | 每个节点组件只构建一次。缩放时同步变换链接热区。用 LayoutChecks 验证方向、基线和换页。 |
| 表格 | Table、DataTable、DataColumn、Column | 检查占位、表头边界、跨行闭合、延迟迭代和本页的实际剩余高度。 |
| 文字 | Fonts、Styles | 字形编号、宽度与 Unicode 映射保持一致。保持主题注册顺序、源码顺序和最终内联边框覆盖逻辑。 |
| SVG | Svg、SvgStyle、SvgPath、SvgLayer、SvgPdf、SvgRaster | 禁止外部 XML 资源，只解析文档内部 ID，限制引用深度和像素总量。 |

生产代码、示例和测试只用 JDK，保持 Java 8 兼容。不增加 PDF、图形、Sass、XML 或测试库。主代码不引入 Servlet API 和样例数据。不要把第三方字体提交进仓库。

## 验证

```sh
mvn clean verify
java -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.LargeTable
```

可在执行 Maven 前设置 `PDFWEAVE_TTF` 指向拉丁文 TrueType 字体，`PDFWEAVE_TTC` 指向支持简体中文的字体集合，`PDFWEAVE_FACE` 指定从 0 开始的字体下标。[Checks.java](../src/test/java/io/github/docweavekit/pdf/Checks.java) 覆盖交叉引用、页面结构、跳转、附件、非法输入、样式、SVG 像素、图片、分页和本机 HTTP 响应。

改动排版后查看首页、末页、跨页处、汇总和部门合计。测试多语言文字复制，逐一比对附件内容。PDF 结构正确和阅读器实际允许打开附件需要分开验证。如有 Poppler，执行 `pdfimages -list target/examples/svg-modes.pdf`，只有第二页应列出位图。高倍率检查两个模式。样例变更时同步更新 `examples/output` 中六个 PDF 和第二页预览。README、API 参考和本指南保持中英文同步。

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

## 共享样式与自绘组件

从 `PdfStyle` 静态导入 `style`，从 `Blocks` 静态导入 `canvas`。把样式常量放在 [ReportTheme.java](../src/test/java/io/github/docweavekit/pdf/ReportTheme.java)，各报表分别创建文档。[CanvasReport.java](../src/test/java/io/github/docweavekit/pdf/CanvasReport.java) 展示了如何绘制矢量柱状图并复用表头。

- 无参 `derive()` 可省略。每次设置都返回独立样式。`derive(other)` 按属性覆盖。支持 `bold()`、`italic()`、`wrap()` 及其布尔重载、`noWrap()`、`left()`、`center()`、`right()`。样式可传给块、`cell("Name").style(HEADER)` 和 `rich().span("Name", BASE)`。
- `BASE.font("Helvetica","Han")` 逐码点选择第一个有字形的字体。每份文档须注册所有非内置别名。逗号分隔别名。都缺字时报错。测宽、自动换行和绘制使用同一选择规则。
- `fontSize(11)` 与 `size(11)` 等价。支持 `fontSize("14px")`、`Page.fixed("210mm","297mm")`、`table(fixed("32mm"),auto()).width("90%")`、图片和树节点宽度。其他磅值参数可用 `points("4mm")`。**迁移提示** 原先按 1pt 解释的 1px 现在是 0.75pt。要保留旧尺寸，把旧值的 px 后缀换成 pt。
- `canvas(height, painter)` 占满可用宽度。`canvas("80mm","30mm", painter)` 固定外宽和内容高度，左右内边距从宽度中扣除。画布作为整体分页，超宽或无法装进单页时报错。默认允许越界，`.clip()` 只保留内容区。
- Drawing 以内容区左上为原点，向右、向下为正，单位为磅。使用 `width`、`height`、`line`、`fillRect`、`strokeRect`、`fillRoundRect`、`fillCircle`、`strokeCircle`、`text`、`image` 及 Java2D Shape。`measureText(text, style)` 计算未换行时最长一行的宽度，不含内边距。`translate`、`scale`、`rotate(角度,x,y,回调)` 和 `clip` 只影响回调内的操作。正角度为顺时针。回调结束后 Drawing 失效。

分页、局部两端对齐、字段列和流式附件参考 [FlowReport.java](../src/test/java/io/github/docweavekit/pdf/FlowReport.java)。使用段落级 `justify()`，用 `keepWithNext()` 将标题和正文放在同一页。多份样式按顺序覆盖同名属性。

## 横向布局与排版诊断

```java
// import static io.github.docweavekit.pdf.Blocks.*;
row(
    text("Regional sales").flex(1),
    text("Q4").width("25%").right()
).gap(10).alignItems(AlignItems.CENTER);
```

标签按文字自然宽度排列时用 `row`，等分或按权重分栏时用 `columns`。两者都支持固定宽度、百分比、弹性分配、对齐与间距。[ReportOptions.java](../src/test/java/io/github/docweavekit/pdf/ReportOptions.java) 生成正式 PDF、带辅助线的调试 PDF 和独立的布局 JSON，并演示数字条件样式、表尾汇总和省略号。

发布前运行[视觉回归](../tools/README.md)。权重分栏用 columns，自然宽度标签和弹性项用 row。不要重复读取游标。摘要用 maxLines，高度溢出默认报错，显式裁剪用 `.overflow(Overflow.CLIP)`。检查空数据下的汇总行。

## 布局验证

用 LayoutGuideReport 检查 Wrap、Grid、弹性约束、图片裁剪和末页行数。用 SymbolReport 检查三套兼容字体，保留 src/main/resources 里的许可与映射。手工运行 javac 时也要把资源复制到类路径。跨页宽度变化时，responsive 工厂必须可重复调用。

## 新组件生成约定

先读[组件约定](COMPONENTS.zh-CN.md)和 [RoadmapChecks](../src/test/java/io/github/docweavekit/pdf/RoadmapChecks.java)。长代码窗口可用 `card(code(source).language(Language.JAVA).lineNumbers()).macos().title("Main.java").radius(10).shadow().allowSplit().repeatHeader()`。共享文字样式用 `PdfStyle.style().underline(u -> u.dotted())`，表格顶部圆角用 `radiusTop(8)`。默认阴影用矢量蒙版，高斯须显式选择。增删行显式标注，每次扫描创建独立 Lexer。重复标题、页脚和测量回调要可重复执行，不可复用同一个游标。前置目录与正文共用 Heading，禁止为目录收集全部数据。关闭文档后再读取字节。执行 Checks 和 tools/check_components.py。
