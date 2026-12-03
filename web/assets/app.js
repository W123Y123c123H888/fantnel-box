/* ===========================================================
   Fantnel Box — 官网脚本（无依赖）
   部署前把 REPO_URL 改成你的仓库地址即可
   =========================================================== */

const REPO_URL = "https://github.com/W123Y123c123H888/fantnel-box";
const RELEASE_URL = REPO_URL + "/releases";

// ---------- 外链 ----------
document.querySelectorAll(".repo-link").forEach((a) => (a.href = REPO_URL));
document.querySelectorAll(".repo-release").forEach((a) => (a.href = RELEASE_URL));

// ---------- 导航滚动 / 汉堡菜单 ----------
const nav = document.getElementById("nav");
const burger = document.getElementById("burger");

const onScroll = () => nav.classList.toggle("scrolled", window.scrollY > 8);
onScroll();
window.addEventListener("scroll", onScroll, { passive: true });

burger?.addEventListener("click", () => nav.classList.toggle("open"));
nav.querySelectorAll(".links a").forEach((a) =>
  a.addEventListener("click", () => nav.classList.remove("open"))
);

// ---------- 入场动画 ----------
const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
const items = document.querySelectorAll(".reveal");

if (reduce || !("IntersectionObserver" in window)) {
  items.forEach((el) => el.classList.add("in"));
} else {
  const io = new IntersectionObserver(
    (entries) => {
      entries.forEach((e) => {
        if (e.isIntersecting) {
          e.target.classList.add("in");
          io.unobserve(e.target);
        }
      });
    },
    { rootMargin: "0px 0px -8% 0px", threshold: 0.12 }
  );
  items.forEach((el) => io.observe(el));
}

// ---------- 终端打字机 ----------
const termCode = document.getElementById("term-code");
const caret = document.getElementById("caret");

const SCRIPT = [
  { c: "p", t: "$ uname -sr" },
  { c: "dim", t: "Linux 6.1.138-android14-aarch64" },
  { c: "p", t: "$ proot -0 -r rootfs -b /dev -b /proc -b /sys /bin/bash" },
  { c: "", t: "root@fantnel:/# cd /root && bash ./fantnel.sh" },
  { c: "c", t: "[20:14:02] ----- Fantnel -----" },
  { c: "ok", t: "[20:14:03] 应用启动成功！" },
  { c: "ok", t: "[20:14:03]   http://127.0.0.1:13521" },
  { c: "warn", t: "[app] 端口 13521 已开放，控制台可用" },
];

function renderStatic() {
  termCode.innerHTML = SCRIPT.map(
    (l) => `<span class="${l.c}">${escapeHtml(l.t)}</span>`
  ).join("\n");
}

function escapeHtml(s) {
  return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

async function typeAll() {
  termCode.innerHTML = "";
  for (const line of SCRIPT) {
    const span = document.createElement("span");
    span.className = line.c;
    termCode.appendChild(span);
    for (const ch of line.t) {
      span.textContent += ch;
      await sleep(11);
    }
    termCode.appendChild(document.createTextNode("\n"));
    await sleep(260);
  }
  caret.style.opacity = "";
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

if (termCode) {
  if (reduce) {
    renderStatic();
  } else {
    // 进入视口后再开始，避免用户还没看到就播完了
    const start = () => typeAll();
    if ("IntersectionObserver" in window) {
      const tio = new IntersectionObserver(
        (es) => {
          if (es.some((e) => e.isIntersecting)) {
            tio.disconnect();
            start();
          }
        },
        { threshold: 0.35 }
      );
      tio.observe(termCode);
    } else {
      start();
    }
  }
}

// ---------- 代码 Tab ----------
document.querySelectorAll(".tabbar").forEach((bar) => {
  bar.addEventListener("click", (ev) => {
    const btn = ev.target.closest(".tab");
    if (!btn) return;
    const tabs = bar.closest(".tabs");
    tabs.querySelectorAll(".tab").forEach((t) => t.classList.toggle("active", t === btn));
    tabs.querySelectorAll(".pane").forEach((p) =>
      p.classList.toggle("active", p.dataset.pane === btn.dataset.tab)
    );
  });
});

// ---------- 文档页目录高亮 ----------
const toc = document.getElementById("toc");
if (toc) {
  const links = [...toc.querySelectorAll('a[href^="#"]')];
  const byId = new Map(links.map((a) => [a.getAttribute("href").slice(1), a]));
  const secs = [...document.querySelectorAll(".prose h2[id]")];
  const spy = () => {
    let cur = secs[0];
    for (const s of secs) {
      if (s.getBoundingClientRect().top < 140) cur = s;
    }
    links.forEach((a) => a.classList.remove("active"));
    const a = cur && byId.get(cur.id);
    if (a) a.classList.add("active");
  };
  if (secs.length) {
    document.addEventListener("scroll", spy, { passive: true });
    spy();
  }
}

// ---------- 深浅色切换 ----------
(() => {
  const root = document.documentElement;
  const btn = document.getElementById("theme-toggle");
  const stored = (() => { try { return localStorage.getItem("fn-theme"); } catch (e) { return null; } })();
  if (stored === "dark" || stored === "light") root.dataset.theme = stored;
  else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
    root.dataset.theme = "dark";
  }
  btn?.addEventListener("click", () => {
    const next = root.dataset.theme === "dark" ? "light" : "dark";
    root.dataset.theme = next;
    try { localStorage.setItem("fn-theme", next); } catch (e) {}
  });
})();
