# PdfWeave

[English](README.md) · [中文 API](docs/API.zh-CN.md) · [中文 AI 指南](docs/AI-GUIDE.zh-CN.md) · [六页完整报表](examples/output/annual-report.pdf)

用 Java 组件生成 PDF 1.7。目标版本为 Java 8，生产代码和测试代码都只使用 JDK。所有布局都写在 Java 中，样式可以从外部 SCSS 文件加载。一个文档里能混用不同宽度的固定页和自适应高度页。

[![报表第二页，双栏汇总与月度趋势](examples/overview.png)](examples/output/annual-report.pdf)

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
        return () -> stack(4, text(label), text(value).css("value")).css("card");
    }

    public static void main(String[] args) throws Exception {
        try (PdfWeave pdf = PdfWeave.open(Paths.get("review.pdf"))) {
            pdf.font("Han", Paths.get("NotoSansCJK-Regular.ttc"), 2)
               .property("Title", "月度报告")
               .scss("page { font-family: Han; } .card { padding: 12; "
                   + "background: #eaf6f2; .value { font-size: 22; } }");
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
| 独立树、六种连线示例、混合列宽、基线和行间距 | [LayoutExamples.java](src/test/java/io/github/docweavekit/pdf/LayoutExamples.java) · [layout.scss](examples/layout.scss) | [layout.pdf](examples/output/layout.pdf) |
| 矢量和位图对照、渐变、透明蒙版与复用 | [SvgComparison.java](src/test/java/io/github/docweavekit/pdf/SvgComparison.java) · [harbor.svg](examples/harbor.svg) | [svg-modes.pdf](examples/output/svg-modes.pdf) |
| 全图封面、浮动标题、双栏汇总、12 个月趋势、可点击目录和三个部门的三栏明细 | [AnnualReport.java](src/test/java/io/github/docweavekit/pdf/AnnualReport.java) · [外部样式](examples/report.scss) | [annual-report.pdf](examples/output/annual-report.pdf) |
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
- 长表用固定页并直接传入 `Page.add`，数据通过 `rows` 延迟读取。并排栏、嵌套表格、单个段落和跨行组都要整体测量。单组过高会抛错。
- SCSS 和 SVG 都有明确的[支持范围](docs/API.zh-CN.md)。SVG 默认保留矢量，调用 `svg(file).rasterize(2)` 可显式转为位图。中文需要注册相应字体。
- 内嵌 PDF 使用 `GoToE`。Excel 和 ZIP 使用文件附件批注。阅读器可能要求确认、另存或阻止打开。请下载示例后用桌面阅读器测试。
