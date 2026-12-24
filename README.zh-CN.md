# PdfWeave

[English](README.md) · [中文 API](docs/API.zh-CN.md) · [中文 AI 指南](docs/AI-GUIDE.zh-CN.md) · [六页完整报表](examples/output/annual-report.pdf) · [布局、图片裁剪与表格分页实战](docs/LAYOUT.zh-CN.md)

用 Java 组件生成 PDF 1.7。目标版本为 Java 8，生产代码和测试代码都只使用 JDK。所有布局都写在 Java 中，可复用样式由不可变的 Java 主题提供。一个文档里能混用不同宽度的固定页和自适应高度页。

[![报表第二页，双栏汇总与月度趋势](examples/overview.png)](examples/output/annual-report.pdf)

## 流式报表与代码窗口

前置目录传入标题计划，后置的 `toc()` 收集已输出分节中的标题。页码引用和总页数在关闭文档时写入。[组件指南](docs/COMPONENTS.zh-CN.md) 介绍预读范围、圆角裁剪、矢量与高斯阴影、字体装饰线度量。

[面板与阴影](examples/output/panel-comparison.pdf) · [卡片](examples/output/cards.pdf) · [代码](examples/output/code.pdf) · [装饰线](examples/output/decorations.pdf) · [导航](examples/output/navigation.pdf) · [分组报表](examples/output/enterprise.pdf)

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

## 布局和符号速查

[布局、图片裁剪与表格分页实战](docs/LAYOUT.zh-CN.md) 包含 8 个实测代码片段。运行 `mvn test` 后打开 `target/examples/layout-guide.pdf`，逐页查看卡片、图片和表格。右箭头对照见 `target/examples/symbols.pdf`。

```java
pdf.page(Page.a4().add(
    rich().add("Pending  ").wingdings(1, 0xD8).add("  Approved"),
    Wingdings.rightArrow().style(PdfStyle.style().size(22).color("#087775"))
));
```

三套内置兼容字体采用 Noto 字形，按需嵌入。使用自己获授权的原版字体时，在绘制前调用 `pdf.wingdings(directory)`。**迁移注意** 高度超限默认报错，保留旧裁剪行为请加 `.overflow(Overflow.CLIP)`。

## 全局页面设置与图片裁剪

通过 `pdf.pageStyle(...)` 一次设置后续各页的默认值。`Page` 可单独覆盖某一项。`onPage(3, ...)` 匹配文档的第 3 个物理页，自动分页也计入。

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

用 `noHeaderFooter()` 保留页边距并取消页眉页脚及对应间距。`fullBleed()` 还会清空页边距、正文内边距和块间距。图片与封面都可使用 `fitWidth()`、`fitHeight()`、`contain()` 或 `cover()` 等比适配。完整示例见 [PageControlReport.java](src/test/java/io/github/docweavekit/pdf/PageControlReport.java)。

## 横向布局与排版诊断

```java
// import static io.github.docweavekit.pdf.Blocks.*;
row(
    text("Regional sales").flex(1),
    text("Q4").width("25%").right()
).gap(10).alignItems(AlignItems.CENTER);
```

标签按文字自然宽度排列时用 `row`，等分或按权重分栏时用 `columns`。两者都支持固定宽度、百分比、弹性分配、对齐与间距。[ReportOptions.java](src/test/java/io/github/docweavekit/pdf/ReportOptions.java) 生成正式 PDF、带辅助线的调试 PDF 和独立的布局 JSON，并演示数字条件样式、表尾汇总和省略号。

## 共享样式与自绘组件

从 `PdfStyle` 静态导入 `style`，从 `Blocks` 静态导入 `canvas`。把样式常量放在 [ReportTheme.java](src/test/java/io/github/docweavekit/pdf/ReportTheme.java)，各报表分别创建文档。[CanvasReport.java](src/test/java/io/github/docweavekit/pdf/CanvasReport.java) 展示了如何绘制矢量柱状图并复用表头。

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

## 纵向分页与段落对齐

[FlowReport.java](src/test/java/io/github/docweavekit/pdf/FlowReport.java) 可直接运行，生成两页报表，包含字段映射、重复表头和附件。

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

## 安装

在仓库根目录使用完整 JDK 和 Maven 执行 `mvn clean install`。推荐用 JDK 21 和 Maven 3.9 构建，编译目标为 Java 8。运行环境需要桌面和 XML 模块，支持无显示器的服务器。Maven 会下载构建插件。测试会访问本机临时 HTTP 端口，并在 `target/examples` 生成示例。

在同一台机器的其他 Maven 项目中引用本地安装的快照。

```xml
<dependency>
  <groupId>io.github.doc-weave-kit</groupId>
  <artifactId>pdfweave</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## 快速开始

将字体路径和集合下标换成本机可用的中文字体。普通 TTF 文件使用两参数的 `font` 即可。

```java
import io.github.docweavekit.pdf.*;
import static io.github.docweavekit.pdf.Blocks.*;
import java.nio.file.Paths;

public class Review {
    static Component metric(String label, String value) {
        return () -> stack(4, text(label), text(value).role("value")).role("card");
    }

    public static void main(String[] args) throws Exception {
        try (PdfWeave pdf = PdfWeave.open(Paths.get("review.pdf"))) {
            pdf.font("Han", Paths.get("NotoSansCJK-Regular.ttc"), 2)
               .property("Title", "月度报告")
               .theme(Theme.theme()
                   .element("page", PdfStyle.style().font("Han"))
                   .role("card", PdfStyle.style().background("#eaf6f2").set("padding","12"))
                   .role("value", PdfStyle.style().size(22).bold(true)));
            pdf.page(Page.auto(520).anchor("summary").add(
                columns(12, metric("按时完成", "96%"), metric("目标", "95%")),
                rich().jump("查看明细", "detail")));
            pdf.page(Page.a4().anchor("detail")
                .header(n -> rich().jump("返回汇总", "summary"))
                .footer(n -> text("第 " + n + " 页"))
                .add(table(2, 1).header("地区", "请求数")
                    .row("广州", "125").row("上海", "175")));
        }
    }
}
```

直接输出到 HTTP 响应时，先设置响应头，再调用 `PdfWeave.open(response.getOutputStream())`。通过 try-with-resources 关闭文档会补全索引并刷新流，容器仍负责关闭响应流。

## 分叉树和混合列宽

默认居中，节点按内容确定宽度。固定宽度包含内边距。`gap(4)` 只在相邻两行间增加 4 pt。`offsetY(0.5)` 将内容下移半点，保留原基线和行高。

```java
Tree status = tree(node("Findings",
    node("Within SLA").autoWidth().noWrap().padding(6, 12),
    node("Assign a service owner and set a due date")
        .width(120).wrap(true).padding(6, 10).paddingTop(8)))
    .connector(c -> c.orthogonal().radius(8).width(1.5)
        .color("#08786b").arrow(Connector.Arrow.TRIANGLE).arrowSize(9));

Table detail = table(fixed(80), percent(20), auto())
    .widthPercent(90).center().padding(6).cellPadding(5, 8)
    .header("Service", "Open", "Action")
    .row(cell("North"), cell("12").offsetY(0.5),
         cell(text("Check logs\nRetest").gap(4)));
pdf.page(Page.auto(540).add(status, detail));
```

## 示例

| 功能 | 源码 | 生成结果 |
| --- | --- | --- |
| 独立树、六种连线示例、混合列宽、基线和行间距 | [LayoutExamples.java](src/test/java/io/github/docweavekit/pdf/LayoutExamples.java) · [ReportTheme.java](src/test/java/io/github/docweavekit/pdf/ReportTheme.java) | [layout.pdf](examples/output/layout.pdf) |
| 矢量和位图对照、渐变、透明蒙版与复用 | [SvgComparison.java](src/test/java/io/github/docweavekit/pdf/SvgComparison.java) · [harbor.svg](examples/harbor.svg) | [svg-modes.pdf](examples/output/svg-modes.pdf) |
| 全图封面、浮动标题、双栏汇总、12 个月趋势、可点击目录和三个部门的三栏明细 | [AnnualReport.java](src/test/java/io/github/docweavekit/pdf/AnnualReport.java) · [ReportTheme.java](src/test/java/io/github/docweavekit/pdf/ReportTheme.java) | [annual-report.pdf](examples/output/annual-report.pdf) |
| 迭代器读取、跨行跨列表头、自动分页、页码 | [Examples.ledger](src/test/java/io/github/docweavekit/pdf/Examples.java) | [ledger.pdf](examples/output/ledger.pdf) |
| 用单元格边框画树，SVG 渐变、阴影和复用 | [Examples.tree](src/test/java/io/github/docweavekit/pdf/Examples.java) · [SVG](examples/badge.svg) | [branches.pdf](examples/output/branches.pdf) |
| 网页、内嵌 PDF、Excel、ZIP | [Examples.attachments](src/test/java/io/github/docweavekit/pdf/Examples.java) | [attachments.pdf](examples/output/attachments.pdf) |
| HTTP 响应 | [HttpExample.java](src/test/java/io/github/docweavekit/pdf/HttpExample.java) | 启动后访问 [本机示例](http://127.0.0.1:8080/report) |
| 10 万行小堆测试 | [LargeTable.java](src/test/java/io/github/docweavekit/pdf/LargeTable.java) | `target/large.pdf` |

```sh
mvn test
java -cp target/classes:target/test-classes io.github.docweavekit.pdf.LayoutExamples
java -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.LargeTable
java -cp target/classes:target/test-classes io.github.docweavekit.pdf.HttpExample
```

Windows 下把 classpath 分隔符改为分号。HTTP 示例启动后持续运行，手动停止即可。

## 使用边界

- 每个物理页完成后就写出，关闭文档时写入字体、页面树、跳转目标和交叉引用。页引用、对象偏移和字形映射仍会随文档增长。
- 长表用固定页并传入 `Page.add` 或 flow，数据通过 `rows` 延迟读取。并排栏、嵌套表格、单个段落和跨行组都要整体测量。单组过高会抛错。
- SVG 有明确的[支持范围](docs/API.zh-CN.md)。SVG 默认保留矢量，调用 `svg(file).rasterize(2)` 可显式转为位图。中文需要注册相应字体。
- 内嵌 PDF 使用 `GoToE`。Excel 和 ZIP 使用文件附件批注。阅读器可能要求确认、另存或阻止打开。请下载示例后用桌面阅读器测试。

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
