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
