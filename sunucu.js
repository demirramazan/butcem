// Bütçem web sürümünü yerel olarak açar ve TCMB döviz kurlarını tarayıcıya aktarır.
// Kullanım:  node sunucu.js        ->  http://localhost:8080
// (Tarayıcılar TCMB'ye doğrudan bağlanamaz; bu sunucu /tcmb.xml adresinden TCMB'nin günlük kurlarını iletir.
//  Sunucu olmadan da çalışır, o zaman döviz için Truncgil Finans kullanılır.)
const http = require('http'), https = require('https'), fs = require('fs'), path = require('path');
const root = path.join(__dirname, 'www');
const port = +process.argv[2] || 8080;
const types = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8', '.svg': 'image/svg+xml', '.json': 'application/json' };

http.createServer((req, res) => {
  let p = decodeURIComponent(req.url.split('?')[0]);
  if (p === '/tcmb.xml') {
    https.get('https://www.tcmb.gov.tr/kurlar/today.xml', up => {
      res.writeHead(up.statusCode || 502, { 'Content-Type': 'application/xml; charset=utf-8', 'Cache-Control': 'no-store' });
      up.pipe(res);
    }).on('error', () => { res.writeHead(502); res.end(); });
    return;
  }
  if (p.endsWith('/')) p += 'index.html';
  const f = path.join(root, p);
  if (!f.startsWith(root)) { res.writeHead(403); return res.end(); }
  fs.readFile(f, (e, d) => {
    if (e) { res.writeHead(404); return res.end('404'); }
    res.writeHead(200, { 'Content-Type': types[path.extname(f)] || 'application/octet-stream', 'Cache-Control': 'no-store' });
    res.end(d);
  });
}).listen(port, () => console.log(`Bütçem açık: http://localhost:${port}`));
