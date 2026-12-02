# 官网（静态站）

纯 HTML/CSS/JS，无构建步骤、无外部依赖（不加载任何 CDN 字体或脚本），
直接丢到 GitHub Pages / 任意静态托管即可。

```
web/
├─ index.html
├─ assets/
│  ├─ style.css
│  ├─ app.js        打字机、Tab、入场动画、外链配置
│  └─ logo.svg
└─ README.md
```

## 本地预览

```bash
node tools/serve.mjs web 4173
# 打开 http://127.0.0.1:4173
```

或者用任意静态服务器：`python3 -m http.server -d web 4173`。

## 部署前要改的地方

`web/assets/app.js` 顶部两行：

```js
const REPO_URL = "https://github.com/your-name/Fantnel_box";
const RELEASE_URL = REPO_URL + "/releases";
```

页面上所有「源码 / 从 Releases 下载」按钮都指向这两个常量。

## GitHub Pages

仓库已带 `.github/workflows/pages.yml`：

1. GitHub → Settings → Pages → Source 选 **GitHub Actions**
2. push 到 `main` 后自动部署 `web/` 目录
