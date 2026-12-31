// Finn World Mission's: eenvoudige service worker zodat het spel als app te installeren is
const C='finnworld-v15.33';
self.addEventListener('install',e=>{self.skipWaiting();e.waitUntil(caches.open(C).then(c=>c.addAll(['./','./index.html','./icon-192.png','./icon-512.png','./icon-maskable-512.png','./apple-touch-icon.png','./manifest.webmanifest']).catch(()=>{})));});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==C).map(k=>caches.delete(k)))).then(()=>self.clients.claim()));});
self.addEventListener('fetch',e=>{if(e.request.method!=='GET'||/(googleapis\.com|firebasedatabase\.app)$/.test(new URL(e.request.url).hostname))return;/* koppelen gaat altijd rechtstreeks */
  /* modellen met een versienummer erachter (?v15.xx) veranderen nooit: die komen meteen uit het geheugen van de telefoon */
  if(/\?v[\d.]+$/.test(e.request.url)&&!e.request.headers.has('range')){e.respondWith(caches.match(e.request).then(m=>m||fetch(e.request).then(r=>{if(r.status===200){const cp=r.clone();caches.open(C).then(c=>c.put(e.request,cp));}return r;})));return;}
  e.respondWith(fetch(e.request).then(r=>{if(r.status===200&&!e.request.headers.has('range')&&!/\.mp3$/.test(new URL(e.request.url).pathname)&&new URL(e.request.url).origin===location.origin){const cp=r.clone();caches.open(C).then(c=>c.put(e.request,cp));}return r;}).catch(()=>caches.match(e.request).then(m=>m||caches.match('./index.html'))));});
