// The picture shown when a link to the site or to a plan is shared: the home page's map and headline.
//   node web/pages/og.js        (needs Playwright; writes web/site/img/og.jpg)
const { chromium } = require("playwright"), http = require("http"), fs = require("fs"), path = require("path");
const SITE = path.join(__dirname, "../site"), TYPES = { ".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".svg": "image/svg+xml", ".woff2": "font/woff2" };
(async () => {
  const server = http.createServer((q, r) => { const f = path.join(SITE, q.url === "/" ? "index.html" : q.url.split("?")[0]); fs.readFile(f, (e, b) => { r.writeHead(e ? 404 : 200, { "Content-Type": TYPES[path.extname(f)] || "application/octet-stream" }); r.end(b); }); }).listen(0);
  const browser = await chromium.launch(), page = await browser.newPage({ viewport: { width: 1200, height: 630 } });
  await page.goto(`http://localhost:${server.address().port}/`);
  await page.addStyleTag({ content: ".bar nav, .bar .btn, .go, .finder { display: none !important } .wrap { width: calc(100% - 112px) } .credit { font-size: 15px } .city { min-height: 630px; height: 630px } .city h1 { font-size: 92px; max-width: 640px } .city .lede { font-size: 27px; max-width: 520px } .brand { font-size: 38px } .brand img { width: 54px; height: 38px } .map text { font-size: 16px }" });
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(SITE, "img/og.jpg"), type: "jpeg", quality: 88 });
  await browser.close(); server.close();
})();
