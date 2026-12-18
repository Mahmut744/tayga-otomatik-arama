// Tayga Panel - Otomatik Arama DEMO sunucusu
// Ek paket gerektirmez: sadece Node.js ile calisir.  Baslatmak icin:  node server.js
const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');

const PORT = process.env.PORT || 3000;
const VERI_DOSYASI = path.join(__dirname, 'veri.json');
const PUBLIC = path.join(__dirname, 'public');

// ---------- Veri ----------
let veri = {
  kullanicilar: ['Ahmet', 'Ayşe', 'Mehmet'],
  firmalar: [
    { id: 1, ad: 'Örnek Lojistik A.Ş.', telefon: '+902120000001' },
    { id: 2, ad: 'Deneme Gıda Ltd.', telefon: '+902160000002' },
    { id: 3, ad: 'Test Yazılım', telefon: '+903120000003' },
  ],
  aramalar: [],
  sonId: 3,
};
try { veri = { ...veri, ...JSON.parse(fs.readFileSync(VERI_DOSYASI, 'utf8')) }; } catch (_) {}
const kaydet = () => fs.writeFile(VERI_DOSYASI, JSON.stringify(veri, null, 2), () => {});

// ---------- Canli baglantilar (Server-Sent Events) ----------
// cihazlar: kullanici -> Set(res)   (telefonlar buraya baglanir)
const cihazlar = new Map();
// paneller: Set(res)               (panel ekranlari canli guncelleme icin)
const paneller = new Set();

function sseBaslat(res) {
  res.writeHead(200, {
    'Content-Type': 'text/event-stream; charset=utf-8',
    'Cache-Control': 'no-cache',
    Connection: 'keep-alive',
    'Access-Control-Allow-Origin': '*',
  });
  res.write('retry: 2000\n\n');
}
function sseGonder(res, olay, data) {
  res.write(`event: ${olay}\ndata: ${JSON.stringify(data)}\n\n`);
}
function cihazDurumu() {
  const d = {};
  for (const k of veri.kullanicilar) {
    const set = cihazlar.get(k);
    d[k] = set ? [...set].map((r) => r.cihazTipi) : [];
  }
  return d;
}
function panellereYayinla() {
  const paket = { aramalar: veri.aramalar.slice(-50).reverse(), cihazlar: cihazDurumu() };
  for (const p of paneller) sseGonder(p, 'guncelle', paket);
}
// Ara baglantilari canli tutmak icin 20 sn'de bir bos satir
setInterval(() => {
  for (const set of cihazlar.values()) for (const r of set) r.write(': ping\n\n');
  for (const p of paneller) p.write(': ping\n\n');
}, 20000);

// ---------- Yardimcilar ----------
function telefonAdresi() {
  const ag = Object.values(os.networkInterfaces()).flat().find((i) => i && i.family === 'IPv4' && !i.internal && !i.address.startsWith('169.254.'));
  return `http://${ag ? ag.address : 'localhost'}:${PORT}/telefon`;
}
function json(res, kod, data) {
  res.writeHead(kod, { 'Content-Type': 'application/json; charset=utf-8', 'Access-Control-Allow-Origin': '*' });
  res.end(JSON.stringify(data));
}
function govdeOku(req) {
  return new Promise((ok) => {
    let b = '';
    req.on('data', (c) => (b += c));
    req.on('end', () => { try { ok(JSON.parse(b || '{}')); } catch (_) { ok({}); } });
  });
}
function dosyaGonder(res, dosya, tip) {
  fs.readFile(path.join(PUBLIC, dosya), (err, icerik) => {
    if (err) { res.writeHead(404); return res.end('Yok'); }
    res.writeHead(200, { 'Content-Type': tip });
    res.end(icerik);
  });
}

// ---------- Sunucu ----------
const sunucu = http.createServer(async (req, res) => {
  const url = new URL(req.url, 'http://x');
  const p = url.pathname;

  if (req.method === 'OPTIONS') {
    res.writeHead(204, { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Headers': 'Content-Type', 'Access-Control-Allow-Methods': 'GET,POST' });
    return res.end();
  }

  // Sayfalar
  if (p === '/' || p === '/panel') return dosyaGonder(res, 'panel.html', 'text/html; charset=utf-8');
  if (p === '/telefon') return dosyaGonder(res, 'telefon.html', 'text/html; charset=utf-8');

  // Panel verileri
  if (p === '/api/durum' && req.method === 'GET') {
    return json(res, 200, { telefonAdresi: telefonAdresi(), kullanicilar: veri.kullanicilar, firmalar: veri.firmalar, aramalar: veri.aramalar.slice(-50).reverse(), cihazlar: cihazDurumu() });
  }

  if (p === '/api/firmalar' && req.method === 'POST') {
    const { ad, telefon } = await govdeOku(req);
    if (!ad || !telefon) return json(res, 400, { hata: 'Ad ve telefon gerekli' });
    const firma = { id: ++veri.sonId, ad: String(ad).trim(), telefon: String(telefon).replace(/[^\d+]/g, '') };
    veri.firmalar.push(firma); kaydet();
    return json(res, 200, firma);
  }

  // PANEL: "Ara" butonu buraya istek atar
  if (p === '/api/ara' && req.method === 'POST') {
    const { kullanici, firmaId, mod } = await govdeOku(req);
    const firma = veri.firmalar.find((f) => f.id === Number(firmaId));
    if (!firma) return json(res, 404, { hata: 'Firma bulunamadı' });
    // Bilgisayardan (Windows Telefon Baglantisi) arama: sadece kaydet, aramayi tarayici baslatir
    if (mod === 'pc') {
      const arama = { id: Date.now(), kullanici: 'Bu bilgisayar', firmaId: firma.id, firma: firma.ad, numara: firma.telefon,
        durum: 'bilgisayardan', sureSn: null, zaman: new Date().toISOString() };
      veri.aramalar.push(arama); kaydet(); panellereYayinla();
      console.log(`    PC'den aranıyor: ${firma.ad} ${firma.telefon}`);
      return json(res, 200, arama);
    }
    const hedefler = cihazlar.get(kullanici);
    if (!hedefler || hedefler.size === 0) {
      return json(res, 409, { hata: `${kullanici} adına bağlı telefon yok. Telefonda uygulamayı açıp "${kullanici}" ile bağlanın.` });
    }
    const arama = {
      id: Date.now(), kullanici, firmaId: firma.id, firma: firma.ad, numara: firma.telefon,
      durum: 'gönderildi', sureSn: null, zaman: new Date().toISOString(),
    };
    veri.aramalar.push(arama); kaydet();
    for (const r of hedefler) sseGonder(r, 'ara', { id: arama.id, numara: arama.numara, firma: arama.firma });
    panellereYayinla();
    return json(res, 200, arama);
  }

  // TELEFON: canli dinleme baglantisi
  if (p === '/api/dinle' && req.method === 'GET') {
    const kullanici = url.searchParams.get('kullanici');
    if (!veri.kullanicilar.includes(kullanici)) return json(res, 404, { hata: 'Kullanıcı yok' });
    sseBaslat(res);
    const ua = req.headers['user-agent'] || '';
    const telefonMu = /Android|iPhone|iPad/i.test(ua);
    res.cihazTipi = (url.searchParams.get('cihaz') || 'web') + (telefonMu ? '' : ' (BİLGİSAYAR!)');
    if (!cihazlar.has(kullanici)) cihazlar.set(kullanici, new Set());
    cihazlar.get(kullanici).add(res);
    sseGonder(res, 'bagli', { kullanici });
    console.log(`[+] ${kullanici} telefonu bağlandı (${res.cihazTipi}) ip=${req.socket.remoteAddress}`);
    panellereYayinla();
    req.on('close', () => {
      cihazlar.get(kullanici)?.delete(res);
      console.log(`[-] ${kullanici} telefonu ayrıldı (${res.cihazTipi})`);
      panellereYayinla();
    });
    return;
  }

  // TELEFON: arama durumu bildirimi (aranıyor / görüşüldü / cevapsız ...)
  if (p === '/api/sonuc' && req.method === 'POST') {
    const { aramaId, durum, sureSn } = await govdeOku(req);
    const a = veri.aramalar.find((x) => x.id === Number(aramaId));
    if (!a) return json(res, 404, { hata: 'Arama yok' });
    if (durum) a.durum = durum;
    if (sureSn != null) a.sureSn = Number(sureSn);
    kaydet(); panellereYayinla();
    console.log(`    arama ${a.id} -> ${a.durum}${a.sureSn != null ? ' (' + a.sureSn + ' sn)' : ''}`);
    return json(res, 200, a);
  }

  // PANEL: canli guncelleme baglantisi
  if (p === '/api/olaylar' && req.method === 'GET') {
    sseBaslat(res);
    paneller.add(res);
    sseGonder(res, 'guncelle', { aramalar: veri.aramalar.slice(-50).reverse(), cihazlar: cihazDurumu() });
    req.on('close', () => paneller.delete(res));
    return;
  }

  res.writeHead(404); res.end('Bulunamadı');
});

sunucu.listen(PORT, '0.0.0.0', () => {
  const ipler = Object.values(os.networkInterfaces()).flat()
    .filter((i) => i && i.family === 'IPv4' && !i.internal).map((i) => i.address);
  console.log('\n=== Tayga Panel Otomatik Arama DEMO ===');
  console.log(`Panel (bu bilgisayar) : http://localhost:${PORT}`);
  for (const ip of ipler) {
    console.log(`Panel (ağdan)         : http://${ip}:${PORT}`);
    console.log(`Telefon sayfası       : http://${ip}:${PORT}/telefon`);
    console.log(`Android uyg. adresi   : http://${ip}:${PORT}`);
  }
  console.log('\nKapatmak için Ctrl+C\n');
});
