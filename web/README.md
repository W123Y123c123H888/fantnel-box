# 官网（静态站）

浅色/深色双主题，纯 HTML/CSS/JS，无构建步骤、无外部依赖（不加载任何 CDN 字体或脚本）。

```
web/
├─ index.html        简介（hero + 特性 + 架构 + 设计要点 + FAQ）
├─ guide/index.html  文档（安装/使用/构建/原理，左侧目录）
├─ download/index.html  下载（版本卡 + 系统要求 + 校验 + 历史）
├─ releases/index.html  更新记录（时间线）
└─ assets/
   ├─ style.css      浅色默认，[data-theme="dark"] 覆盖变量
   ├─ app.js         主题切换、导航、入场动画、终端打字机、目录高亮
   └─ logo.svg
```

## 本地预览

```bash
node tools/serve.mjs web 4173     # http://127.0.0.1:4173
```

## 部署前要改

`web/assets/app.js` 顶部：

```js
const REPO_URL = "https://github.com/your-name/Fantnel_box";
const RELEASE_URL = REPO_URL + "/releases";
```

## GitHub Pages

仓库已带 `.github/workflows/pages.yml`：Settings → Pages → Source 选 **GitHub Actions**，
push 到 `main` 自动发布 `web/`。

> 版式参考了常见文档站（顶部导航 + 大 logo hero + 三特性 + 侧栏文档），
> 但样式和代码都是本项目自己写的，没有使用任何第三方站点的资源。
