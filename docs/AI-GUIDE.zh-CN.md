# PdfWeave AI 开发指南

[中文首页](../README.zh-CN.md) · [English](AI-GUIDE.md) · [API 参考](API.zh-CN.md)

## 生成报表

1. 导入 `io.github.docweavekit.pdf.*` 和 `import static io.github.docweavekit.pdf.Blocks.*;`。公开类型包括 PdfWeave、Page、Component、Table、Column、Tree、Connector、Padded 和 Blocks 内的嵌套类型。先核对 [AnnualReport.java](../src/test/java/io/github/docweavekit/pdf/AnnualReport.java) 的实际方法。
2. 用 try-with-resources 管理文档。在使用字体、样式和附件之前完成注册。HTTP 先设置响应头，再把响应流直接交给 PdfWeave。由容器负责关闭响应流。
3. 将重复布局提取为返回 Component 的 Java 函数，使用普通参数传递数据。内容、页面尺寸和条件判断留在 Java，共享外观放进[样式表](../examples/report.scss)。
4. 汇总页使用 `Page.auto(width)`，并排栏、图表、通栏表格作为同级块依次添加。封面独立使用固定页、cover 和 at。重复页眉页脚使用 header 和 footer 回调。
5. 数据库游标可通过 `Page.a4().add(table(...).rows(cursor, row -> cells(...)))` 消费。调用方管理游标生命周期，不要为统计页数先收集所有数据。嵌套组件整体排版，跨行组应能放入单页，下一行省略已占列。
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
| 表格 | Table、Column | 检查占位、表头边界、跨行闭合、延迟迭代和本页的实际剩余高度。 |
| 文字 | Fonts、Styles | 字形编号、宽度与 Unicode 映射保持一致。保持选择器优先级、源码顺序和最终内联边框覆盖逻辑。 |
| SVG | Svg、SvgStyle、SvgPath、SvgLayer、SvgPdf、SvgRaster | 禁止外部 XML 资源，只解析文档内部 ID，限制引用深度和像素总量。 |

生产代码、示例和测试只用 JDK，保持 Java 8 兼容。不增加 PDF、图形、Sass、XML 或测试库。主代码不引入 Servlet API 和样例数据。不要把第三方字体提交进仓库。

## 验证

```sh
mvn clean verify
java -Xmx64m -cp target/classes:target/test-classes io.github.docweavekit.pdf.LargeTable
```

可在执行 Maven 前设置 `PDFWEAVE_TTF` 指向拉丁文 TrueType 字体，`PDFWEAVE_TTC` 指向支持简体中文的字体集合，`PDFWEAVE_FACE` 指定从 0 开始的字体下标。[Checks.java](../src/test/java/io/github/docweavekit/pdf/Checks.java) 覆盖交叉引用、页面结构、跳转、附件、非法输入、样式、SVG 像素、图片、分页和本机 HTTP 响应。

改动排版后查看首页、末页、跨页处、汇总和部门合计。测试多语言文字复制，逐一比对附件内容。PDF 结构正确和阅读器实际允许打开附件需要分开验证。如有 Poppler，执行 `pdfimages -list target/examples/svg-modes.pdf`，只有第二页应列出位图。高倍率检查两个模式。样例变更时同步更新 `examples/output` 中六个 PDF 和第二页预览。README、API 参考和本指南保持中英文同步。
