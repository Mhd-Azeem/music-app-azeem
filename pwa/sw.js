const CACHE='azmusic-pwa-v15';
const REQUIRED_SHELL=['./','./index.html','./styles.css','./app.js','./manifest.webmanifest'];
const OPTIONAL_SHELL=['./icons/azmusic-waveform-v6.svg','./icons/azmusic-waveform-192-v6.png','./icons/azmusic-waveform-512-v6.png'];

self.addEventListener('install',event=>event.waitUntil((async()=>{
  const cache=await caches.open(CACHE);
  await cache.addAll(REQUIRED_SHELL);
  await Promise.all(OPTIONAL_SHELL.map(path=>cache.add(path).catch(()=>null)));
  await self.skipWaiting();
})()));

self.addEventListener('activate',event=>event.waitUntil(caches.keys()
  .then(keys=>Promise.all(keys.filter(key=>key.startsWith('azmusic-pwa-')&&key!==CACHE).map(key=>caches.delete(key))))
  .then(()=>self.clients.claim())));

self.addEventListener('fetch',event=>{
  const request=event.request;
  const url=new URL(request.url);
  if(request.method!=='GET'||url.origin!==self.location.origin)return;
  if(url.pathname.includes('/api/')||/\\.(mp3|m4a|aac|m3u8|ts)$/i.test(url.pathname))return;

  const refreshForUpdates=request.mode==='navigate'||/\\.(js|css|webmanifest)$/i.test(url.pathname);
  if(refreshForUpdates){
    const update=fetch(request).then(response=>{
      if(response.ok)return caches.open(CACHE).then(cache=>cache.put(request,response.clone()).catch(()=>{})).then(()=>response);
      return response;
    });
    event.waitUntil(update.then(()=>undefined).catch(()=>{}));
    event.respondWith(caches.open(CACHE).then(async cache=>{
      const cached=await cache.match(request);
      if(cached)return cached;
      const response=await update.catch(()=>null);
      if(response)return response;
      if(request.mode==='navigate')return await cache.match('./index.html')||Response.error();
      return Response.error();
    }));
    return;
  }

  event.respondWith(caches.open(CACHE).then(async cache=>{
    const cached=await cache.match(request);
    if(cached)return cached;
    const response=await fetch(request);
    if(response.ok)cache.put(request,response.clone()).catch(()=>{});
    return response;
  }).catch(()=>Response.error()));
});
