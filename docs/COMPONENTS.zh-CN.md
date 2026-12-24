# 流式组件指南

[English](COMPONENTS.md) · [API](API.zh-CN.md) · [实测数据](PERFORMANCE.md)

[面板与阴影](../examples/output/panel-comparison.pdf) · [卡片](../examples/output/cards.pdf) · [代码](../examples/output/code.pdf) · [装饰线](../examples/output/decorations.pdf) · [导航](../examples/output/navigation.pdf) · [分组报表](../examples/output/enterprise.pdf)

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

示例使用 `import io.github.docweavekit.pdf.*;` 和 `import static io.github.docweavekit.pdf.Blocks.*;`，假设已经打开 PdfWeave。组件在使用前完成配置。不可变的样式、阴影和配色可以复用。

## 尺寸与分页

* 行布局先扣间距，再分配固定、百分比、文字或图片的自然宽度和权重宽度。自然宽度用 `row` 或 `wrap`，按权重分配用 `flex(weight)`，固定槽宽用 `fixedWidth(120)`。网格按等宽轨道布局，跨列宽度包含中间间距。槽宽包含内外边距，必须满足最小和最大宽度。
* `aspectRatio(2)` 指不含外边距的面板宽高比。固定尺寸冲突会报错。固定高度或最大高度会使块整体测量，默认溢出策略是 ERROR，需要显式选择 CLIP 或 SHRINK。`fillRemaining()` 将整体块拉伸到有限剩余高度。自动高度页面不能使用它。大游标不要嵌到整体测量的容器中。
* `keepTogether()` 要求整块放下，新页仍放不下就报错。`avoidBreak()` 让文字或等宽固定布局中已读取的一段流或表格先尝试移到新页，再按需拆分。页面几何变化时流式容器可直接拆分。`keepWithNext()` 保留尾片段，文字遵守孤行寡行限制。显式换页解除保留，连续换页会合并。`ensureSpace(n)` 在固定页面提示提前换页。单行或合并行组过高会失败。没有隐式磁盘暂存。
* `flow(a,b).firstHeader(h).continuationHeader(next).repeatFooter(f)` 在非空片段中给局部页眉页脚留空间。`repeatHeader(h)` 同时设置首页和续页标题。物理页页眉页脚独立生效。CLONE 每页复制装饰。CONTINUOUS 在片段衔接处取消对应的圆角、横向外框和流容器纵向边距，分页判断保守预留下边距。连续表格保留内边距。阴影按片段绘制。
* `responsive(ctx -> ...)` 在测量时生成整体组件。`width()`、`bodyWidth()`、`bodyHeight()`、`availableHeight()`、`fragmentNumber()`、`page()` 表示本次测量的上下文。正文以外 page 可能为空，无界高度用 NaN。回调可能因换页重复执行。响应式工厂和重复页眉页脚必须提供可重建的输入。一次性行源放在正文。`debugLayout(path,10000)` 合计限制页和节点数，超限写入 truncated 标记。错误包含所属流路径和页号。

## 分组、表格样式与小计

```java
pdf.page(Page.a4().add(table(1, 1)
    .layout(TableLayout.GRID).radiusTop(8)
    .cellStyle(c -> c.column == 0 ? PdfStyle.style()
        .border(Side.BOTTOM, .7, "#436380", PdfStyle.BorderStyle.DASHED) : null)
    .header("Team", "Count")
    .row(cell("East"), cell("21").data(21))
    .row(cell("West"), cell("30").data(30))
    .pageFooter(18, rows -> text("Subtotal " + rows.stream()
        .mapToInt(r -> r[1].dataAs(Integer.class)).sum()))
    .footer("Grand total", "51")));
```


布局预设有 GRID、HORIZONTAL、HEADER_ONLY、BOOKTABS。回调上下文包含区域、从 1 开始的行号、从 0 开始的列号和合并范围。覆盖顺序是主题、预设、回调、分区、条纹、列、统一内边距、显式单元格。共享边取最宽可见线，等宽时优先采用扫描中靠后的候选。外框和网格重合时以外框为准。未启用策略的表格跳过共边收集。

已分组数据用 `each(groups, g -> table(...).header(...).rows(...))`，每张表代表一个逻辑组，按需设置严格或柔性分页。`breakBefore(4)` 在正文第 4 行前换页，不能切开合并行组。`continuation(text("Continued"))` 插在续页表头之前。分页小计只接收本片段已经排定的正文单元格，回调需要无副作用。空表占位不生成小计，只有总计的续页收到空列表。预留高度包含内边距，超出会报错。普通 footer 在末尾只出现一次。用 `keepFooterWithRows` 尽量保留尾行。强制行分页和续页标签只在流式分页时生效。

## 绘制与文字

先继承文字属性，再按顺序应用当前主题、角色和显式样式。内联 padding 和局部富文本属性优先。尺寸、边框、填充和内边距不继承。Code 在显式样式之前应用独立字体和配色。渐变之后设置纯色背景可以取消渐变。

* `radius(10)`、`radius(12,6,0,3)`、`radiusTop`、`radiusBottom` 和单角方法接受 pt 数字或 "3mm" 等长度。按左上角顺时针排列，后写值覆盖对应角，超出尺寸时等比缩小。圆角面板默认裁剪内容，`clip(false)` 可关闭。CanvasBlock.clip 控制画布自身的矩形裁剪。表格外框独立于单元格。链接热区取可见交集的外接矩形。
* `gradient("#ffffff","#eff5fa")` 生成纵向渐变。局部 overlay 的负 zIndex 在底图之前，非负值在之后，相同值保持声明顺序。支持 offset、围绕中心顺时针旋转的 `rotate(12)` 和 `opacity(.6)`。旋转可能超出测量范围，透明度作用于绘制操作。页面浮层仍使用声明顺序。
* `shadow()` 使用 MEDIUM、VECTOR、黑色、透明度 .16、偏移 (3,4)、模糊 8、扩展 0 pt。另有 Shadow.SMALL、LARGE。可用 `shadow(s -> s.mode(ShadowMode.GAUSSIAN).dpi(216).offsetX(-3).offsetY(2).blur(8).spread(1).color("#162438").opacity(.2))` 自定义或 `noShadow()` 关闭。一次覆盖整套阴影。HARD 或零模糊只绘制轮廓。VECTOR 采用轴向和径向灰度渐变。GAUSSIAN 的标准差为模糊值的一半，边缘预留约三倍标准差。默认 144 dpi，允许 36–600 dpi，最多 400 万像素及 2.4 亿次采样，超限报错。模糊范围 0–512 pt，偏移与扩展绝对值不超过 14,400 pt。即使面板透明，阴影也只显示在外部。祖先裁剪和页面边界仍然有效，间距需要显式预留。
* 下划线和删除线分别配置，例如 `underline(u -> u.doubleLine().doubleGap(1))` 和 `strikeThrough(s -> s.dashed().dashLength(3).gap(2))`。还支持 solid、dotted、wavy、dashDot。长度以 pt 为单位。优先使用当前字体按字号缩放的度量，取代原来固定的 1.5 pt 偏移与 .55 pt 线宽。回退值依次为 +.12em、-.30em、.05em。offset 为正向下，波长是一整周期，振幅从中心到波峰。相容的连续文字共享图案相位，字号、度量、样式变化或换行时重启。装饰线不占布局空间，可能与文字重叠。`underline(false)` 重置下划线并关闭链接默认线。富文本片段使用同一套 PdfStyle。U+200B 表示不可见的可选断行点。非 WinAnsi 文字显式注册有嵌入许可的字体。没有完整的复杂文字塑形、双向排版或词典断字。

## 卡片、代码与导航

普通 `card(...)` 默认整体排版。长表格或代码使用 `allowSplit()`，默认 CONTINUOUS。`repeatHeader()` 重复标题，`footer(component)` 在每个非空片段重复。自定义 `header(component)` 优先于窗口预设。可选 NONE、MACOS_LIGHT、MACOS_DARK、WINDOWS、BROWSER、TERMINAL。用 titleHeight、titleBackground、titleFont、titleAlign、controls 调整标题。控件无法放下会报错。无边距截图窗口用 `card(image(path).fitWidth()).macos().title("Dashboard").padding(0).radius(8)`。窗口按钮没有交互行为。

Code 保留输入 String、当前源代码行的词法结果和当前页的视觉行。制表符前进到下一个制表位，默认四列。CRLF 与 CR 各算一次换行，末尾换行保留一个空行。折行仅首行有行号。`wrap(false)` 超宽报错。自动行号栏按源字符串长度保守预估位数。可设置 `gutter(pt)`、`tabWidth(n)`、`lineHeight(倍数)`、`highlight(行号,颜色)`、`added(行号)`、`deleted(行号)`。选中行号使用显示编号。默认 Courier 采用 WinAnsi。中文可用 `style(PdfStyle.style().font("Courier","Han"))` 设置已注册的备用字体。短代码使用 `rich().inlineCode("count")`。

GITHUB_LIGHT、GITHUB_DARK、DRACULA 支持不可变的 colors 和 token 覆盖，例如 `code("ledger 123").lexer(() -> Lexer.of(Language.PLAIN,"ledger")).theme(CodeTheme.GITHUB_LIGHT.token(Lexer.Kind.KEYWORD,PdfStyle.style().color("red")))`。自定义 Lexer 每行返回按序、不重叠、左闭右开的 UTF-16 下标区间，空缺按普通文字处理。每次完整扫描创建一个独立实例。14 种 Language 模式只提供词法着色，嵌套模板、混合语言、复杂 SQL 方言和残缺代码的颜色可能不精确。

`heading(level,id,title)` 与无可见正文的 `bookmark(level,id,title)` 接受 1–32 级。单个标题可用 `bookmark(false)` 关闭书签。需要和后文一起放置时显式调用 `keepWithNext()`。ID 唯一，不能以 @ 开头。`toc().depth(2)` 放在新分节中，收集已绘制标题。前置目录需要显式传入标题计划。`pageRef(id)` 和 `totalPages()` 默认预留六位 Courier 数字，`digits(n)` 支持 1–10 位。引用丢失或位数不足会在关闭时失败。不会回卷输出流或隐式二次遍历。正文排版期间不能查询最终总页数。成功关闭后再发布文件。
